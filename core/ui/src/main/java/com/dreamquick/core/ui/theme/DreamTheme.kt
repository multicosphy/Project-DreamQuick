package com.dreamquick.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamquick.core.ui.R

private val Paper = lightColorScheme(
    primary = Color(0xFF285E62), onPrimary = Color.White,
    primaryContainer = Color(0xFFD8EAE6), onPrimaryContainer = Color(0xFF123C40),
    secondary = Color(0xFF835D2B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0E4CF), onSecondaryContainer = Color(0xFF533B1A),
    tertiary = Color(0xFF66667E), tertiaryContainer = Color(0xFFE6E4EF),
    background = Color(0xFFF8F6F0), surface = Color(0xFFF8F6F0),
    onBackground = Color(0xFF172B35), onSurface = Color(0xFF172B35),
    surfaceVariant = Color(0xFFECECE5), onSurfaceVariant = Color(0xFF526166),
    surfaceContainer = Color(0xFFEFEEE8), surfaceContainerHighest = Color(0xFFE9E9E1),
    surfaceContainerLow = Color(0xFFF4F2EC), surfaceContainerHigh = Color(0xFFEDECE5),
    outline = Color(0xFF758388), outlineVariant = Color(0xFFD3D8D3),
    error = Color(0xFFA43630), surfaceTint = Color(0xFF285E62),
)
private val Night = darkColorScheme(
    primary = Color(0xFFA6D9D4), onPrimary = Color(0xFF0A3438),
    primaryContainer = Color(0xFF1C4548), onPrimaryContainer = Color(0xFFCAEFED),
    secondary = Color(0xFFE9CB96), onSecondary = Color(0xFF402E15),
    secondaryContainer = Color(0xFF4E402A), onSecondaryContainer = Color(0xFFFFE4B7),
    tertiary = Color(0xFFCCC7DD), tertiaryContainer = Color(0xFF38354A),
    background = Color(0xFF0B1827), surface = Color(0xFF0B1827),
    onBackground = Color(0xFFEAE7DD), onSurface = Color(0xFFEAE7DD),
    surfaceVariant = Color(0xFF1C2E40), onSurfaceVariant = Color(0xFFAEBFCB),
    surfaceContainer = Color(0xFF132435), surfaceContainerHighest = Color(0xFF203648),
    surfaceContainerLow = Color(0xFF112232), surfaceContainerHigh = Color(0xFF1B3043),
    outline = Color(0xFF869DAA), outlineVariant = Color(0xFF324456),
    error = Color(0xFFFFABA6), surfaceTint = Color(0xFFA6D9D4),
)
private val book = FontFamily(Font(R.font.lake_serif))
private fun heading(size: Int, height: Int) = TextStyle(
    fontFamily = book, fontSize = size.sp, lineHeight = height.sp, letterSpacing = 0.25.sp,
)
private val type = Typography(
    displayLarge = heading(54, 67), displayMedium = heading(44, 56), displaySmall = heading(36, 48),
    headlineLarge = heading(32, 43), headlineMedium = heading(28, 39), headlineSmall = heading(24, 34),
    titleLarge = heading(22, 32),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 32.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 24.sp, letterSpacing = 0.1.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
)
private val forms = Shapes(
    small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun DreamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Night else Paper, typography = type, shapes = forms, content = content)
}
