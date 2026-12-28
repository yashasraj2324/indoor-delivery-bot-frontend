package com.example.robotoperator.ui.screens.console

import com.example.ui.theme.Radius
import com.example.ui.theme.SmartMateType
import com.example.ui.theme.Spacing
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.SourceCodeProFamily

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.robot.RoverScene
import com.example.robotoperator.state.RobotStateHolder
import com.example.robotoperator.ui.components.RoverTwin
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.ActionBlue
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.ui.theme.SurfaceCanvas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.input.pointer.pointerInput
import com.example.robotoperator.data.robot.ManualDrive
import com.example.robotoperator.data.prefs.ServerSettingsStore

/**
 * The rover console: the live 3D twin, the link to the rover and the manual
 * drive pad.
 *
 * Everything goes through the backend (the ROS 2 rover's single control path), so it is audited: live
 * pose and 3D twin, hold-to-drive manual control with E-STOP, and Admin Mode 1 route recording.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoverConsoleScreen(
    apiClient: ApiClient,
    settingsStore: ServerSettingsStore,
    stateHolder: RobotStateHolder,
    onNavigateBack: () -> Unit,
    onOpenFullScreenTwin: () -> Unit = {},
    showMapping: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val robotStatus by stateHolder.robotStatus.collectAsState()
    val roverTelemetry by stateHolder.roverTelemetry.collectAsState()
    val currentPose by stateHolder.currentPose.collectAsState()

    var linkMessage by remember { mutableStateOf<String?>(null) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var speed by remember { mutableStateOf(ManualDrive.DEFAULT_SPEED_MPS.toFloat()) }
    var estopBusy by remember { mutableStateOf(false) }
    var holdJob by remember { mutableStateOf<Job?>(null) }
    val scene = remember(robotStatus, roverTelemetry, currentPose) {
        RoverScene.fromRelay(roverTelemetry, currentPose, robotStatus)
    }

    /** One drive command to the backend. Returns false when it was refused, so a held key stops repeating. */
    suspend fun sendDrive(direction: String): Boolean = try {
        apiClient.getService().driveRover(ManualDrive.request(direction, speed.toDouble()))
        linkError = null
        linkMessage = if (direction == "S") "Stopped" else null
        true
    } catch (e: CancellationException) {
        throw e
    } catch (t: Exception) {
        linkError = ApiErrorParser.parse(t).message
        false
    }

    /** Hold-to-drive: repeat every [ManualDrive.REPEAT_MS] while pressed; the rover stops by itself if they stop. */
    fun startHold(direction: String) {
        holdJob?.cancel()
        holdJob = scope.launch {
            while (isActive) {
                if (!sendDrive(direction)) break
                delay(ManualDrive.REPEAT_MS)
            }
        }
    }

    fun stopHold() {
        holdJob?.cancel()
        holdJob = null
        scope.launch { sendDrive("S") }
    }
    DisposableEffect(Unit) { onDispose { holdJob?.cancel() } }
    val hold: (String) -> Unit = { d -> if (d == "S") stopHold() else startHold(d) }

    Scaffold(
        containerColor = SurfaceCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Text(
                            text = "ROVER 3D CONSOLE",
                            style = SmartMateType.labelMono,
                            color = TextPrimary
                        )
                        StatusBadge(status = robotStatus.status.ifBlank { "UNKNOWN" })
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("rover_console_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenFullScreenTwin,
                        modifier = Modifier.testTag("rover_console_fullscreen")
                    ) {
                        Icon(Icons.Default.OpenInFull, contentDescription = "Open full-screen twin")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PureWhite)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(SurfaceCanvas)
                .verticalScroll(rememberScrollState())
                .padding(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            // The 3D twin, headed the way the design heads it.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.md))
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .background(PureWhite)
                    .testTag("rover_console_twin")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${robotStatus.name.ifBlank { "ROVER-01" }} · 3D TWIN",
                            style = SmartMateType.labelMono,
                            color = TextSecondary,
                            maxLines = 1
                        )
                        Text(
                            text = "LAST SEEN ${robotStatus.last_seen?.let { it.substringAfter('T').take(8).ifBlank { it } } ?: "--"}",
                            style = SmartMateType.monoSm,
                            color = TextTertiary,
                            maxLines = 1
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = roverTelemetry.front_distance_cm?.let {
                                "FRONT ${it.toInt()} cm"
                            } ?: "FRONT --",
                            style = SmartMateType.monoSm,
                            color = TextSecondary
                        )
                        Text(
                            text = "SIDE ${scene.sideCm.toInt()} cm",
                            style = SmartMateType.monoSm,
                            color = TextSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .background(SurfaceCanvas)
                ) {
                    RoverTwin(
                        scene = scene,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(Spacing.sm),
                        horizontalAlignment = Alignment.End
                    ) {
                        StatusBadge(status = robotStatus.status.ifBlank { "UNKNOWN" })
                    }
                }

            }

            // Manual drive. The backend forwards it to the rover and logs it.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.md))
                    .background(PureWhite)
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = "MANUAL DRIVE",
                    style = SmartMateType.labelMono,
                    color = TextSecondary
                )
                // Diamond pad, matching the design's 3x3 layout with named keys.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        DriveKey("FWD", "▲", "F", "drive_forward", onHoldStart = hold, onHoldEnd = ::stopHold, modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        DriveKey("LEFT", "◀", "L", "drive_left", onHoldStart = hold, onHoldEnd = ::stopHold, modifier = Modifier.weight(1f))
                        DriveKey("STOP", "■", "S", "drive_stop", onHoldStart = hold, onHoldEnd = ::stopHold, isStop = true, modifier = Modifier.weight(1f))
                        DriveKey("RIGHT", "▶", "R", "drive_right", onHoldStart = hold, onHoldEnd = ::stopHold, modifier = Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        DriveKey("BACK", "▼", "B", "drive_back", onHoldStart = hold, onHoldEnd = ::stopHold, modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Speed",
                        style = SmartMateType.labelMd,
                        color = TextSecondary
                    )
                    Text(
                        text = "%.2f m/s".format(speed),
                        style = SmartMateType.monoSm,
                        color = TextPrimary
                    )
                }
                Slider(
                    value = speed,
                    onValueChange = { speed = it },
                    valueRange = ManualDrive.MIN_SPEED_MPS.toFloat()..ManualDrive.MAX_SPEED_MPS.toFloat(),
                    modifier = Modifier.fillMaxWidth().testTag("drive_speed")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("%.2f".format(ManualDrive.MIN_SPEED_MPS), style = SmartMateType.monoSm, color = TextTertiary)
                    Text("%.2f".format(ManualDrive.MAX_SPEED_MPS), style = SmartMateType.monoSm, color = TextTertiary)
                }
                Text(
                    text = "Hold a key to drive; the rover stops when you let go or if the connection drops. Needs Mode 1 recording (manual mode).",
                    style = SmartMateType.bodySm,
                    color = TextSecondary
                )
                linkMessage?.let { Text(it, style = SmartMateType.monoSm, color = StatusGreen, modifier = Modifier.testTag("drive_message")) }
                linkError?.let { Text(it, style = SmartMateType.monoSm, color = StatusRed, modifier = Modifier.testTag("drive_error")) }
            }

            // Emergency stop.
            Button(
                onClick = {
                    estopBusy = true
                    holdJob?.cancel()
                    scope.launch {
                        try {
                            apiClient.getService().emergencyStop()
                            linkMessage = "E-STOP requested"
                            linkError = null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Exception) {
                            linkError = ApiErrorParser.parse(t).message
                        } finally {
                            estopBusy = false
                        }
                    }
                },
                enabled = !estopBusy,
                shape = RoundedCornerShape(Radius.md),
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("console_estop")
            ) {
                Text(
                    "EMERGENCY STOP",
                    style = SmartMateType.labelEstop
                )
            }
            Text(
                text = "Requests a stop. Physical motor stop is not confirmed.",
                style = SmartMateType.bodySm,
                color = StatusAmber
            )

            // Admin Mode 1 route recording through the backend (ROS 2 rover). Never composed for regular users.
            if (showMapping) MappingPanel(apiClient)

        }
    }
}

/** One key of the manual-drive diamond. Moving keys repeat while held; STOP acts on tap. */
@Composable
private fun RowScope.DriveKey(
    label: String,
    glyph: String,
    direction: String,
    tag: String,
    onHoldStart: (String) -> Unit,
    onHoldEnd: () -> Unit,
    isStop: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(Radius.xs))
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.xs))
            .pointerInput(direction) {
                detectTapGestures(onPress = {
                    if (isStop) { onHoldStart(direction); return@detectTapGestures }
                    onHoldStart(direction)
                    tryAwaitRelease()               // finger up, cancelled or moved away: always stop
                    onHoldEnd()
                })
            }
            .testTag(tag)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = glyph, style = SmartMateType.titleMd, color = if (isStop) StatusRed else TextPrimary)
            Text(text = label, style = SmartMateType.labelMono, color = if (isStop) StatusRed else TextSecondary)
        }
    }
}
