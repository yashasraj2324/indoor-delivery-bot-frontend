package com.example.robotoperator.ui.screens.console

import com.example.ui.theme.Radius
import com.example.ui.theme.TextSecondary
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.DriveRequest
import com.example.robotoperator.data.model.RobotConnectionRequest
import com.example.robotoperator.data.model.SpeedRequest
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.data.robot.RoverLinkState
import com.example.robotoperator.data.robot.RoverPanelsController
import com.example.robotoperator.data.robot.RoverScene
import com.example.robotoperator.data.robot.RoverTwinController
import com.example.robotoperator.state.RobotStateHolder
import com.example.robotoperator.ui.components.RoverTwin
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.ActionBlue
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate800
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.ui.theme.SurfaceCanvas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * The rover console: the live 3D twin, the link to the rover and the manual
 * drive pad.
 *
 * The scene is fed by the rover's own report, read straight from the phone.
 * Manual drive and emergency stop go through the backend, so they are written
 * to the audit log. The route controls, receiver code, camera and event log
 * below talk to the rover directly (see [RoverControlPanels]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoverConsoleScreen(
    apiClient: ApiClient,
    settingsStore: ServerSettingsStore,
    stateHolder: RobotStateHolder,
    onNavigateBack: () -> Unit,
    onOpenFullScreenTwin: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val robotStatus by stateHolder.robotStatus.collectAsState()
    val roverTelemetry by stateHolder.roverTelemetry.collectAsState()
    val currentPose by stateHolder.currentPose.collectAsState()

    var roverIp by remember { mutableStateOf(settingsStore.roverIp) }
    var roverPort by remember { mutableStateOf(settingsStore.roverPort.toString()) }
    var linkMessage by remember { mutableStateOf<String?>(null) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var speed by remember { mutableStateOf(170f) }
    var busy by remember { mutableStateOf(false) }

    val twinController = remember(settingsStore) { RoverTwinController(settingsStore, scope) }
    val twinState by twinController.state.collectAsState()
    LaunchedEffect(Unit) { twinController.start() }
    DisposableEffect(Unit) { onDispose { twinController.stop() } }

    val panelsController = remember(settingsStore) { RoverPanelsController(settingsStore, scope) }
    val panelsState by panelsController.state.collectAsState()
    LaunchedEffect(Unit) { panelsController.start() }
    DisposableEffect(Unit) { onDispose { panelsController.stop() } }

    LaunchedEffect(robotStatus, roverTelemetry, currentPose) {
        twinController.updateRelay(RoverScene.fromRelay(roverTelemetry, currentPose, robotStatus))
    }

    fun drive(direction: String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                apiClient.getService().driveRover(DriveRequest(direction = direction))
                linkMessage = "Drive $direction sent to the rover"
                linkError = null
            } catch (e: CancellationException) {
                throw e
            } catch (t: Exception) {
                linkError = ApiErrorParser.parse(t).message
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        containerColor = SurfaceCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "ROVER 3D CONSOLE",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SourceCodeProFamily,
                            color = Slate800
                        )
                        Text(
                            text = "Live rover twin · the rover's own report",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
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
                    IconButton(
                        onClick = { twinController.start() },
                        modifier = Modifier.testTag("rover_console_reload")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reconnect to the rover")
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // The 3D twin.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .clip(RoundedCornerShape(Radius.md))
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .testTag("rover_console_twin")
            ) {
                RoverTwin(
                    scene = twinState.scene ?: RoverScene(),
                    modifier = Modifier.fillMaxSize()
                )
                StatusBadge(
                    status = when (twinState.link) {
                        RoverLinkState.DIRECT -> "DIRECT"
                        RoverLinkState.VIA_BACKEND -> "VIA BACKEND"
                        RoverLinkState.UNREACHABLE -> "UNREACHABLE"
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                )
            }

            // The link to the rover.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.md))
                    .background(PureWhite)
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "ROVER LINK",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SourceCodeProFamily,
                    color = TextSecondary
                )
                Text(
                    text = "The rover runs its own access point. Put the phone on the SMART-MATE network to read it directly.",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = roverIp,
                        onValueChange = { roverIp = it.trim() },
                        label = { Text("Rover IP") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        enabled = !busy,
                        modifier = Modifier.weight(1f).testTag("rover_ip_field")
                    )
                    OutlinedTextField(
                        value = roverPort,
                        onValueChange = { roverPort = it.filter(Char::isDigit).take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = !busy,
                        modifier = Modifier.width(96.dp).testTag("rover_port_field")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val port = roverPort.toIntOrNull() ?: 80
                            settingsStore.roverIp = roverIp
                            settingsStore.roverPort = port
                            linkMessage = "Rover address saved. Reconnecting…"
                            linkError = null
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(Radius.md),
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue),
                        modifier = Modifier.weight(1f).testTag("rover_link_save")
                    ) { Text("Use this address", fontSize = 13.sp) }
                    OutlinedButton(
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    val port = roverPort.toIntOrNull() ?: 80
                                    apiClient.getService().connectRobotBridge(
                                        RobotConnectionRequest(robot_ip = roverIp, port = port)
                                    )
                                    settingsStore.roverIp = roverIp
                                    settingsStore.roverPort = port
                                    linkMessage = "The backend now talks to $roverIp:$port"
                                    linkError = null
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (t: Exception) {
                                    linkError = ApiErrorParser.parse(t).message
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(Radius.md),
                        modifier = Modifier.weight(1f).testTag("rover_link_backend")
                    ) { Text("Point backend here", fontSize = 13.sp) }
                }
                linkMessage?.let {
                    Text(it, fontSize = 11.sp, fontFamily = SourceCodeProFamily, color = StatusGreen)
                }
                linkError?.let {
                    Text(it, fontSize = 11.sp, fontFamily = SourceCodeProFamily, color = StatusRed)
                }
            }

            // Manual drive. The backend forwards it to the rover and logs it.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.md))
                    .background(PureWhite)
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "MANUAL DRIVE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SourceCodeProFamily,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { drive("L") },
                        enabled = !busy,
                        shape = RoundedCornerShape(Radius.xs),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drive_left")
                    ) { Text("◀") }
                    OutlinedButton(
                        onClick = { drive("F") },
                        enabled = !busy,
                        shape = RoundedCornerShape(Radius.xs),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drive_forward")
                    ) { Text("▲") }
                    OutlinedButton(
                        onClick = { drive("S") },
                        enabled = !busy,
                        shape = RoundedCornerShape(Radius.xs),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drive_stop")
                    ) { Text("■", color = StatusRed) }
                    OutlinedButton(
                        onClick = { drive("R") },
                        enabled = !busy,
                        shape = RoundedCornerShape(Radius.xs),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drive_right")
                    ) { Text("▶") }
                    OutlinedButton(
                        onClick = { drive("B") },
                        enabled = !busy,
                        shape = RoundedCornerShape(Radius.xs),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drive_back")
                    ) { Text("▼") }
                }
                Text(
                    text = "MOTOR PWM  $speed",
                    fontSize = 11.sp,
                    fontFamily = SourceCodeProFamily,
                    color = TextSecondary
                )
                Slider(
                    value = speed,
                    onValueChange = { speed = it },
                    onValueChangeFinished = {
                        scope.launch {
                            try {
                                apiClient.getService().setRoverSpeed(SpeedRequest(value = speed.toInt()))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (t: Exception) {
                                linkError = ApiErrorParser.parse(t).message
                            }
                        }
                    },
                    valueRange = 100f..255f,
                    modifier = Modifier.fillMaxWidth().testTag("drive_speed")
                )
                Text(
                    text = "Every command goes through the backend so it is written to the audit log. The rover drives itself for a delivery.",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }

            // Emergency stop.
            Button(
                onClick = {
                    busy = true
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
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                shape = RoundedCornerShape(Radius.md),
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("console_estop")
            ) {
                Text(
                    "EMERGENCY STOP",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = SourceCodeProFamily
                )
            }
            Text(
                text = "A stop request is sent to the rover. It does not confirm the motors stopped.",
                fontSize = 11.sp,
                color = StatusAmber
            )

            // Routes, receiver code, camera and event log - straight from the rover.
            RoverControlPanels(
                state = panelsState,
                controller = panelsController,
                settingsStore = settingsStore,
                // Turn the markers passed during the recording into stops in the backend straight away.
                onRouteSaved = {
                    scope.launch {
                        try {
                            val service = apiClient.getService()
                            service.getMyRobots().firstOrNull()?.let { service.syncRobotRoutes(it.id) }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Not fatal: "Sync routes" in Destinations does the same later.
                        }
                    }
                }
            )
        }
    }
}
