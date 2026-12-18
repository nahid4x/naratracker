package app.nara.tracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Spacing scale: 4/8dp grid. */
object Space { val xs = 4.dp; val sm = 8.dp; val md = 16.dp; val lg = 24.dp; val xl = 32.dp }

@Immutable class NaraColors(
    val surfaceHigh: Color, val accent: Color, val onAccent: Color,
    val verified: Color, val userShared: Color, val warning: Color, val outline: Color,
)
val LocalNara = staticCompositionLocalOf {
    NaraColors(Color.Unspecified, Color.Unspecified, Color.Unspecified, Color.Unspecified, Color.Unspecified, Color.Unspecified, Color.Unspecified)
}

private val DarkNara = NaraColors(
    surfaceHigh = Color(0xFF18212B), accent = Color(0xFF7DF9FF), onAccent = Color(0xFF031418),
    verified = Color(0xFF7DF9FF), userShared = Color(0xFF8FA8FF), warning = Color(0xFFFFC857), outline = Color(0xFF263341))
// Light theme: own palette. Cyan fails contrast on white, so the accent is a deep teal-blue (7.0:1 on #F6F8FA).
private val LightNara = NaraColors(
    surfaceHigh = Color(0xFFE9EEF3), accent = Color(0xFF00677A), onAccent = Color.White,
    verified = Color(0xFF00677A), userShared = Color(0xFF3F51B5), warning = Color(0xFF8A5A00), outline = Color(0xFFD3DBE3))

private val Dark = darkColorScheme(
    background = Color(0xFF090C10), surface = Color(0xFF111820), surfaceVariant = Color(0xFF18212B),
    onBackground = Color.White, onSurface = Color.White, onSurfaceVariant = Color(0xFF9AA7B4),
    primary = Color(0xFF7DF9FF), onPrimary = Color(0xFF031418), primaryContainer = Color(0xFF0E3A44),
    secondary = Color(0xFF8FA8FF), error = Color(0xFFFF6B6B), outline = Color(0xFF263341))
private val Light = lightColorScheme(
    background = Color(0xFFF6F8FA), surface = Color.White, surfaceVariant = Color(0xFFE9EEF3),
    onBackground = Color(0xFF0B1118), onSurface = Color(0xFF0B1118), onSurfaceVariant = Color(0xFF52606D),
    primary = Color(0xFF00677A), onPrimary = Color.White, primaryContainer = Color(0xFFCFEFF5),
    secondary = Color(0xFF3F51B5), error = Color(0xFFB3261E), outline = Color(0xFFD3DBE3))

private val T = FontFamily.SansSerif
val NaraTypography = Typography(
    displaySmall = TextStyle(fontFamily = T, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = T, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.25).sp),
    titleMedium = TextStyle(fontFamily = T, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = T, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = T, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = T, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = T, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
)
val NaraShapes = Shapes(
    small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp))

val MaterialTheme.nara: NaraColors @Composable get() = LocalNara.current

enum class ThemeMode { System, Light, Dark }

@Composable
fun NaraTheme(mode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Dark -> true; ThemeMode.Light -> false }
    CompositionLocalProvider(LocalNara provides if (dark) DarkNara else LightNara) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = NaraTypography, shapes = NaraShapes, content = content)
    }
}
