package ir.rial.device

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Durable outbox for parsed deposits, scoped to the current pairing. */
class SmsQueue private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "queue.db", null, 3) {

    data class Item(val ref: String, val sender: String, val amount: Long, val receivedAt: Long, val patternId: Long)
    data class Recent(val sender: String, val amount: Long, val receivedAt: Long, val status: String?)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE sms (
                ref TEXT PRIMARY KEY,
                pairing TEXT NOT NULL,
                sender TEXT NOT NULL,
                amount INTEGER NOT NULL,
                received_at INTEGER NOT NULL,
                pattern_id INTEGER NOT NULL,
                sent_at INTEGER,
                status TEXT,
                payment_id TEXT
            )"""
        )
        db.execSQL("CREATE INDEX sms_pending ON sms(pairing, sent_at, received_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 3) {
            db.execSQL("PRAGMA secure_delete = ON")
            db.execSQL("DROP TABLE sms")
            onCreate(db)
        }
    }

    fun recent(pairing: String, limit: Int = 20): List<Recent> =
        readableDatabase.rawQuery(
            "SELECT sender, amount, received_at, status FROM sms WHERE pairing = ? ORDER BY received_at DESC LIMIT ?",
            arrayOf(pairing, limit.toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(Recent(cursor.getString(0), cursor.getLong(1), cursor.getLong(2), cursor.getString(3)))
            }
        }

    fun countSince(pairing: String, sinceMs: Long, status: String? = null): Int {
        val sql = "SELECT COUNT(*) FROM sms WHERE pairing = ? AND received_at >= ?" + if (status != null) " AND status = ?" else ""
        val args = arrayOf(pairing, sinceMs.toString()) + listOfNotNull(status)
        return readableDatabase.rawQuery(sql, args).use { it.moveToFirst(); it.getInt(0) }
    }

    internal fun enqueue(pairing: String, item: Item): Boolean {
        val values = ContentValues().apply {
            put("ref", item.ref)
            put("pairing", pairing)
            put("sender", item.sender)
            put("amount", item.amount)
            put("received_at", item.receivedAt)
            put("pattern_id", item.patternId)
        }
        return writableDatabase.insertWithOnConflict("sms", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun pending(pairing: String, limit: Int = 100): List<Item> =
        readableDatabase.rawQuery(
            "SELECT ref, sender, amount, received_at, pattern_id FROM sms WHERE pairing = ? AND sent_at IS NULL ORDER BY received_at LIMIT ?",
            arrayOf(pairing, limit.toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(Item(cursor.getString(0), cursor.getString(1), cursor.getLong(2), cursor.getLong(3), cursor.getLong(4)))
            }
        }

    fun pendingCount(pairing: String): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM sms WHERE pairing = ? AND sent_at IS NULL", arrayOf(pairing))
            .use { it.moveToFirst(); it.getInt(0) }

    fun markSent(results: Map<String, Pair<String, String?>>) {
        if (results.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for ((ref, result) in results) db.execSQL(
                "UPDATE sms SET sent_at = ?, status = ?, payment_id = ? WHERE ref = ?",
                arrayOf<Any?>(now, result.first, result.second, ref)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun discardPending(pairing: String, senders: Set<String>) {
        if (senders.isEmpty()) {
            writableDatabase.delete("sms", "pairing = ? AND sent_at IS NULL", arrayOf(pairing))
            return
        }
        val placeholders = senders.joinToString(",") { "?" }
        writableDatabase.delete("sms", "pairing = ? AND sent_at IS NULL AND sender NOT IN ($placeholders)", arrayOf(pairing) + senders)
    }

    fun clearPairing(pairing: String) {
        if (pairing.isNotEmpty()) writableDatabase.delete("sms", "pairing = ?", arrayOf(pairing))
    }

    fun prune() {
        writableDatabase.delete("sms", "sent_at < ?", arrayOf((System.currentTimeMillis() - 7L * 86_400_000).toString()))
    }

    companion object {
        @Volatile private var instance: SmsQueue? = null
        fun get(context: Context): SmsQueue =
            instance ?: synchronized(this) { instance ?: SmsQueue(context).also { instance = it } }
    }
}
