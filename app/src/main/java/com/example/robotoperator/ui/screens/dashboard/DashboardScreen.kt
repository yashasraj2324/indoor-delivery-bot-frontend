package com.example.robotoperator.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.Delivery
import com.example.robotoperator.data.model.DeliveryAction
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.RawRoverTelemetry
import com.example.robotoperator.data.model.SafetyStateResponse
import com.example.robotoperator.data.model.SystemEvent
import com.example.robotoperator.data.model.deliveryActionLabel
import com.example.robotoperator.data.model.isDeliveryActionVisible
import com.example.robotoperator.data.model.isDeliveryLifecycleComplete
import com.example.robotoperator.data.model.nextDeliveryAction
import com.example.robotoperator.data.model.nextStepHint
import com.example.robotoperator.data.model.deliveryLifecycleIndex
import com.example.robotoperator.data.model.normalizedConnectionState
import com.example.robotoperator.data.model.safetyTelemetryLabel
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.data.robot.RoverLinkState
import com.example.robotoperator.data.robot.RoverScene
import com.example.robotoperator.data.robot.RoverTwinController
import com.example.robotoperator.state.RobotStateHolder
import com.example.robotoperator.state.DashboardConnectionState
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
    // Shown in the design's user dashboard header; null renders no role badge.
    role: String? = null,
    onNavigateToConsole: (() -> Unit)? = null,
    onNavigateToDestinations: (() -> Unit)? = null,
    onNavigateToDeliveries: (() -> Unit)? = null,
    onOpenDelivery: ((String) -> Unit)? = null,
    onNavigateToEvents: (() -> Unit)? = null,
    onOpenFullScreenTwin: (() -> Unit)? = null
) {
    val robotStatus by stateHolder.robotStatus.collectAsState()
    val roverTelemetry by stateHolder.roverTelemetry.collectAsState()
    val currentPose by stateHolder.currentPose.collectAsState()
    val isLiveConnected by stateHolder.isLiveConnected.collectAsState()
    val dashboardConnectionState by stateHolder.dashboardConnectionState.collectAsState()

    var isRefreshing by remember { mutableStateOf(false) }
    var restError by remember { mutableStateOf<String?>(null) }
    var noRobotRegistered by remember { mutableStateOf(false) }
    // The dashboard leads with the delivery the rover is working on and the last
    // few audit events, so the operator does not have to open two screens.
    var activeDelivery by remember { mutableStateOf<Delivery?>(null) }
    var recentEvents by remember { mutableStateOf<List<SystemEvent>>(emptyList()) }
    // Route slots, so the delivery card can name the slot the rover replays.
    var destinations by remember { mutableStateOf<List<Destination>>(emptyList()) }
    // The action the operator taps on the dashboard's delivery card.
    var pendingDashboardAction by remember { mutableStateOf<Pair<DeliveryAction, String>?>(null) }
    // The design names the actor by email; the account list resolves it.
    var actorEmails by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    // The rover's own report, relayed unchanged: it carries the side distance.
    var rawRoverTelemetry by remember { mutableStateOf<RawRoverTelemetry?>(null) }
    // The backend's live safety state for the emergency-stop card.
    var safetyState by remember { mutableStateOf<SafetyStateResponse?>(null) }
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

    LaunchedEffect(canAdministerRobot) {
        // GET /robot/status is administrator-only. A USER's dashboard reads
        // only what this role may read, so it never asks for that snapshot.
        if (canAdministerRobot) refreshStatus()
    }

    // Delivery and event panels are secondary: a failure here must never blank
    // the telemetry the operator is watching.
    fun loadDeliveries() {
        scope.launch {
            try {
                val service = apiClient.getService()
                val open = if (canAdministerRobot) service.getDeliveries() else service.getMyDeliveries()
                activeDelivery = open
                    .firstOrNull { !isDeliveryLifecycleComplete(it) && !it.status.equals("CANCELLED", true) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                activeDelivery = null
            }
        }
    }

    // The backend pushes delivery.status over /ws/dashboard; refetch when it does.
    val deliveryStatusTick by stateHolder.deliveryStatusTick.collectAsState()
    LaunchedEffect(deliveryStatusTick) {
        if (deliveryStatusTick > 0) loadDeliveries()
    }

    LaunchedEffect(canAdministerRobot) {
        scope.launch {
            try {
                val service = apiClient.getService()
                val open = if (canAdministerRobot) service.getDeliveries() else service.getMyDeliveries()
                activeDelivery = open
                    .firstOrNull { !isDeliveryLifecycleComplete(it) && !it.status.equals("CANCELLED", true) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                activeDelivery = null
            }
            if (canAdministerRobot) {
                try {
                    recentEvents = apiClient.getService().getEvents(page = 1, pageSize = 3).items
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    recentEvents = emptyList()
                }
                try {
                    destinations = apiClient.getService().getDestinations()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    destinations = emptyList()
                }
                try {
                    actorEmails = apiClient.getService().getUsers().associate { it.id to it.email }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    actorEmails = emptyMap()
                }
                try {
                    rawRoverTelemetry = apiClient.getService().getRobotTelemetry()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    rawRoverTelemetry = null
                }
                try {
                    safetyState = apiClient.getService().getSafetyState()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    safetyState = null
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceCanvas)
            .verticalScroll(rememberScrollState())
            .padding(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        // Design's header: screen title, live state, and the signed-in role.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (canAdministerRobot) "OPERATIONS" else "DASHBOARD",
                style = SmartMateType.headlineSm,
                color = TextPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StatusBadge(
                    status = if (canAdministerRobot) {
                        normalizedConnectionState(robotStatus.connection_state)
                    } else if (twinState.link == RoverLinkState.UNREACHABLE) {
                        "OFFLINE"
                    } else {
                        "ONLINE"
                    }
                )
                if (role != null) {
                    StatusBadge(status = role)
                }
                if (canAdministerRobot) {
                    // The design's overflow action on the operations header.
                    var menuOpen by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(40.dp).testTag("dashboard_overflow")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More actions",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Refresh status", style = SmartMateType.bodyMd) },
                                onClick = {
                                    menuOpen = false
                                    refreshStatus()
                                }
                            )
                        }
                    }
                }
            }
        }

        // No camera stream is wired into this app; the design's camera card is
        // shown as an explicit empty state rather than a fake live feed.
        if (!isLiveConnected && canAdministerRobot) {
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

        // The rover's own 3D twin leads the screen: it is the first thing the
        // operator checks, and it is a report from the rover, not a verified
        // physical position.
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
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ROVER 3D TWIN · ${robotStatus.name.ifBlank { "SMART-MATE-01" }}",
                            style = SmartMateType.labelMono,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "LAST SEEN ${formatLastSeen(robotStatus.last_seen)}",
                            style = SmartMateType.monoSm,
                            color = TextTertiary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.width(Spacing.sm))
                    // The design's twin state badge.
                    StatusBadge(status = roverTelemetry.rover_state.ifBlank { robotStatus.status })
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .background(SurfaceCanvas)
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

                if (canAdministerRobot) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    OutlinedButton(
                        onClick = { onOpenFullScreenTwin?.invoke() },
                        enabled = onOpenFullScreenTwin != null,
                        shape = RoundedCornerShape(Radius.sm),
                        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("open_fullscreen_twin")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = ActionBlue
                        )
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Full screen", style = SmartMateType.labelMd, color = ActionBlue)
                    }
                    OutlinedButton(
                        onClick = { onNavigateToConsole?.invoke() },
                        enabled = onNavigateToConsole != null,
                        shape = RoundedCornerShape(Radius.sm),
                        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("open_console_button")
                    ) {
                        Text("Open console", style = SmartMateType.labelMd, color = ActionBlue)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = ActionBlue
                        )
                    }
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
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
                )

                // The design's user dashboard states what the rover is doing
                // right now, taken from the delivery the backend reports.
                if (!canAdministerRobot) {
                    activeDelivery?.let { d ->
                        Text(
                            text = "Reported telemetry · ${nextStepHint(d) ?: "Status reported by the backend"}",
                            style = SmartMateType.bodySm,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
                        )
                    }
                }
            }

            // No camera stream is wired into this app; the design's camera card
            // is shown as an explicit empty state, never a fake live feed.
            if (!canAdministerRobot) {
                Card(
                    shape = RoundedCornerShape(Radius.md),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ROVER CAMERA · CORRIDOR VIEW",
                                style = SmartMateType.labelMono,
                                color = TextSecondary
                            )
                            StatusBadge(status = "OFFLINE")
                        }
                        Text(
                            text = "No camera feed available.",
                            style = SmartMateType.bodySm,
                            color = TextTertiary
                        )
                    }
                }
            }
        }

        val front = roverTelemetry.front_distance_cm
        val threshold = roverTelemetry.obstacle_threshold_cm
        val frontIsClose = front != null && threshold != null && threshold > 0f && front < threshold
        val scene = twinState.scene ?: RoverScene()
        // The rover's own report carries the side distance and the uptime; the
        // dashboard feed does not, so the raw report is asked for.
        val rawTelemetry = rawRoverTelemetry
        val side = rawTelemetry?.status?.s?.let { it.toInt() }
        val uptime = rawTelemetry?.status?.up?.takeIf { it > 0 }?.let { formatUptime(it) }
            ?: roverTelemetry.uptime_s?.let { formatUptime(it) }
        val frontCm = rawTelemetry?.status?.f?.takeIf { it < 999f }?.toInt()?.let { "$it cm" }
            ?: front?.let { "${it.toInt()} cm" }

        // Reported telemetry: administrator view only, matching the design.
        if (canAdministerRobot) {
        Text(
            text = "REPORTED TELEMETRY",
            style = SmartMateType.labelMono,
            color = TextSecondary
        )

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TelemetryTile(
                    label = "MODE",
                    value = robotStatus.control_mode,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    label = "SPEED",
                    value = "PWM ${scene.speed}",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TelemetryTile(
                    label = "FRONT DIST",
                    value = frontCm ?: "--",
                    valueColor = if (frontIsClose) StatusAmber else TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    label = "SIDE DIST / UPTIME",
                    value = listOfNotNull(
                        side?.let { "$it cm" },
                        uptime
                    ).joinToString(" · ").ifBlank { "--" },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        } // if (canAdministerRobot)

        activeDelivery?.let { d ->
            Card(
                shape = RoundedCornerShape(Radius.md),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .clickable { onOpenDelivery?.invoke(d.id) }
                    .testTag("active_delivery_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (if (canAdministerRobot) "ACTIVE DELIVERY · " else "MY ACTIVE DELIVERY · ") +
                                d.id.take(8).uppercase(),
                            style = SmartMateType.labelMono,
                            color = TextSecondary,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (canAdministerRobot) "View detail" else "Open",
                            style = SmartMateType.labelMd,
                            color = ActionBlue
                        )
                    }
                    Text(
                        text = "${d.source_name ?: "Pickup"} → ${d.destination_name ?: "Destination"}",
                        style = SmartMateType.titleMd,
                        color = TextPrimary
                    )
                    // The design names the slot and the recipient on the card.
                    val slot = destinations.firstOrNull { it.id == d.destination_id }?.route_slot
                    val recipient = d.recipient_name
                    if (slot != null || !recipient.isNullOrBlank()) {
                        Text(
                            text = listOfNotNull(
                                slot?.let { "Slot %02d".format(it) },
                                recipient?.takeIf { it.isNotBlank() }?.let { "Recipient: $it" }
                            ).joinToString(" · "),
                            style = SmartMateType.bodySm,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "${nextStepHint(d) ?: "Reported by the backend"} · Step ${deliveryLifecycleIndex(d) + 1}/8",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                    // The design's dashboard card carries the action that is due.
                    val dueAction = nextDeliveryAction(d)
                    if (dueAction != null && isDeliveryActionVisible(role, dueAction)) {
                        Button(
                            onClick = { pendingDashboardAction = dueAction to d.id },
                            shape = RoundedCornerShape(Radius.sm),
                            colors = ButtonDefaults.buttonColors(containerColor = ActionBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("dashboard_delivery_action_${d.id}")
                        ) {
                            Text(deliveryActionLabel(dueAction), style = SmartMateType.labelLg)
                        }
                    }
                }
            }
        }

        // The design's emergency-stop card. It reports the backend's state
        // only: a request never proves the motors physically stopped.
        if (canAdministerRobot) {
            Card(
                shape = RoundedCornerShape(Radius.md),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .testTag("dashboard_estop_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = StatusRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "EMERGENCY STOP",
                            style = SmartMateType.labelMono,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = safetyTelemetryLabel(safetyState?.safety_state ?: robotStatus.safety_state),
                        style = SmartMateType.monoSm,
                        color = TextSecondary
                    )
                    Text(
                        text = "Backend-mediated request. Does not confirm physical motor stop.",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                }
            }
        }

        if (recentEvents.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT EVENTS",
                    style = SmartMateType.labelMono,
                    color = TextSecondary
                )
                Text(
                    text = "All events",
                    style = SmartMateType.labelMd,
                    color = ActionBlue,
                    modifier = Modifier
                        .clickable { onNavigateToEvents?.invoke() }
                        .testTag("all_events_link")
                )
            }

            Card(
                shape = RoundedCornerShape(Radius.md),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    recentEvents.forEachIndexed { index, event ->
                        if (index > 0) {
                            HorizontalDivider(thickness = 1.dp, color = BorderHairline)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = event.type.ifBlank { "SYSTEM_EVENT" },
                                    style = SmartMateType.monoSm,
                                    color = TextPrimary
                                )
                                Text(
                                    text = eventSummary(event, actorEmails[event.user_id]),
                                    style = SmartMateType.bodySm,
                                    color = TextSecondary,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = formatEventTime(event.created_at),
                                style = SmartMateType.monoSm,
                                color = TextTertiary
                            )
                        }
                    }
                }
            }
        }

        // The delivery action on the dashboard card is confirmed first, so a
        // tap never drives the rover by accident.
        pendingDashboardAction?.let { (action, deliveryId) ->
            AlertDialog(
                onDismissRequest = { pendingDashboardAction = null },
                title = {
                    Text(
                        when (action) {
                            DeliveryAction.DISPATCH -> "Send rover to pickup?"
                            DeliveryAction.CONFIRM_LOADING -> "Confirm package loaded?"
                            DeliveryAction.CONFIRM_PICKUP -> "Confirm package received?"
                            DeliveryAction.CANCEL -> "Request cancellation?"
                        }
                    )
                },
                text = {
                    Text(
                        when (action) {
                            DeliveryAction.DISPATCH -> "The rover drives to the pickup point and waits. Load the package there, then confirm it."
                            DeliveryAction.CONFIRM_LOADING -> "The rover starts the saved route to the destination. The recipient verifies the parcel with the code on the rover."
                            DeliveryAction.CONFIRM_PICKUP -> "Record the hand-over. The recipient normally verifies the parcel with the code shown on the rover."
                            DeliveryAction.CANCEL -> "This requests cancellation. It does not confirm the rover has physically stopped."
                        },
                        style = SmartMateType.bodyMd
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingDashboardAction = null
                            scope.launch {
                                try {
                                    val service = apiClient.getService()
                                    when (action) {
                                        DeliveryAction.DISPATCH -> service.dispatchDelivery(deliveryId)
                                        DeliveryAction.CONFIRM_LOADING -> service.confirmLoadingDelivery(deliveryId)
                                        DeliveryAction.CONFIRM_PICKUP -> service.confirmPickupDelivery(deliveryId)
                                        DeliveryAction.CANCEL -> service.cancelDelivery(deliveryId)
                                    }
                                    activeDelivery = null
                                    loadDeliveries()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (t: Exception) {
                                    restError = ApiErrorParser.parse(t).message
                                }
                            }
                        }
                    ) { Text("Confirm", style = SmartMateType.labelMd, color = ActionBlue) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDashboardAction = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextPrimary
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
            style = SmartMateType.titleMono,
            color = valueColor,
            maxLines = 1
        )
    }
}

/** "LAST SEEN 09:24:18" — the clock part of the backend's timestamp. */
private fun formatLastSeen(raw: String?): String {
    if (raw.isNullOrBlank()) return "--"
    val time = raw.substringAfter('T', "").takeIf { it.isNotBlank() }
    return (time ?: raw).take(8).ifBlank { "--" }
}

/** "01:14:32" from the rover's uptime in seconds. */
private fun formatUptime(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return "%02d:%02d:%02d".format(h, m, s)
}

/** The clock part of an event timestamp, without the date. */
private fun formatEventTime(raw: String?): String {
    if (raw.isNullOrBlank()) return "--"
    val time = raw.substringAfter('T', "").takeIf { it.isNotBlank() }
    return (time ?: raw).take(8)
}

/** One plain-language line for an audit event. Never invents a detail. */
private fun eventSummary(event: SystemEvent, actorEmail: String? = null): String {
    val parts = mutableListOf<String>()
    event.user_id?.takeIf { it.isNotBlank() }?.let {
        parts += if (actorEmail.isNullOrBlank()) "Actor: $it" else "Actor: $actorEmail"
    }
    event.robot_id?.takeIf { it.isNotBlank() }?.let { parts += "Robot ${it.take(8)}" }
    if (parts.isEmpty()) parts += "Recorded by the backend"
    return parts.joinToString(" · ")
}

