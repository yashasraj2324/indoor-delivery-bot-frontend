package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Material 3 slots, mapped onto the three bundled families.
 *
 * Sizes keep their previous values so existing screens do not reflow on this pass. The
 * design-system scale lives in [SmartMateType] and is applied screen by screen.
 *
 * Slots deliberately carry no colour. Text inherits the ambient content colour, so a label inside
 * a filled button renders white instead of taking the surface text colour.
 */
val Typography = Typography(
    headlineLarge = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
)

/**
 * Named styles of the design system.
 *
 * These carry no colour on purpose: they inherit the ambient content colour, so the same style
 * works on a white card and on a coloured status container.
 *
 * Weights are limited to the bundled files. `labelEstop` is 600 rather than the design's 700
 * because no Commissioner 700 is bundled; asking for 700 would render synthetic bold.
 */
object SmartMateType {
    /** 26/32, -0.25 tracking. Large numeric metric. */
    val metricLg = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.25).sp
    )

    /** 20/26, -0.2 tracking. Screen-level heading. */
    val headlineMd = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    )

    /** 18/24, -0.1 tracking. Card or section heading. */
    val headlineSm = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp
    )

    /** 15/20. Row title. */
    val titleMd = TextStyle(
        fontFamily = ArchivoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )

    /** 14/20. Standard body copy. */
    val bodyMd = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )

    /** 12/16. Supporting copy. */
    val bodySm = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )

    /** 14/20. Emphasised label. */
    val labelLg = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )

    /** 12/16. Small label. */
    val labelMd = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )

    /** 11/16, +0.6 tracking. Uppercase machine label. */
    val labelMono = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp
    )

    /** 14/20, +0.8 tracking. E-stop and other safety-critical labels. */
    val labelEstop = TextStyle(
        fontFamily = CommissionerFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.8.sp
    )

    /** 15/20. Metric value at title size, in the machine font. */
    val titleMono = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )

    /** 12/16. Telemetry value. */
    val monoSm = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )

    /** 36/42, bold. Large machine-readable code such as a receiver OTP. */
    val monoXl = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp
    )
}
