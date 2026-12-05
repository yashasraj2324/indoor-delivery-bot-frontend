package com.example.robotoperator.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

/**
 * Backend emergency-stop banner.
 *
 * The wording is deliberately unchanged: a recorded backend stop is not evidence that the motors
 * physically stopped, and only `physicalExecutionConfirmed == true` may claim otherwise.
 */
@Composable
fun EStopBanner(
    errorMessage: String?,
    physicalExecutionConfirmed: Boolean?,
    canReset: Boolean,
    isResetting: Boolean,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StatusRed)
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Backend emergency-stop state",
                    tint = PureWhite,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Column {
                    Text(
                        text = "BACKEND E-STOP STATE",
                        style = SmartMateType.labelEstop,
                        color = PureWhite
                    )
                    Text(
                        text = "A backend stop request/state is recorded; physical execution is not implied.",
                        style = SmartMateType.bodySm,
                        color = PureWhite.copy(alpha = 0.9f)
                    )
                }
            }

            if (canReset) Button(
                onClick = onResetClick,
                enabled = !isResetting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureWhite,
                    contentColor = StatusRed
                ),
                shape = RoundedCornerShape(Radius.xs),
                contentPadding = PaddingValues(horizontal = Spacing.md, vertical = 6.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("reset_estop_button")
            ) {
                if (isResetting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = StatusRed,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "Reset E-Stop",
                        style = SmartMateType.labelMd
                    )
                }
            }
        }

        Text(
            text = "Physical execution confirmation: ${when (physicalExecutionConfirmed) {
                true -> "confirmed by backend"
                false -> "not confirmed"
                null -> "not reported by backend"
            }}",
            style = SmartMateType.bodySm,
            color = PureWhite
        )

        if (!errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.xs))
                    .background(PureWhite.copy(alpha = 0.15f))
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
            ) {
                Text(
                    text = errorMessage,
                    style = SmartMateType.monoSm,
                    color = PureWhite
                )
            }
        }
    }
}
