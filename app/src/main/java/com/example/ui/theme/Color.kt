package com.example.ui.theme

import androidx.compose.ui.graphics.Color

val Slate900 = Color(0xFF0F172A)
val Slate800 = Color(0xFF1E293B)
val Slate700 = Color(0xFF334155)
val Slate600 = Color(0xFF475569)
val Slate500 = Color(0xFF64748B)
val Slate400 = Color(0xFF94A3B8)
val Slate300 = Color(0xFFCBD5E1)
val Slate200 = Color(0xFFE2E8F0)
val Slate100 = Color(0xFFF1F5F9)
val Slate50 = Color(0xFFF8FAFC)
val PureWhite = Color(0xFFFFFFFF)

// Primary Action: Muted technical blue
val ActionBlue = Color(0xFF2563EB)
val ActionBlueHover = Color(0xFF1D4ED8)
val ActionBlueSubtle = Color(0xFFEFF6FF)

// Status Colors
val StatusGreen = Color(0xFF16A34A)
val StatusGreenBg = Color(0xFFF0FDF4)
val StatusGreenBorder = Color(0xFFBBF7D0)

val StatusAmber = Color(0xFFD97706)
val StatusAmberBg = Color(0xFFFFFBEB)
val StatusAmberBorder = Color(0xFFFDE68A)

val StatusRed = Color(0xFFDC2626)
val StatusRedBg = Color(0xFFFEF2F2)
val StatusRedBorder = Color(0xFFFECACA)

val StatusGrey = Color(0xFF64748B)
val StatusGreyBg = Color(0xFFF1F5F9)
val StatusGreyBorder = Color(0xFFCBD5E1)

val BorderHairline = Color(0xFFE2E8F0)
val SurfaceCanvas = Color(0xFFF8FAFC)

// ---------------------------------------------------------------------------
// Design-system aliases
//
// The Stitch design system names colours by role, not by hue. These aliases map
// those role names onto the existing slate/status values so screens can read
// `TextSecondary` instead of guessing which slate step is "secondary".
// ---------------------------------------------------------------------------

/** on-canvas / on-surface */
val TextPrimary = Slate900

/** on-surface-variant */
val TextSecondary = Slate500

/** Muted metadata. */
val TextTertiary = Slate400

/** outline-strong */
val OutlineStrong = Slate300

/** surface-subtle */
val SurfaceSubtle = Slate100

/** Text drawn on a filled success surface. */
val OnSuccess = Color(0xFF272727)

/** Text drawn on a filled warning surface. */
val OnWarning = Color(0xFF2A2A2A)

/** on-success-container */
val OnSuccessContainer = Color(0xFF166534)

/** on-warning-container */
val OnWarningContainer = Color(0xFF92400E)

/** on-danger-container */
val OnDangerContainer = Color(0xFF991B1B)
