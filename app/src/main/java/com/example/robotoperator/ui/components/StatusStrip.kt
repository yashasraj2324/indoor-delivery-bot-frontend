package com.example.robotoperator.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.model.RobotStatus
import com.example.robotoperator.data.model.normalizedConnectionState
import com.example.robotoperator.data.model.safetyTelemetryContext
import com.example.robotoperator.data.model.safetyTelemetryLabel
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusStrip(
    robotStatus: RobotStatus,
    isLiveConnected: Boolean,
    canAdministerRobot: Boolean,
    onEStopClick: () -> Unit,
    onOpenConsoleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val connectionState = normalizedConnectionState(robotStatus.connection_state)
    val mode = robotStatus.control_mode.ifBlank { "MANUAL" }
    val safety = safetyTelemetryLabel(robotStatus.safety_state)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Slate900)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Status and Mode Pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                // Online/Offline pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(
                            when (connectionState) {
                                "ONLINE" -> StatusGreen.copy(alpha = 0.2f)
                                "STALE" -> StatusAmber.copy(alpha = 0.2f)
                                else -> StatusGrey.copy(alpha = 0.2f)
                            },
                            RoundedCornerShape(Radius.xs)
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(when (connectionState) {
                                "ONLINE" -> StatusGreen
                                "STALE" -> StatusAmber
                                else -> StatusGrey
                            })
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = connectionState,
                        color = PureWhite,
                        style = SmartMateType.labelMono
                    )
                }

                // Control Mode, reported by the rover. The rover owns its own
                // modes, so this is a read out and not a switch.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(Slate800, RoundedCornerShape(Radius.xs))
                        .clip(RoundedCornerShape(Radius.xs))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("mode_readout")
                ) {
                    Text(
                        text = "MODE:",
                        color = TextTertiary,
                        style = SmartMateType.labelMono
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = mode,
                        color = when (mode.uppercase()) {
                            "AUTONOMOUS" -> ActionBlueSubtle
                            "STOPPED" -> StatusAmber
                            else -> PureWhite
                        },
                        style = SmartMateType.labelMono
                    )
                }

                // 3D console quick access
                if (canAdministerRobot && onOpenConsoleClick != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(Slate800, RoundedCornerShape(Radius.xs))
                            .clip(RoundedCornerShape(Radius.xs))
                            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpenConsoleClick)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("open_rover_console")
                    ) {
                        Text(
                            text = "3D",
                            color = OutlineStrong,
                            style = SmartMateType.labelMono
                        )
                    }
                }

                // Live Feed indicator
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (isLiveConnected) StatusGreen else StatusAmber)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (isLiveConnected) "LIVE" else "OFFLINE",
                        color = if (isLiveConnected) TextTertiary else StatusAmber,
                        style = SmartMateType.labelMono
                    )
                }
            }

            // Right Group: administrator-only E-STOP button
            if (canAdministerRobot) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 84.dp, minHeight = 36.dp)
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(StatusRed)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onEStopClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("e_stop_pinned_button")
                ) {
                    Text(
                        text = "REQ E-STOP",
                        color = PureWhite,
                        style = SmartMateType.labelMono
                    )
                }
            }
        }

        Text(
            text = "Last seen: ${robotStatus.last_seen ?: "unknown"}. ${safetyTelemetryContext(connectionState, isLiveConnected)}",
            color = TextTertiary,
            style = SmartMateType.labelMono,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp)
        )
    }
}
