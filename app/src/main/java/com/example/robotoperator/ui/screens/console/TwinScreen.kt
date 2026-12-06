package com.example.robotoperator.ui.screens.console

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.data.robot.RoverLinkState
import com.example.robotoperator.data.robot.RoverScene
import com.example.robotoperator.data.robot.RoverTwinController
import com.example.robotoperator.state.RobotStateHolder
import com.example.robotoperator.ui.components.RoverTwin
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.ActionBlue
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Radius
import com.example.ui.theme.SmartMateType
import com.example.ui.theme.Spacing
import com.example.ui.theme.StatusRed
import com.example.ui.theme.SurfaceCanvas
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Full-screen 3D twin.
 *
 * The design's expanded twin view: a minimal top bar, the twin filling the viewport, a compact
 * telemetry strip and the E-stop bar. It reads the rover's own report through [RoverTwinController],
 * so it shows reported telemetry only. An E-stop here still goes through the backend and never
 * claims that the motors physically stopped.
 */
@Composable
fun TwinScreen(
    apiClient: ApiClient,
    settingsStore: ServerSettingsStore,
    stateHolder: RobotStateHolder,
    onNavigateBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val robotStatus by stateHolder.robotStatus.collectAsState()
    val roverTelemetry by stateHolder.roverTelemetry.collectAsState()
    val currentPose by stateHolder.currentPose.collectAsState()

    val twinController = remember(settingsStore) { RoverTwinController(settingsStore, scope) }
    val twinState by twinController.state.collectAsState()
    LaunchedEffect(Unit) { twinController.start() }
    DisposableEffect(Unit) { onDispose { twinController.stop() } }

    LaunchedEffect(robotStatus, roverTelemetry, currentPose) {
        twinController.updateRelay(RoverScene.fromRelay(roverTelemetry, currentPose, robotStatus))
    }

    var busy by remember { mutableStateOf(false) }
    var estopMessage by remember { mutableStateOf<String?>(null) }
    var estopError by remember { mutableStateOf<String?>(null) }

    BackHandler { onNavigateBack() }

    Surface(modifier = Modifier.fillMaxSize(), color = SurfaceCanvas) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal full-screen top bar
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PureWhite)
                        .padding(horizontal = Spacing.xs, vertical = Spacing.xs)
                        .heightIn(min = 56.dp),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("twin_back")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloseFullscreen,
                            contentDescription = "Exit full screen",
                            tint = TextPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SMART-MATE-01 · 3D TWIN",
                            style = SmartMateType.labelMono,
                            color = TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "LAST SEEN ${robotStatus.last_seen ?: "never"}",
                            style = SmartMateType.monoSm,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                    StatusBadge(status = linkLabel(twinState.link))
                }
                HorizontalDivider(color = BorderHairline)
            }

            // Main twin viewport
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge(status = linkLabel(twinState.link))
                    StatusBadge(status = "ONLINE")
                    Text(
                        text = "MODE: ${robotStatus.control_mode.ifBlank { "UNKNOWN" }} · SLOT ${roverTelemetry.selected_route?.let { "%02d".format(it) } ?: "--"}",
                        style = SmartMateType.monoSm,
                        color = TextSecondary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.testTag("twin_mode")
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.md))
                        .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                        .testTag("twin_canvas")
                ) {
                    RoverTwin(
                        scene = twinState.scene ?: RoverScene(),
                        modifier = Modifier.fillMaxSize(),
                        showHud = false
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    TelemetryTile(
                        label = "FRONT",
                        value = "${(twinState.scene ?: RoverScene()).frontCm.toInt()} cm",
                        tag = "twin_telemetry_front",
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = "SIDE",
                        value = "${(twinState.scene ?: RoverScene()).sideCm.toInt()} cm",
                        tag = "twin_telemetry_side",
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = "SPEED",
                        value = "PWM ${(twinState.scene ?: RoverScene()).speed}",
                        tag = "twin_telemetry_speed",
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Reported telemetry only — not verified physical safety.",
                    style = SmartMateType.bodySm,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Bottom E-stop bar
            Column {
                HorizontalDivider(color = BorderHairline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PureWhite)
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    estopMessage?.let {
                        Text(it, style = SmartMateType.bodySm, color = TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                    estopError?.let {
                        Text(it, style = SmartMateType.bodySm, color = StatusRed, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                    Button(
                        onClick = {
                            if (busy) return@Button
                            busy = true
                            estopMessage = null
                            estopError = null
                            scope.launch {
                                try {
                                    apiClient.getService().emergencyStop()
                                    estopMessage = "E-STOP requested. Waiting for the backend to report the state."
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (t: Exception) {
                                    estopError = ApiErrorParser.parse(t).message
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(Radius.sm),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusRed,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("twin_estop")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "  EMERGENCY STOP",
                            style = SmartMateType.labelEstop
                        )
                    }
                    Text(
                        text = "Requests a stop. Physical motor stop is not confirmed.",
                        style = SmartMateType.bodySm,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    tag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.md))
            .background(PureWhite)
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
            .padding(Spacing.sm)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(label, style = SmartMateType.labelMono, color = TextSecondary, maxLines = 1)
        Text(value, style = SmartMateType.titleMd, color = TextPrimary, maxLines = 1)
    }
}

private fun linkLabel(link: RoverLinkState): String = when (link) {
    RoverLinkState.DIRECT -> "DIRECT"
    RoverLinkState.VIA_BACKEND -> "VIA BACKEND"
    RoverLinkState.UNREACHABLE -> "UNREACHABLE"
}
