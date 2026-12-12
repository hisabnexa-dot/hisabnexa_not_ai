package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val HisabNexaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun HisabNexaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentPreset: AccentPreset = AccentPreset.DEEP_BLUE,
    isBangla: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = if (accentPreset == AccentPreset.DEEP_BLUE) SkyBlue else accentPreset.secondary,
            onPrimary = DeepNavy,
            primaryContainer = PrimaryBlue,
            onPrimaryContainer = Color.White,
            secondary = CyanAccent,
            onSecondary = DeepNavy,
            secondaryContainer = DarkSurfaceElevated,
            onSecondaryContainer = SkyBlue,
            tertiary = PurpleAccent,
            onTertiary = Color.White,
            background = DarkBackgroundNavy,
            onBackground = DarkTextPrimary,
            surface = DarkSurfaceNavy,
            onSurface = DarkTextPrimary,
            surfaceVariant = DarkSurfaceElevated,
            onSurfaceVariant = DarkTextSecondary,
            outline = DarkBorderNavy,
            outlineVariant = DarkBorderNavy.copy(alpha = 0.6f),
            error = ErrorRed,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = accentPreset.primary,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDBEAFE),
            onPrimaryContainer = DeepNavy,
            secondary = accentPreset.secondary,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE0F2FE),
            onSecondaryContainer = PrimaryTextNavy,
            tertiary = PurpleAccent,
            onTertiary = Color.White,
            background = BackgroundIce,
            onBackground = PrimaryTextNavy,
            surface = CardWhite,
            onSurface = PrimaryTextNavy,
            surfaceVariant = Color(0xFFEEF2FF),
            onSurfaceVariant = SecondaryTextSlate,
            outline = BorderLight,
            outlineVariant = BorderLight.copy(alpha = 0.7f),
            error = ErrorRed,
            onError = Color.White
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = hisabNexaTypography(isBangla = isBangla),
        shapes = HisabNexaShapes,
        content = content
    )
}
