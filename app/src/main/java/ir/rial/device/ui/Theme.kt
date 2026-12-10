package ir.rial.device.ui

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import ir.rial.device.R

/** Mirrors frontend/tailwind.config.js — brand is the single colour #22252D, ink is the grey ramp. */
object Brand {
    val c50 = Color(0xFFF4F5F6)
    val c100 = Color(0xFFE8E9EB)
    val c200 = Color(0xFFD1D3D7)
    val c300 = Color(0xFFA9ACB3)
    val c400 = Color(0xFF7D818A)
    val c500 = Color(0xFF50545D)
    val c600 = Color(0xFF22252D)
    val c700 = Color(0xFF1A1C22)
    val c900 = Color(0xFF1A1C22)
    val c950 = Color(0xFF22252D)
}

object Ink {
    val c50 = Color(0xFFF7F8FA)
    val c100 = Color(0xFFEEF0F4)
    val c200 = Color(0xFFDFE3EA)
    val c300 = Color(0xFFC4CAD6)
    val c400 = Color(0xFF98A1B3)
    val c500 = Color(0xFF6B7488)
    val c600 = Color(0xFF4D5568)
    val c700 = Color(0xFF363C4D)
    val c800 = Color(0xFF1F2433)
    val c900 = Color(0xFF0F1320)
}

/** Tailwind default palette slices used by Badge/Alert tones. */
object Tw {
    val emerald50 = Color(0xFFECFDF5)
    val emerald100 = Color(0xFFD1FAE5)
    val emerald500 = Color(0xFF10B981)
    val emerald600 = Color(0xFF059669)
    val emerald700 = Color(0xFF047857)
    val emerald900 = Color(0xFF064E3B)
    val amber50 = Color(0xFFFFFBEB)
    val amber200 = Color(0xFFFDE68A)
    val amber700 = Color(0xFFB45309)
    val amber800 = Color(0xFF92400E)
    val amber900 = Color(0xFF78350F)
    val red50 = Color(0xFFFEF2F2)
    val red100 = Color(0xFFFEE2E2)
    val red400 = Color(0xFFF87171)
    val red500 = Color(0xFFEF4444)
    val red600 = Color(0xFFDC2626)
    val red800 = Color(0xFF991B1B)
    val violet50 = Color(0xFFF5F3FF)
    val violet700 = Color(0xFF6D28D9)
}

val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_light, FontWeight.Light),
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_black, FontWeight.Black),
)

/** Tailwind text sizes (px → sp) with the site's generous Persian line-heights. */
object T {
    private fun s(size: Int, line: Int, w: FontWeight = FontWeight.Normal, c: Color = Ink.c800) =
        TextStyle(fontFamily = Vazirmatn, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, color = c)

    val xs2 = s(11, 16)
    val xs = s(12, 20)
    val sm = s(14, 26)          // text-sm leading-7
    val base = s(15, 26)
    val lg = s(18, 28)
    val xl = s(20, 28)
    val h1 = s(24, 34, FontWeight.Black, Ink.c900)   // text-2xl font-black
    val h3 = s(15, 22, FontWeight.Bold, Ink.c900)    // card header
}

@Composable
fun RialTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = Brand.c600,
        onPrimary = Color.White,
        secondary = Brand.c500,
        background = Color.White,
        surface = Color.White,
        onSurface = Ink.c800,
        error = Tw.red500,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalTextSelectionColors provides TextSelectionColors(Brand.c600, Brand.c100),
            content = content,
        )
    }
}
