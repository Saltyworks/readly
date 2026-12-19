package com.okezuka.reader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.okezuka.reader.data.ReaderFont
import com.okezuka.reader.data.ReaderTheme

/** Warm dark palette. */
object Ok {
    val Bg = Color(0xFF262624)
    val BgDeep = Color(0xFF1F1E1D)
    val Surface = Color(0xFF30302E)
    val SurfaceHi = Color(0xFF3A3936)
    val Border = Color(0xFF3E3E38)
    val Text = Color(0xFFF5F4EF)
    val TextDim = Color(0xFFC2C0B6)
    val TextFaint = Color(0xFF8F8D86)
    val Accent = Color(0xFFD97757)
    val AccentDim = Color(0x33D97757)
    val Known = Color(0xFF7FA77A)
    val KnownDim = Color(0x337FA77A)
    val Error = Color(0xFFE5826C)
}

private val scheme = darkColorScheme(
    primary = Ok.Accent, onPrimary = Color(0xFF1F1E1D),
    primaryContainer = Ok.AccentDim, onPrimaryContainer = Ok.Text,
    secondary = Ok.TextDim, onSecondary = Ok.BgDeep,
    secondaryContainer = Ok.SurfaceHi, onSecondaryContainer = Ok.Text,
    background = Ok.Bg, onBackground = Ok.Text,
    surface = Ok.Bg, onSurface = Ok.Text,
    surfaceVariant = Ok.Surface, onSurfaceVariant = Ok.TextDim,
    surfaceContainer = Ok.Surface, surfaceContainerHigh = Ok.SurfaceHi, surfaceContainerHighest = Ok.SurfaceHi,
    surfaceContainerLow = Ok.BgDeep, surfaceContainerLowest = Ok.BgDeep,
    outline = Ok.Border, outlineVariant = Ok.Border,
    error = Ok.Error,
)

val Serif = FontFamily.Serif

private val typography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontFamily = Serif, fontWeight = FontWeight.Medium),
        headlineMedium = t.headlineMedium.copy(fontFamily = Serif, fontWeight = FontWeight.Medium),
        headlineSmall = t.headlineSmall.copy(fontFamily = Serif, fontWeight = FontWeight.Medium),
        titleLarge = t.titleLarge.copy(fontFamily = Serif, fontWeight = FontWeight.Medium),
    )
}

@Composable
fun OkezukaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}

data class ReaderPalette(val bg: Color, val text: Color, val dim: Color, val highlight: Color, val light: Boolean)

fun ReaderTheme.palette(): ReaderPalette = when (this) {
    ReaderTheme.PAPER -> ReaderPalette(Color(0xFFF4ECDD), Color(0xFF2B2620), Color(0xFF8A7F6E), Color(0x55E3B868), true)
    ReaderTheme.FOG -> ReaderPalette(Color(0xFFDCDAD5), Color(0xFF26251F), Color(0xFF77746C), Color(0x55D97757), true)
    ReaderTheme.LEAF -> ReaderPalette(Color(0xFFDDE5D3), Color(0xFF24291F), Color(0xFF6F7A64), Color(0x557FA77A), true)
    ReaderTheme.NIGHT -> ReaderPalette(Ok.Bg, Color(0xFFE8E6DE), Ok.TextFaint, Color(0x44D97757), false)
    ReaderTheme.BLACK -> ReaderPalette(Color(0xFF000000), Color(0xFFCFCDC6), Color(0xFF77756F), Color(0x44D97757), false)
}

fun ReaderFont.family(): FontFamily = when (this) {
    ReaderFont.CLASSIC -> FontFamily.Serif
    ReaderFont.MODERN -> FontFamily.SansSerif
    ReaderFont.MONO -> FontFamily.Monospace
}

val SectionLabel = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, color = Ok.TextFaint)
