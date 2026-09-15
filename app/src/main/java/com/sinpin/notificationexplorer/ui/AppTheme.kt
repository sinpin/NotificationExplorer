package com.sinpin.notificationexplorer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sinpin.notificationexplorer.R

// ── Inter font family (bundled in res/font/) ──────────────────────────────────
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular,   FontWeight.Normal),
    Font(R.font.inter_medium,    FontWeight.Medium),
    Font(R.font.inter_semibold,  FontWeight.SemiBold),
    Font(R.font.inter_bold,      FontWeight.Bold),
)

// ── Typography ────────────────────────────────────────────────────────────────
private val AppTypography = Typography(
    displayLarge  = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold,     fontSize = 57.sp),
    displayMedium = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold,     fontSize = 45.sp),
    displaySmall  = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal,   fontSize = 36.sp),
    headlineLarge = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 32.sp),
    headlineMedium= TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 28.sp),
    headlineSmall = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleLarge    = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium   = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium,   fontSize = 16.sp),
    titleSmall    = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium,   fontSize = 14.sp),
    bodyLarge     = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal,   fontSize = 16.sp),
    bodyMedium    = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal,   fontSize = 14.sp),
    bodySmall     = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal,   fontSize = 12.sp),
    labelLarge    = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium,   fontSize = 14.sp),
    labelMedium   = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium,   fontSize = 12.sp),
    labelSmall    = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium,   fontSize = 11.sp),
)

// ── Light scheme ──────────────────────────────────────────────────────────────
private val LightColors = lightColorScheme(
    primary            = WATeal,
    onPrimary          = Color.White,
    primaryContainer   = Color(0xFF9DE3D3),
    onPrimaryContainer = Color(0xFF00201B),
    secondary          = WAGreen,
    onSecondary        = Color.White,
    secondaryContainer = Color(0xFFB7EFD0),
    onSecondaryContainer = Color(0xFF00210D),
    tertiary           = WABlue,
    onTertiary         = Color.White,
    background         = Color(0xFFF0F2F5),
    onBackground       = Color(0xFF1C1B1F),
    surface            = Color.White,
    onSurface          = Color(0xFF1C1B1F),
    surfaceVariant     = Color(0xFFF0F2F5),
    onSurfaceVariant   = Color(0xFF49454F),
    outline            = Color(0xFF79747E),
    error              = Color(0xFFBA1A1A),
    onError            = Color.White,
)

// ── Dark scheme ───────────────────────────────────────────────────────────────
private val DarkColors = darkColorScheme(
    primary            = WAGreen,
    onPrimary          = Color(0xFF003826),
    primaryContainer   = WADarkGreen,
    onPrimaryContainer = Color(0xFF9DE3D3),
    secondary          = Color(0xFF72D8A4),
    onSecondary        = Color(0xFF003822),
    background         = Color(0xFF111B21),
    onBackground       = Color(0xFFE9EDE0),
    surface            = Color(0xFF1F2C34),
    onSurface          = Color(0xFFE9EDE0),
    surfaceVariant     = Color(0xFF2A3942),
    onSurfaceVariant   = Color(0xFFCBC4CF),
    outline            = Color(0xFF958E99),
    error              = Color(0xFFFFB4AB),
    onError            = Color(0xFF690005),
)

/**
 * Top-level Material 3 theme wrapper.
 * [darkTheme] is driven by user settings:
 *   0 = System default, 1 = Always Light, 2 = Always Dark
 */
@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography  = AppTypography,
        content     = content
    )
}
