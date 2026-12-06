package com.example.robotoperator.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

/**
 * Compact status badge: coloured container, hairline border, status dot and a monospace label.
 *
 * Matches the design system's `badge-*` component. Colour alone never carries the meaning — the
 * label always states the status in words.
 */
@Composable
fun StatusBadge(
    status: String,
    modifier: Modifier = Modifier
) {
    val cleanStatus = status.trim().uppercase()
    val (bgColor, textColor, dotColor) = when (cleanStatus) {
        "ONLINE", "OK", "TRACKING", "SAFE", "COMPLETED", "ACTIVE", "GO_TO_SOURCE", "GO_TO_DESTINATION", "DELIVERED", "CONFIGURED" ->
            Triple(StatusGreenBg, OnSuccessContainer, StatusGreen)

        "PAUSED", "SLOW", "REPLAN", "RELOCATING", "WARNING", "WARN", "STALE", "AT_SOURCE", "ARRIVED", "RETURN_HOME" ->
            Triple(StatusAmberBg, OnWarningContainer, StatusAmber)

        "EMERGENCY_STOP", "STOP", "LOST", "FAULT", "CANCELLED", "FAILED", "ERROR", "CRITICAL" ->
            Triple(StatusRedBg, OnDangerContainer, StatusRed)

        else ->
            Triple(StatusGreyBg, TextSecondary, StatusGrey)
    }

    val shape = RoundedCornerShape(Radius.xs)
    Row(
        modifier = modifier
            .border(1.dp, BorderHairline, shape)
            .background(bgColor, shape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(dotColor, RoundedCornerShape(Radius.full))
        )
        Text(
            text = cleanStatus.replace("_", " "),
            style = SmartMateType.labelMono,
            color = textColor
        )
    }
}
