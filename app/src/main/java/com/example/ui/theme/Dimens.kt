package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.unit.dp

/**
 * Layout and motion tokens of the SMART-MATE design system.
 *
 * Screens should use these instead of raw dp values so spacing stays on the 4 dp grid.
 */

/** Spacing scale: 4 / 8 / 12 / 16 / 24 / 32. */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** Horizontal inset for screen content. */
    val screen = 16.dp
}

/** Corner radii: 4 / 6 / 8, plus a pill radius. */
object Radius {
    val xs = 4.dp
    val sm = 6.dp
    val md = 8.dp
    val full = 9999.dp
}

/** Interaction timings. State changes are near-instant; surfaces may animate in. */
object Motion {
    const val StateChangeMs = 100
    const val SurfaceEnterMs = 200
    const val SurfaceExitMs = 150

    /** `cubic-bezier(0.2, 0, 0, 1)` from the design system. */
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}
