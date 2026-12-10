package ir.rial.device.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import ir.rial.device.BuildConfig
import ir.rial.device.R

data class DashActions(
    val requestSms: () -> Unit,
    val requestNotif: () -> Unit,
    val requestBattery: () -> Unit,
    val openAppSettings: () -> Unit,
    val sync: () -> Unit,
    val unpair: () -> Unit,
    val openSenders: () -> Unit = {},
)

/** Panel-style dashboard (panel/Dashboard.tsx + CardsDevices.tsx look). */
@Composable
fun DashboardScreen(s: UiState, a: DashActions) {
    var confirmUnpair by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().background(Ink.c50).safeDrawingPadding()
            .verticalScroll(rememberScrollState())
    ) {
        // Header (AppShell top bar)
        Row(
            Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LogoWordmark(26.dp)
                Box(Modifier.width(1.dp).height(18.dp).background(Ink.c200))
                Text("دستگاه", style = T.sm.copy(color = Ink.c500, fontWeight = FontWeight.Medium))
            }
            when {
                s.revoked -> Badge("باطل شده", Tone.Red, dot = true)
                s.online -> Badge("آنلاین", Tone.Green, dot = true)
                else -> Badge("آفلاین", Tone.Red, dot = true)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.c100))

        Column(
            Modifier.fillMaxWidth().widthIn(max = 640.dp).align(Alignment.CenterHorizontally).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Hero(s)

            if (s.revoked) {
                Alert(AlertTone.Red, "اتصال این دستگاه باطل شده است", R.drawable.lc_triangle_alert) {
                    Text("سرور دیگر این گوشی را نمی‌پذیرد. از پنل یک کد اتصال جدید بگیرید و دوباره متصل شوید.", style = T.sm.copy(color = AlertTone.Red.fg))
                    Spacer(Modifier.height(10.dp))
                    RButton("اتصال دوباره", a.unpair, variant = BtnVariant.Dark, size = BtnSize.Sm, icon = R.drawable.lc_qr_code)
                }
            } else if (s.lastError.isNotEmpty() && !s.online) {
                Alert(AlertTone.Yellow, "ارتباط با سرور برقرار نشد", R.drawable.lc_circle_alert) {
                    Ltr { Text(s.lastError, style = T.xs.copy(color = AlertTone.Yellow.fg), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    Text("اطلاعات واریزهای در صف پس از اتصال ارسال می‌شود.", style = T.xs.copy(color = AlertTone.Yellow.fg))
                }
            }

            if (!s.ready) {
                Alert(AlertTone.Yellow, "تنظیمات دستگاه کامل نیست", R.drawable.lc_info) {
                    Text(
                        when {
                            s.senders.isEmpty() -> "فرستنده پیامک واریز بانک را انتخاب کنید."
                            !s.catalogReady -> "برنامه منتظر دریافت الگوهای واریز از سرور است."
                            else -> "دسترسی‌های بخش «تنظیمات لازم» را بررسی کنید."
                        },
                        style = T.sm.copy(color = AlertTone.Yellow.fg)
                    )
                }
            }

            // Stats (Stat cards, 2 x 2)
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("آخرین ارتباط", relative(s.lastHeartbeat), R.drawable.lc_clock, Modifier.weight(1f).fillMaxHeight(), tone = TileTone.Blue, delayMs = 40)
                Stat("در صف ارسال", fa(s.queue), R.drawable.lc_inbox, Modifier.weight(1f).fillMaxHeight(), tone = if (s.queue > 0) TileTone.Amber else TileTone.Dark, delayMs = 80)
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("پیامک امروز", fa(s.todayCount), R.drawable.lc_message_square_text, Modifier.weight(1f).fillMaxHeight(), sub = "آخرین: ${relative(s.lastSms)}", tone = TileTone.Purple, delayMs = 120)
                Stat("تطبیق‌شده امروز", fa(s.todayMatched), R.drawable.lc_circle_check, Modifier.weight(1f).fillMaxHeight(), tone = TileTone.Green, delayMs = 160)
            }

            // Which SMS threads are forwarded
            RCard(title = "پیامک‌های ارسالی", delayMs = 190, action = {
                if (s.senders.isEmpty()) Badge("نیاز به انتخاب", Tone.Yellow, dot = true) else Badge("${fa(s.senders.size)} فرستنده", Tone.Green, dot = true)
            }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(R.drawable.lc_shield_check, if (s.senders.isEmpty()) TileTone.Amber else TileTone.Green, 40.dp, 18.dp)
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (s.senders.isEmpty()) "برای فعال شدن ارسال اطلاعات واریز، فرستنده پیامک بانک را انتخاب کنید."
                            else "اطلاعات واریز فرستنده‌های انتخاب‌شده ارسال می‌شود:",
                            style = T.xs.copy(color = Ink.c600, lineHeight = 20.sp)
                        )
                        if (s.senders.isNotEmpty()) Ltr {
                            Text(s.senders.sorted().joinToString("  ·  "), style = T.sm.copy(fontWeight = FontWeight.Bold, color = Ink.c900), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                RButton("انتخاب فرستنده‌ها", a.openSenders, variant = BtnVariant.Dark, size = BtnSize.Sm, icon = R.drawable.lc_message_square_text, block = true)
            }

            // Checklist
            RCard(title = "تنظیمات لازم", delayMs = 200, padded = false, action = {
                if (s.ready) Badge("کامل", Tone.Green, dot = true) else Badge("ناقص", Tone.Yellow, dot = true)
            }) {
                CheckRow(R.drawable.lc_message_square_text, "دسترسی پیامک", "دریافت و خواندن پیامک‌های بانک", s.smsPerm, a.requestSms)
                RowDivider()
                CheckRow(R.drawable.lc_bell, "اعلان‌ها", "نمایش وضعیت سرویس در نوار اعلان", s.notifPerm, a.requestNotif)
                RowDivider()
                CheckRow(R.drawable.lc_battery_warning, "بهینه‌سازی باتری", "اجرای دائمی در پس‌زمینه بدون توقف", s.batteryExempt, a.requestBattery)
                RowDivider()
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(R.drawable.lc_settings, TileTone.Dark, 40.dp, 18.dp)
                    Column(Modifier.weight(1f)) {
                        Text("اجرای خودکار (Autostart)", style = T.sm.copy(fontWeight = FontWeight.Bold, color = Ink.c900))
                        Text(
                            "در شیائومی، هواوی، اوپو، ویوو و سامسونگ «اجرای خودکار» را روشن کنید و برنامه را در لیست برنامه‌های اخیر قفل کنید.",
                            style = T.xs.copy(color = Ink.c500, lineHeight = 20.sp)
                        )
                        Spacer(Modifier.height(8.dp))
                        RButton("تنظیمات برنامه", a.openAppSettings, variant = BtnVariant.Soft, size = BtnSize.Sm)
                    }
                }
            }

            // Recent SMS
            RCard(title = "آخرین پیامک‌ها", delayMs = 240, padded = false, action = {
                RButton("همگام‌سازی", a.sync, variant = BtnVariant.Ghost, size = BtnSize.Sm, icon = R.drawable.lc_refresh_cw)
            }) {
                if (s.recent.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        IconTile(R.drawable.lc_inbox, TileTone.Dark, 48.dp, 22.dp)
                        Spacer(Modifier.height(12.dp))
                        Text("هنوز پیامکی دریافت نشده", style = T.sm.copy(color = Ink.c500))
                    }
                } else {
                    s.recent.forEachIndexed { i, m ->
                        if (i > 0) RowDivider()
                        SmsRow(m)
                    }
                }
            }

            // Device info
            RCard(title = "اطلاعات دستگاه", delayMs = 280) {
                InfoRow("نام دستگاه", s.deviceName.ifEmpty { "—" })
                InfoRow("سرور", s.apiUrl, ltr = true)
                InfoRow("شناسه", s.deviceId.take(12) + "…", ltr = true)
                InfoRow("باتری", if (s.battery >= 0) "${fa(s.battery)}٪" + if (s.charging) " · در حال شارژ" else "" else "—")
                InfoRow("نسخه برنامه", fa(BuildConfig.VERSION_NAME), last = true)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RButton("همگام‌سازی الان", a.sync, Modifier.weight(1f), variant = BtnVariant.Soft, icon = R.drawable.lc_refresh_cw)
                    RButton("قطع اتصال", { confirmUnpair = true }, Modifier.weight(1f), variant = BtnVariant.Danger, icon = R.drawable.lc_power)
                }
            }

            Text(
                "ریال · تایید خودکار پرداخت کارت به کارت",
                style = T.xs.copy(color = Ink.c400), textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
        }
    }

    if (confirmUnpair) {
        ConfirmDialog(
            title = "قطع اتصال دستگاه",
            text = "اتصال این گوشی به پنل قطع شود؟ تا اتصال دوباره، پرداخت‌های کارت‌های این دستگاه تایید خودکار نخواهند شد.",
            confirm = "قطع اتصال",
            onConfirm = { confirmUnpair = false; a.unpair() },
            onDismiss = { confirmUnpair = false },
        )
    }
}

/** Dark hero like the Login side panel (bg-brand-950, white text). */
@Composable
private fun Hero(s: UiState) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.appear().fillMaxWidth().softShadow(shape).clip(shape).background(Brand.c950).padding(22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PulseDot(if (s.revoked) Tw.red500 else if (s.online) Tw.emerald500 else Tw.red400, 10.dp, animate = s.online)
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    s.revoked -> "دستگاه باطل شده"
                    s.senders.isEmpty() -> "فرستنده واریز را انتخاب کنید"
                    !s.smsPerm -> "دسترسی پیامک لازم است"
                    !s.catalogReady -> "در انتظار دریافت الگوهای واریز"
                    s.online -> "فعال و متصل"
                    s.running -> "در حال اتصال به سرور…"
                    else -> "سرویس متوقف است"
                },
                style = T.lg.copy(color = Color.White, fontWeight = FontWeight.Black)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                s.revoked -> "برای ادامه، دستگاه را دوباره به پنل متصل کنید."
                s.senders.isEmpty() -> "پس از انتخاب فرستنده، بررسی واریزهای بانک روی گوشی آغاز می‌شود."
                !s.smsPerm -> "با این دسترسی، برنامه پیامک واریز را روی گوشی بررسی می‌کند."
                !s.catalogReady -> "فرستادن اطلاعات واریز پس از همگام‌سازی الگوهای بانک فعال می‌شود."
                s.online -> "اطلاعات لازم برای تطبیق هر واریز به‌صورت خودکار ارسال می‌شود."
                else -> "اطلاعات واریزهای در صف پس از اتصال به سرور ارسال می‌شود."
            },
            style = T.sm.copy(color = Color.White.copy(alpha = .6f))
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(R.drawable.lc_smartphone, s.deviceName.ifEmpty { "دستگاه" })
            Chip(if (s.online) R.drawable.lc_wifi else R.drawable.lc_wifi_off, relative(s.lastHeartbeat))
            if (s.battery >= 0) Chip(if (s.charging) R.drawable.lc_battery_charging else R.drawable.lc_battery_medium, "${fa(s.battery)}٪")
        }
    }
}

@Composable
private fun Chip(icon: Int, text: String) = Row(
    Modifier.clip(CircleShape).background(Color.White.copy(alpha = .1f)).border(1.dp, Color.White.copy(alpha = .08f), CircleShape)
        .padding(horizontal = 10.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    Ic(icon, 13.dp, Color.White.copy(alpha = .8f))
    Text(text, style = T.xs.copy(color = Color.White.copy(alpha = .85f), lineHeight = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun CheckRow(icon: Int, title: String, desc: String, ok: Boolean, fix: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconTile(icon, if (ok) TileTone.Green else TileTone.Amber, 40.dp, 18.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = T.sm.copy(fontWeight = FontWeight.Bold, color = Ink.c900))
            Text(desc, style = T.xs.copy(color = Ink.c500))
        }
        if (ok) Badge("فعال", Tone.Green, dot = true)
        else RButton("فعال‌سازی", fix, variant = BtnVariant.Dark, size = BtnSize.Sm)
    }
}

@Composable
private fun SmsRow(m: ir.rial.device.SmsQueue.Recent) {
    val (label, tone) = smsStatus(m.status)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ltr { Text(m.sender, style = T.sm.copy(fontWeight = FontWeight.Bold, color = Ink.c900), maxLines = 1) }
            Spacer(Modifier.width(8.dp))
            Text(relative(m.receivedAt), style = T.xs.copy(color = Ink.c400), modifier = Modifier.weight(1f))
            Badge(label, tone, dot = true)
        }
        Spacer(Modifier.height(4.dp))
        Text("${fa("%,d".format(m.amount))} ریال", style = T.xs.copy(color = Ink.c500, lineHeight = 20.sp))
    }
}

@Composable
private fun InfoRow(k: String, v: String, ltr: Boolean = false, last: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(k, style = T.sm.copy(color = Ink.c500))
        Spacer(Modifier.width(16.dp))
        if (ltr) Ltr { Text(v, style = T.sm.copy(color = Ink.c800, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        else Text(v, style = T.sm.copy(color = Ink.c800, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (!last) RowDivider()
}

/** components/ui/Modal.tsx look: white rounded-3xl sheet. */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = true,
) {
    Dialog(onDismissRequest = onDismiss) {
        RialTheme {
            Column(
                Modifier.fillMaxWidth().clip(CardShape).background(Color.White).padding(24.dp)
            ) {
                if (danger) {
                    IconTile(R.drawable.lc_triangle_alert, TileTone.Red, 48.dp, 22.dp)
                } else {
                    IconTile(R.drawable.lc_message_square_text, TileTone.Blue, 48.dp, 22.dp)
                }
                Spacer(Modifier.height(16.dp))
                Text(title, style = T.lg.copy(fontWeight = FontWeight.Black, color = Ink.c900))
                Spacer(Modifier.height(6.dp))
                Text(text, style = T.sm.copy(color = Ink.c500))
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RButton(confirm, onConfirm, Modifier.weight(1f), variant = if (danger) BtnVariant.Danger else BtnVariant.Primary)
                    RButton("انصراف", onDismiss, Modifier.weight(1f), variant = BtnVariant.Outline)
                }
            }
        }
    }
}
