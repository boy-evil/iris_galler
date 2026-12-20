package com.iris.gallery.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.iris.gallery.data.AccentColor
import com.iris.gallery.data.ThemeMode

private val irisShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val irisType = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Medium),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
)

private fun neutralPalette(dark: Boolean, black: Boolean) = if (dark) {
    val canvas = if (black) Color.Black else Color(0xFF101012)
    val card = if (black) Color(0xFF141416) else Color(0xFF1D1D20)
    darkColorScheme(
        background = canvas, surface = canvas, onBackground = Color(0xFFF5F5F7),
        surfaceContainerLowest = canvas, surfaceContainerLow = card, surfaceContainer = card,
        surfaceContainerHigh = Color(0xFF262629), surfaceContainerHighest = Color(0xFF313134),
        surfaceVariant = Color(0xFF303034), onSurface = Color(0xFFF5F5F7),
        onSurfaceVariant = Color(0xFFAEAFB6), outline = Color(0xFF85858C),
        outlineVariant = Color(0xFF39393D), surfaceTint = Color.Transparent,
    )
} else {
    val canvas = Color(0xFFF6F6F8)
    lightColorScheme(
        background = canvas, surface = canvas, onBackground = Color(0xFF161619),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
        surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
        surfaceContainerHighest = Color(0xFFEAEAEF), surfaceVariant = Color(0xFFECECF0),
        onSurface = Color(0xFF161619), onSurfaceVariant = Color(0xFF676871),
        outline = Color(0xFF888991), outlineVariant = Color(0xFFE4E4E9),
        surfaceTint = Color.Transparent,
    )
}

@Composable
fun IrisTheme(
    accentColor: AccentColor = AccentColor.IRIS,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isSystemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val base = neutralPalette(isDark, amoledBlack)
    val colors = if (accentColor == AccentColor.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        base.copy(
            primary = dynamic.primary, onPrimary = dynamic.onPrimary,
            primaryContainer = dynamic.primaryContainer, onPrimaryContainer = dynamic.onPrimaryContainer,
            secondary = dynamic.secondary, onSecondary = dynamic.onSecondary,
            secondaryContainer = dynamic.secondaryContainer, onSecondaryContainer = dynamic.onSecondaryContainer,
            tertiary = dynamic.tertiary, onTertiary = dynamic.onTertiary,
            tertiaryContainer = dynamic.tertiaryContainer, onTertiaryContainer = dynamic.onTertiaryContainer,
            inversePrimary = dynamic.inversePrimary,
        )
    } else {
        val accent = when (accentColor) {
            AccentColor.IRIS -> Color(0xFF7442DF)
            AccentColor.MATERIAL_YOU, AccentColor.LAPIS_MESOPOTAMIA -> Color(0xFF0866E9)
            AccentColor.EMERALD -> Color(0xFF00796A)
            AccentColor.ISHTAR_AMBER -> Color(0xFFBA5400)
            AccentColor.ROSE -> Color(0xFFCA175C)
            AccentColor.MONOCHROME -> base.onSurface
        }
        val primary = if (isDark) lerp(accent, Color.White, 0.46f) else accent
        val container = lerp(base.surfaceContainer, primary, if (isDark) 0.18f else 0.11f)
        val ink = if (isDark) Color.Black else Color.White
        base.copy(
            primary = primary, onPrimary = ink, primaryContainer = container, onPrimaryContainer = primary,
            secondary = primary, onSecondary = ink, secondaryContainer = container, onSecondaryContainer = primary,
            tertiary = primary, onTertiary = ink, tertiaryContainer = container, onTertiaryContainer = primary,
            inversePrimary = if (isDark) accent else lerp(primary, Color.White, 0.55f),
        )
    }

    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window
            if (window != null) {
                val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(colorScheme = colors, shapes = irisShapes, typography = irisType, content = content)
}
