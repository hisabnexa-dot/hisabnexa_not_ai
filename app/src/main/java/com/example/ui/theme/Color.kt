package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Official HisabNexa White + Deep Blue Premium Palette
val DeepNavy = Color(0xFF071B4A)
val PrimaryBlue = Color(0xFF0B3D91)
val RoyalBlue = Color(0xFF2563EB)
val SkyBlue = Color(0xFF38BDF8)
val CyanAccent = Color(0xFF22D3EE)
val PurpleAccent = Color(0xFF7C3AED)

val BackgroundIce = Color(0xFFF3F7FF)
val CardWhite = Color(0xFFFFFFFF)
val PrimaryTextNavy = Color(0xFF0F2254)
val SecondaryTextSlate = Color(0xFF475569)
val BorderLight = Color(0xFFD6E2FF)

val SuccessGreen = Color(0xFF16A34A)
val WarningAmber = Color(0xFFF59E0B)
val ErrorRed = Color(0xFFDC2626)

// Dark Mode Deep Navy Surfaces
val DarkBackgroundNavy = Color(0xFF050E26)
val DarkSurfaceNavy = Color(0xFF0A193D)
val DarkSurfaceElevated = Color(0xFF102454)
val DarkBorderNavy = Color(0xFF1E3A7A)
val DarkTextPrimary = Color(0xFFF1F5F9)
val DarkTextSecondary = Color(0xFF94A3B8)

enum class AccentPreset(val key: String, val label: String, val primary: Color, val secondary: Color) {
    DEEP_BLUE("deep_blue", "Deep Blue", PrimaryBlue, RoyalBlue),
    ROYAL_BLUE("royal_blue", "Royal Blue", RoyalBlue, SkyBlue),
    OCEAN_CYAN("ocean_cyan", "Ocean Cyan", Color(0xFF0369A1), CyanAccent),
    INDIGO_VIOLET("indigo_violet", "Indigo Violet", Color(0xFF4338CA), PurpleAccent)
}
