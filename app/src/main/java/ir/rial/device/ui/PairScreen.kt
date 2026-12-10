package ir.rial.device.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.rial.device.BuildConfig
import ir.rial.device.R

/** Mirrors pages/Login.tsx: centred max-w-sm column, icon tile, black heading, dark lg button. */
@Composable
fun PairScreen(
    initialApi: String,
    loading: Boolean,
    error: String?,
    onScan: () -> Unit,
    onPair: (api: String, code: String) -> Unit,
) {
    var manual by rememberSaveable { mutableStateOf(false) }
    var api by rememberSaveable { mutableStateOf(initialApi) }
    var code by rememberSaveable { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().background(Color.White).safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            LogoWordmark(30.dp)
            Badge("نسخه ${fa(BuildConfig.VERSION_NAME)}", Tone.Gray)
        }

        Column(
            Modifier.fillMaxWidth().widthIn(max = 384.dp).align(Alignment.CenterHorizontally).padding(top = 48.dp, bottom = 24.dp)
        ) {
            Box(Modifier.appear()) { IconTile(R.drawable.lc_smartphone, TileTone.Blue, 56.dp, 24.dp) }
            Spacer(Modifier.height(24.dp))
            Text("اتصال دستگاه به ریال", style = T.h1, modifier = Modifier.appear(60))
            Spacer(Modifier.height(8.dp))
            Text(
                "این گوشی پیامک‌های واریز بانک را دریافت و برای تایید خودکار پرداخت‌ها به ریال ارسال می‌کند. کد اتصال را از پنل اسکن کنید.",
                style = T.sm.copy(color = Ink.c500), modifier = Modifier.appear(120)
            )
            Spacer(Modifier.height(24.dp))

            RButton(
                "اسکن کد QR", onScan, variant = BtnVariant.Dark, size = BtnSize.Lg, block = true,
                icon = R.drawable.lc_scan_line, enabled = !loading, modifier = Modifier.appear(180)
            )
            Spacer(Modifier.height(12.dp))
            RButton(
                if (manual) "بستن ورود دستی" else "ورود دستی کد", { manual = !manual },
                variant = BtnVariant.Outline, size = BtnSize.Lg, block = true, icon = R.drawable.lc_keyboard,
                modifier = Modifier.appear(220)
            )

            AnimatedVisibility(manual, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Field(
                        api, { api = it.trim() }, "آدرس API",
                        placeholder = "https://api.example.com", ltr = true,
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
                    )
                    Field(
                        code, { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(12) }, "کد اتصال",
                        placeholder = "XXXXXXXX", ltr = true,
                        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                        textStyle = T.lg.copy(fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                    )
                    RButton(
                        "اتصال", { onPair(api, code) }, variant = BtnVariant.Dark, size = BtnSize.Lg, block = true,
                        loading = loading, enabled = api.startsWith("http") && code.length >= 6
                    )
                }
            }

            if (loading && !manual) {
                Spacer(Modifier.height(16.dp))
                Alert(AlertTone.Blue, "در حال اتصال…", R.drawable.lc_refresh_cw)
            }
            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error, style = T.sm.copy(color = Tw.red500), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }

            Spacer(Modifier.height(32.dp))
            RCard(title = "راه‌اندازی در سه قدم", delayMs = 260) {
                Step(1, "در پنل ریال، بخش «کارت‌ها و دستگاه‌ها» یک دستگاه بسازید.")
                Step(2, "کد QR نمایش‌داده‌شده را با همین برنامه اسکن کنید.")
                Step(3, "دسترسی پیامک را بدهید و برنامه را از بهینه‌سازی باتری خارج کنید.", last = true)
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "این گوشی باید سیم‌کارتی را داشته باشد که پیامک‌های حساب بانکی کارت‌ها به آن ارسال می‌شود.",
                style = T.xs.copy(color = Ink.c400, lineHeight = 22.sp), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun Step(n: Int, text: String, last: Boolean = false) {
    Row(Modifier.padding(bottom = if (last) 0.dp else 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(Brand.c950), contentAlignment = Alignment.Center) {
            Text(fa(n), style = T.xs.copy(color = Color.White, fontWeight = FontWeight.Bold))
        }
        Text(text, style = T.sm.copy(color = Ink.c600), modifier = Modifier.weight(1f))
    }
}
