package com.example.robotoperator.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.normalizedConnectionState
import com.example.robotoperator.data.model.safetyTelemetryContext
import com.example.robotoperator.data.model.safetyTelemetryLabel
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.data.robot.RoverLinkState
import com.example.robotoperator.data.robot.RoverScene
import com.example.robotoperator.data.robot.RoverTwinController
import com.example.robotoperator.state.RobotStateHolder
import com.example.robotoperator.state.DashboardConnectionState
import com.example.robotoperator.ui.components.KeyValRow
import com.example.robotoperator.ui.components.RoverTwin
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    stateHolder: RobotStateHolder,
    apiClient: ApiClient,
    settingsStore: ServerSettingsStore,
    canAdministerRobot: Boolean,
    onNavigateToConsole: (() -> Unit)? = null,
    onNavigateToDestinations: (() -> Unit)? = null,
    onNavigateToDeliveries: (() -> Unit)? = null
) {
    val robotStatus by stateHolder.robotStatus.collectAsState()
    val roverTelemetry by stateHolder.roverTelemetry.collectAsState()
    val currentPose by stateHolder.currentPose.collectAsState()
    val isLiveConnected by stateHolder.isLiveConnected.collectAsState()
    val dashboardConnectionState by stateHolder.dashboardConnectionState.collectAsState()

    var isRefreshing by remember { mutableStateOf(false) }
    var restError by remember { mutableStateOf<String?>(null) }
    var noRobotRegistered by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // The 3D twin reads the rover's own report; the backend's relayed
    // telemetry is the fallback when the rover is out of reach.
    val twinController = remember(settingsStore) { RoverTwinController(settingsStore, scope) }
    val twinState by twinController.state.collectAsState()
    LaunchedEffect(Unit) { twinController.start() }
    DisposableEffect(Unit) { onDispose { twinController.stop() } }
    LaunchedEffect(robotStatus, roverTelemetry, currentPose) {
        twinController.updateRelay(RoverScene.fromRelay(roverTelemetry, currentPose, robotStatus))
    }

    fun refreshStatus() {
        if (isRefreshing) return
        isRefreshing = true
        scope.launch {
            restError = null
            try {
                val status = apiClient.getService().getRobotStatus()
                noRobotRegistered = false
                stateHolder.updateRobotStatus(status)
                if (status.id.isNotBlank()) {
                    settingsStore.cachedRobotId = status.id
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Exception) {
                val parsed = ApiErrorParser.parse(t)
                if (parsed.errorCode == "NO_ROBOT_REGISTERED" || parsed.statusCode == 404) {
                    noRobotRegistered = true
                } else {
                    restError = parsed.message
                }
            } finally {
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshStatus()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceCanvas)
            .verticalScroll(rememberScrollState())
            .padding(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        if (!isLiveConnected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.xs))
                    .background(StatusAmberBg)
                    .border(1.dp, StatusAmberBorder, RoundedCornerShape(Radius.xs))
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (dashboardConnectionState) {
                            DashboardConnectionState.CONNECTING -> "Connecting to live dashboard…"
                            DashboardConnectionState.RECONNECTING -> "Live dashboard disconnected. Reconnecting…"
                            DashboardConnectionState.AUTH_REQUIRED -> "Dashboard authorization is required. Sign in again."
                            else -> "Live updates disconnected. Refresh to request the latest status."
                        },
                        modifier = Modifier.weight(1f).padding(end = Spacing.sm),
                        style = SmartMateType.monoSm,
                        color = StatusAmber
                    )
                    TextButton(
                        onClick = { refreshStatus() },
                        contentPadding = PaddingValues(0.dp),
                        enabled = !isRefreshing,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Refresh", style = SmartMateType.labelMd, color = ActionBlue)
                    }
                }
            }
        }

        if (noRobotRegistered) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.md))
                    .background(PureWhite)
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(Spacing.xl),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "No robot registered",
                        style = SmartMateType.headlineSm,
                        color = TextPrimary
                    )
                    Text(
                        text = "Open More > User & Robot Access to register a robot.",
                        style = SmartMateType.bodySm,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = Spacing.xs)
                    )
                }
            }
        } else if (!restError.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.xs))
                    .background(StatusRedBg)
                    .border(1.dp, StatusRedBorder, RoundedCornerShape(Radius.xs))
                    .padding(Spacing.md)
            ) {
                Text(
                    text = restError ?: "Error fetching status",
                    color = StatusRed,
                    style = SmartMateType.monoSm
                )
            }
        }

        // Telemetry tiles: the operator reads the machine state here.
        Text(
            text = "TELEMETRY",
            style = SmartMateType.labelMono,
            color = TextSecondary
        )

        val front = roverTelemetry.front_distance_cm
        val threshold = roverTelemetry.obstacle_threshold_cm
        val frontIsClose = front != null && threshold != null && threshold > 0f && front < threshold

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TelemetryTile(
                    label = "STATE",
                    value = roverTelemetry.rover_state.ifBlank { robotStatus.status },
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    label = "MODE",
                    value = robotStatus.control_mode,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TelemetryTile(
                    label = "FRONT",
                    value = front?.let { "${it.toInt()} cm" } ?: "--",
                    valueColor = if (frontIsClose) StatusAmber else Slate900,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    label = "THRESHOLD",
                    value = threshold?.let { "${it.toInt()} cm" } ?: "--",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TelemetryTile(
                    label = "SAVED ROUTES",
                    value = roverTelemetry.route_count.toString(),
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    label = "WIFI CLIENTS",
                    value = roverTelemetry.wifi_clients?.toString() ?: "--",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(
            text = "POSE",
            style = SmartMateType.labelMono,
            color = TextSecondary
        )

        // The rover's own 3D twin, straight from the rover's report.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(Radius.md))
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                .testTag("rover_twin")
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

        Text(
            text = when (twinState.link) {
                RoverLinkState.DIRECT ->
                    "Live from the rover's own endpoint. Reported telemetry, not a verified physical position."
                RoverLinkState.VIA_BACKEND ->
                    "The rover is not reachable from this device, so the backend's last report is shown."
                RoverLinkState.UNREACHABLE ->
                    "No rover report. Connect to the SMART-MATE network to see the rover."
            },
            style = SmartMateType.bodySm,
            color = TextSecondary
        )

        Card(
            shape = RoundedCornerShape(Radius.md),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screen, vertical = Spacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ROBOT STATUS OVERVIEW",
                        style = SmartMateType.labelMono,
                        color = TextSecondary
                    )
                    IconButton(
                        onClick = { refreshStatus() },
                        enabled = !isRefreshing,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("refresh_dashboard_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ActionBlue
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = BorderHairline)

                KeyValRow(
                    label = "Robot Name",
                    value = robotStatus.name.ifBlank { "Unregistered" }
                )
                KeyValRow(
                    label = "System State",
                    value = null,
                    trailingContent = {
                        StatusBadge(status = normalizedConnectionState(robotStatus.connection_state))
                    }
                )
                KeyValRow(
                    label = "Control Mode",
                    value = robotStatus.control_mode,
                    isMonospace = true
                )
                KeyValRow(
                    label = "Safety State",
                    value = safetyTelemetryLabel(robotStatus.safety_state)
                )
                KeyValRow(
                    label = "Safety Telemetry Context",
                    value = safetyTelemetryContext(robotStatus.connection_state, isLiveConnected)
                )
                KeyValRow(
                    label = "SLAM State",
                    value = null,
                    trailingContent = {
                        StatusBadge(status = robotStatus.slam_state)
                    }
                )
                KeyValRow(
                    label = "Last Telemetry Seen",
                    value = robotStatus.last_seen ?: "Never",
                    isMonospace = true
                )
                KeyValRow(
                    label = "Firmware Version",
                    value = robotStatus.firmware_version ?: "Unknown",
                    isMonospace = true,
                    showDivider = false
                )
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Slate900
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.md))
            .background(PureWhite)
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
            .padding(Spacing.md)
            .testTag("telemetry_tile_$label"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            text = label,
            style = SmartMateType.labelMono,
            color = TextSecondary,
            maxLines = 1
        )
        Text(
            text = value,
            style = SmartMateType.headlineMd,
            color = valueColor,
            maxLines = 1
        )
    }
}

