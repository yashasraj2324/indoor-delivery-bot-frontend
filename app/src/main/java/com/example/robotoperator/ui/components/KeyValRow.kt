package com.example.robotoperator.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

/**
 * One label/value row of the telemetry and delivery detail lists.
 *
 * Values are right-aligned; machine-readable values use the monospace family so digits line up
 * between rows.
 */
@Composable
fun KeyValRow(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    isMonospace: Boolean = false,
    valueColor: Color = TextPrimary,
    showDivider: Boolean = true,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else Modifier

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier)
            .background(PureWhite)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screen, vertical = Spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = SmartMateType.labelMd,
                color = TextSecondary,
                modifier = Modifier.weight(0.4f).padding(end = Spacing.md)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(0.6f),
                horizontalArrangement = Arrangement.End
            ) {
                if (value != null) {
                    Text(
                        text = value,
                        modifier = Modifier.weight(1f, fill = false),
                        textAlign = TextAlign.End,
                        style = if (isMonospace) SmartMateType.monoSm else SmartMateType.bodyMd,
                        color = valueColor
                    )
                }
                if (trailingContent != null) {
                    Spacer(modifier = Modifier.width(Spacing.sm))
                    trailingContent()
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = BorderHairline,
                modifier = Modifier.padding(horizontal = Spacing.screen)
            )
        }
    }
}
