package ir.rial.device.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateMapOf
import ir.rial.device.DepositSync
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.rial.device.Prefs
import ir.rial.device.R
import ir.rial.device.SenderFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Choose which SMS conversations (senders) the app may forward. Typically only the bank's
 * notification number, so personal messages never leave the phone.
 */
@Composable
fun SendersScreen(onClose: () -> Unit, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var banks by remember { mutableStateOf(DepositSync.catalog(prefs, prefs.pairing)?.banks.orEmpty()) }
    val assignments = remember { mutableStateMapOf<String, String>().apply { putAll(prefs.senderBanks) } }
    var choosing by remember { mutableStateOf<String?>(null) }
    val initial = remember { prefs.allowedSenders }
    val selected = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    var threads by remember { mutableStateOf<List<SenderFilter.Thread>?>(null) }
    var query by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onClose)

    LaunchedEffect(Unit) {
        threads = withContext(Dispatchers.IO) { SenderFilter.threads(ctx) }
    }

    LaunchedEffect(Unit) {
        while (banks.isEmpty()) {
            delay(500)
            banks = DepositSync.catalog(prefs, prefs.pairing)?.banks.orEmpty()
        }
    }

    // Threads + manually added senders that are not in the inbox.
    val all = remember(threads, selected.toList()) {
        val list = threads ?: emptyList()
        val known = list.map { it.key }.toSet()
        selected.filter { it !in known }.map { SenderFilter.Thread(it, it, "", 0, 0) } + list
    }
    val q = query.trim()
    val visible = all
        .filter { q.isEmpty() || it.address.contains(q, true) || it.key.contains(SenderFilter.normalize(q)) || it.lastBody.contains(q, true) }
        .sortedWith(compareByDescending<SenderFilter.Thread> { it.key in selected }.thenByDescending { it.lastDate })

    fun toggle(key: String) {
        when {
            key in selected -> selected.remove(key)
            !SenderFilter.valid(key) -> { error = "شناسه فرستنده نامعتبر است."; return }
            selected.size >= 100 -> { error = "حداکثر ۱۰۰ فرستنده قابل انتخاب است."; return }
            else -> selected.add(key)
        }
        error = null
    }

    fun save() {
        if (selected.isEmpty()) {
            error = "حداقل یک فرستنده واریز را انتخاب کنید."
            return
        }
        if (banks.isEmpty()) {
            error = "فهرست بانک‌ها هنوز از سرور دریافت نشده است."
            return
        }
        if (selected.any { assignments[it]?.let(banks::containsKey) != true }) {
            error = "بانک هر فرستنده را انتخاب کنید."
            return
        }
        prefs.saveSenderBanks(assignments.filterKeys { it in selected })
        onSaved()
    }

    Column(Modifier.fillMaxSize().background(Ink.c50).safeDrawingPadding()) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Ic(R.drawable.lc_arrow_right, 20.dp, Ink.c700)
            }
            Column(Modifier.weight(1f)) {
                Text("پیامک‌های ارسالی", style = T.lg.copy(fontWeight = FontWeight.Black, color = Ink.c900))
                Text("فقط اطلاعات واریز فرستنده‌های انتخاب‌شده ارسال می‌شود", style = T.xs.copy(color = Ink.c500))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.c100))

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().widthIn(max = 640.dp).align(Alignment.CenterHorizontally),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                item {
                    Alert(AlertTone.Blue, null, R.drawable.lc_info) {
                        Text(
                            "فرستنده‌ای را انتخاب کنید که بانک پیامک واریز کارت‌تان را از آن می‌فرستد.",
                            style = T.xs.copy(color = AlertTone.Blue.fg, lineHeight = 20.sp)
                        )
                    }
                }
                item {
                    Field(query, { query = it }, "جستجو", placeholder = "شماره یا متن پیامک…")
                }
                item {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(
                            manual, { manual = it }, "افزودن دستی فرستنده", placeholder = "مثلا 9830006659",
                            ltr = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Text), modifier = Modifier.weight(1f)
                        )
                        RButton("افزودن", {
                            val k = SenderFilter.normalize(manual)
                            if (k !in selected) toggle(k)
                            manual = ""
                        }, variant = BtnVariant.Soft, enabled = manual.isNotBlank())
                    }
                }
                item {
                    Text(
                        if (threads == null) "در حال خواندن صندوق پیامک…" else "${fa(selected.size)} فرستنده انتخاب شده · ${fa(all.size)} گفتگو",
                        style = T.xs.copy(color = Ink.c500)
                    )
                }
                if (threads == null) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(28.dp), color = Brand.c600, strokeWidth = 3.dp)
                        }
                    }
                } else if (visible.isEmpty()) {
                    item {
                        Text(
                            if (all.isEmpty()) "پیامکی در صندوق دریافت یافت نشد. دسترسی پیامک را بررسی کنید یا فرستنده را دستی اضافه کنید." else "نتیجه‌ای یافت نشد.",
                            style = T.sm.copy(color = Ink.c500),
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                } else {
                    items(visible, key = { it.key }) { t ->
                        Column {
                            ThreadRow(t, t.key in selected) { toggle(t.key) }
                            if (t.key in selected) {
                                Box {
                                    Text(assignments[t.key]?.let(banks::get) ?: "انتخاب بانک",
                                        modifier = Modifier.clickable { choosing = t.key }.padding(12.dp))
                                    DropdownMenu(expanded = choosing == t.key, onDismissRequest = { choosing = null }) {
                                        banks.forEach { (code, name) ->
                                            DropdownMenuItem(text = { Text(name) }, onClick = {
                                                assignments[t.key] = code
                                                choosing = null
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
        }

        // Bottom bar
        Column(Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
            error?.let {
                Text(it, style = T.xs.copy(color = Tw.red600), modifier = Modifier.padding(bottom = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RButton("ذخیره", { save() }, Modifier.weight(1f), variant = BtnVariant.Dark, icon = R.drawable.lc_check)
                RButton("انصراف", onClose, Modifier.weight(1f), variant = BtnVariant.Outline)
            }
        }
    }
}

@Composable
private fun ThreadRow(t: SenderFilter.Thread, checked: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (checked) Brand.c50 else Color.White)
            .border(1.dp, if (checked) Brand.c600 else Ink.c100, shape)
            .clickable(onClick = onToggle).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(8.dp))
                .background(if (checked) Brand.c600 else Color.White)
                .border(2.dp, if (checked) Brand.c600 else Ink.c300, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (checked) Ic(R.drawable.lc_check, 14.dp, Color.White)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ltr { Text(t.address, style = T.sm.copy(fontWeight = FontWeight.Bold, color = Ink.c900), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (t.count == 0) Badge("دستی", Tone.Gray)
            }
            if (t.lastBody.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(t.lastBody, style = T.xs.copy(color = Ink.c500, lineHeight = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (t.count > 0) {
                Spacer(Modifier.height(2.dp))
                Text("${fa(t.count)} پیامک · ${relative(t.lastDate)}", style = T.xs2.copy(color = Ink.c400))
            }
        }
        Spacer(Modifier.width(2.dp))
    }
}
