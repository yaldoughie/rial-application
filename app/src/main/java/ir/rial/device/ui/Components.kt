package ir.rial.device.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.rial.device.R

// ---------------------------------------------------------------- formatting (lib/format.ts)

private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"

/** Latin → Persian digits, like fa() on the website. */
fun fa(v: Any?): String = v.toString().map { if (it in '0'..'9') FA_DIGITS[it - '0'] else it }.joinToString("")

fun relative(ms: Long, now: Long = System.currentTimeMillis()): String {
    if (ms <= 0) return "—"
    val s = (now - ms) / 1000
    return when {
        s < 10 -> "همین الان"
        s < 60 -> "${fa(s)} ثانیه پیش"
        s < 3600 -> "${fa(s / 60)} دقیقه پیش"
        s < 86400 -> "${fa(s / 3600)} ساعت پیش"
        else -> "${fa(s / 86400)} روز پیش"
    }
}

// ---------------------------------------------------------------- motion

/** framer-motion ease [0.22, 1, 0.36, 1] */
val EaseOutQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** initial={{opacity:0, y}} animate={{opacity:1, y:0}} */
@Composable
fun Modifier.appear(delayMs: Int = 0, y: Dp = 12.dp): Modifier {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) return this
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(500, delayMs, EaseOutQuint)) }
    return this.graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * y.toPx()
    }
}

// ---------------------------------------------------------------- primitives

/** .card shadow-soft: 0 1px 2px rgba(16,24,40,.04), 0 8px 24px -8px rgba(16,24,40,.08) */
fun Modifier.softShadow(shape: Shape): Modifier = this
    .dropShadow(shape, Shadow(radius = 2.dp, color = Color(0x0A101828), offset = DpOffset(0.dp, 1.dp)))
    .dropShadow(shape, Shadow(radius = 24.dp, spread = (-8).dp, color = Color(0x14101828), offset = DpOffset(0.dp, 8.dp)))

@Composable
fun Ic(@DrawableRes id: Int, size: Dp = 20.dp, tint: Color = Color.Unspecified, modifier: Modifier = Modifier) =
    Icon(painterResource(id), contentDescription = null, modifier = modifier.size(size), tint = tint)

@Composable
fun LogoWordmark(height: Dp = 28.dp, color: Color = Ink.c900) =
    Icon(
        painterResource(R.drawable.logo_wordmark), contentDescription = "ریال",
        modifier = Modifier.height(height).width(height * (1391f / 623f)), tint = color
    )

/** LogoMark: dark rounded tile + white wordmark. */
@Composable
fun LogoMark(size: Dp = 40.dp) = Box(
    Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Brand.c950),
    contentAlignment = Alignment.Center
) { LogoWordmark(size * 0.38f, Color.White) }

/** LTR island for numbers, codes, URLs inside RTL layout (.ltr). */
@Composable
fun Ltr(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

// ---------------------------------------------------------------- Card

val CardShape = RoundedCornerShape(24.dp) // rounded-3xl

@Composable
fun RCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    action: (@Composable () -> Unit)? = null,
    padded: Boolean = true,
    delayMs: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .appear(delayMs)
            .softShadow(CardShape)
            .clip(CardShape)
            .background(Color.White)
            .border(1.dp, Ink.c100, CardShape)
    ) {
        if (title != null || action != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title ?: "", style = T.h3)
                action?.invoke()
            }
            HorizontalDivider(color = Ink.c100, thickness = 1.dp)
        }
        Column(if (padded) Modifier.padding(20.dp) else Modifier, content = content)
    }
}

// ---------------------------------------------------------------- Button

enum class BtnVariant { Primary, Dark, Outline, Ghost, Soft, Danger, Success }
enum class BtnSize(val h: Dp, val padX: Dp, val text: Int, val radius: Dp, val icon: Dp) {
    Sm(36.dp, 14.dp, 13, 12.dp, 14.dp),
    Md(44.dp, 20.dp, 14, 16.dp, 16.dp),
    Lg(56.dp, 28.dp, 16, 16.dp, 18.dp),
}

@Composable
fun RButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: BtnVariant = BtnVariant.Primary,
    size: BtnSize = BtnSize.Md,
    @DrawableRes icon: Int? = null,
    loading: Boolean = false,
    enabled: Boolean = true,
    block: Boolean = false,
) {
    val (bg, fg, border) = when (variant) {
        BtnVariant.Primary -> Triple(Brand.c600, Color.White, null)
        BtnVariant.Dark -> Triple(Brand.c950, Color.White, null)
        BtnVariant.Outline -> Triple(Color.White, Ink.c800, Ink.c200)
        BtnVariant.Ghost -> Triple(Color.Transparent, Ink.c600, null)
        BtnVariant.Soft -> Triple(Brand.c50, Brand.c700, null)
        BtnVariant.Danger -> Triple(Tw.red50, Tw.red600, null)
        BtnVariant.Success -> Triple(Tw.emerald600, Color.White, null)
    }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val active = enabled && !loading
    val scale by animateFloatAsState(if (pressed && active) 0.97f else 1f, tween(120), label = "press")
    val shape = RoundedCornerShape(size.radius)
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (active) 1f else 0.6f }
            .then(if (block) Modifier.fillMaxWidth() else Modifier)
            .height(size.h)
            .clip(shape)
            .background(if (pressed && active) bg.darken(variant) else bg)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .clickable(interactionSource = src, indication = null, enabled = active, onClick = onClick)
            .padding(horizontal = size.padX),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(16.dp), color = fg, strokeWidth = 2.dp)
        } else if (icon != null) {
            Ic(icon, size.icon, fg)
        }
        Text(
            text,
            style = TextStyle(fontFamily = Vazirmatn, fontSize = size.text.sp, fontWeight = FontWeight.Medium, color = fg),
            maxLines = 1
        )
    }
}

private fun Color.darken(v: BtnVariant): Color = when (v) {
    BtnVariant.Primary, BtnVariant.Dark -> Brand.c700
    BtnVariant.Outline, BtnVariant.Ghost -> Ink.c50
    BtnVariant.Soft -> Brand.c100
    BtnVariant.Danger -> Tw.red100
    BtnVariant.Success -> Tw.emerald700
}

// ---------------------------------------------------------------- Badge / StatusBadge

enum class Tone(val bg: Color, val fg: Color) {
    Gray(Ink.c100, Ink.c600),
    Blue(Brand.c50, Brand.c700),
    Green(Tw.emerald50, Tw.emerald700),
    Yellow(Tw.amber50, Tw.amber700),
    Red(Tw.red50, Tw.red600),
    Purple(Tw.violet50, Tw.violet700),
}

@Composable
fun Badge(text: String, tone: Tone = Tone.Gray, dot: Boolean = false) {
    Row(
        Modifier.clip(CircleShape).background(tone.bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dot) Box(Modifier.size(6.dp).clip(CircleShape).background(tone.fg))
        Text(text, style = T.xs.copy(fontWeight = FontWeight.Medium, color = tone.fg, lineHeight = 16.sp), maxLines = 1)
    }
}

/** statusTone() from components/ui/Card.tsx, plus Persian labels for SMS results. */
fun smsStatus(s: String?): Pair<String, Tone> = when (s) {
    null -> "در صف ارسال" to Tone.Yellow
    "matched" -> "تطبیق شد" to Tone.Green
    "unmatched" -> "بدون پرداخت" to Tone.Red
    "duplicate_deposit" -> "واریز تکراری" to Tone.Purple
    "duplicate" -> "تکراری" to Tone.Gray
    "other" -> "غیر واریزی" to Tone.Gray
    "unparsed" -> "ناشناخته" to Tone.Gray
    "invalid" -> "نامعتبر" to Tone.Red
    else -> s to Tone.Gray
}

// ---------------------------------------------------------------- Alert

enum class AlertTone(val bg: Color, val border: Color, val fg: Color) {
    Blue(Brand.c50, Brand.c100, Brand.c900),
    Yellow(Tw.amber50, Tw.amber200, Tw.amber900),
    Red(Tw.red50, Tw.red100, Tw.red800),
    Green(Tw.emerald50, Tw.emerald100, Tw.emerald900),
}

@Composable
fun Alert(
    tone: AlertTone = AlertTone.Blue,
    title: String? = null,
    @DrawableRes icon: Int? = null,
    modifier: Modifier = Modifier,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(tone.bg).border(1.dp, tone.border, shape).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null) Ic(icon, 18.dp, tone.fg, Modifier.padding(top = 4.dp))
        Column {
            if (title != null) Text(title, style = T.sm.copy(fontWeight = FontWeight.Bold, color = tone.fg))
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides tone.fg) {
                content?.invoke(this)
            }
        }
    }
}

// ---------------------------------------------------------------- Field (.label + .field)

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    ltr: Boolean = false,
    error: String? = null,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    textStyle: TextStyle = T.base,
    modifier: Modifier = Modifier,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(16.dp)
    val borderColor = when {
        error != null -> if (focused) Tw.red500 else Tw.red400
        focused -> Brand.c500
        else -> Ink.c200
    }
    Column(modifier.fillMaxWidth()) {
        Text(label, style = T.sm.copy(fontWeight = FontWeight.Medium, color = Ink.c600), modifier = Modifier.padding(bottom = 6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (focused) Modifier.border(4.dp, if (error != null) Tw.red100 else Brand.c100, RoundedCornerShape(20.dp)).padding(3.dp) else Modifier.padding(3.dp))
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                interactionSource = src,
                keyboardOptions = keyboard,
                textStyle = textStyle.copy(
                    color = Ink.c800,
                    textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content,
                    textAlign = if (ltr) TextAlign.Left else TextAlign.Start
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Brand.c600),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(shape)
                    .background(Color.White)
                    .border(1.dp, borderColor, shape)
                    .padding(horizontal = 16.dp),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (ltr) Alignment.CenterStart else Alignment.CenterStart) {
                        if (value.isEmpty()) Text(
                            placeholder,
                            style = textStyle.copy(color = Ink.c300, textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = if (ltr) TextAlign.Left else TextAlign.Start,
                        )
                        inner()
                    }
                }
            )
        }
        if (error != null) Text(error, style = T.xs.copy(color = Tw.red500), modifier = Modifier.padding(top = 4.dp))
    }
}

// ---------------------------------------------------------------- Icon tile / Stat

enum class TileTone(val bg: Color, val fg: Color) {
    Blue(Brand.c50, Brand.c700),
    Green(Tw.emerald50, Tw.emerald700),
    Purple(Tw.violet50, Tw.violet700),
    Amber(Tw.amber50, Tw.amber700),
    Red(Tw.red50, Tw.red600),
    Dark(Ink.c100, Ink.c800),
}

@Composable
fun IconTile(@DrawableRes icon: Int, tone: TileTone = TileTone.Blue, size: Dp = 44.dp, iconSize: Dp = 20.dp) = Box(
    Modifier.size(size).clip(RoundedCornerShape(16.dp)).background(tone.bg),
    contentAlignment = Alignment.Center
) { Ic(icon, iconSize, tone.fg) }

@Composable
fun Stat(
    label: String,
    value: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    sub: String? = null,
    tone: TileTone = TileTone.Blue,
    delayMs: Int = 0,
) {
    Row(
        modifier
            .appear(delayMs, 16.dp)
            .softShadow(CardShape)
            .clip(CardShape)
            .background(Color.White)
            .border(1.dp, Ink.c100, CardShape)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = T.sm.copy(fontSize = 13.sp, color = Ink.c500, lineHeight = 20.sp), maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Text(value, style = T.lg.copy(fontWeight = FontWeight.Black, color = Ink.c900), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = T.xs.copy(color = Ink.c400), maxLines = 1)
        }
        IconTile(icon, tone, 40.dp, 18.dp)
    }
}

// ---------------------------------------------------------------- pulse (animate-pulse-ring)

@Composable
fun PulseDot(color: Color, size: Dp = 10.dp, animate: Boolean = true) {
    // Infinite animations never let previews / screenshot tests go idle.
    if (!animate || androidx.compose.ui.platform.LocalInspectionMode.current) {
        Box(Modifier.size(size * 2.2f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(size).clip(CircleShape).background(color))
        }
        return
    }
    val t = rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Box(Modifier.size(size * 2.2f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size).graphicsLayer {
                val s = 0.9f + 0.7f * p
                scaleX = s * 1.4f; scaleY = s * 1.4f; alpha = 0.7f * (1f - p)
            }.clip(CircleShape).background(color)
        )
        Box(Modifier.size(size).clip(CircleShape).background(color))
    }
}

/** Divider between list rows inside a card. */
@Composable
fun RowDivider() = HorizontalDivider(color = Ink.c100, thickness = 1.dp)

@Suppress("unused")
val NoPadding = PaddingValues(0.dp)

@Suppress("unused")
val Hairline = BorderStroke(1.dp, Ink.c100)
