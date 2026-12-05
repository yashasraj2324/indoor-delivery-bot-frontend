package com.example.robotoperator.ui.screens.destinations

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CancellationException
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
import com.example.robotoperator.data.model.CreateDestinationRequest
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.RouteMap
import com.example.robotoperator.data.robot.StopRules
import com.example.robotoperator.state.RobotStateHolder
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun DestinationsScreen(
    apiClient: ApiClient,
    stateHolder: RobotStateHolder
) {
    var destinations by remember { mutableStateOf<List<Destination>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var showOnlyHome by remember { mutableStateOf(false) }

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var addName by rememberSaveable { mutableStateOf("") }
    var addIsHome by rememberSaveable { mutableStateOf(false) }

    var formError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Destination?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    // The physical rover drives saved timed routes, not map coordinates.
    var roverRobotId by remember { mutableStateOf<String?>(null) }
    var roverName by remember { mutableStateOf("Rover") }
    var addRouteSlot by rememberSaveable { mutableStateOf("0") }
    var syncingRoutes by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var routeMaps by remember { mutableStateOf<List<RouteMap>>(emptyList()) }
    var showAddStop by rememberSaveable { mutableStateOf(false) }
    var markerStop by remember { mutableStateOf<Destination?>(null) }
    val scope = rememberCoroutineScope()

    val selectedRouteSlot = addRouteSlot.toIntOrNull()
    val validForm = addName.trim().isNotEmpty() && addName.trim().length <= 100 &&
        roverRobotId != null && selectedRouteSlot != null && selectedRouteSlot in 0..4

    fun loadDestinations() {
        scope.launch {
            isLoading = true
            actionError = null
            try {
                destinations = apiClient.getService().getDestinations()
                // The floor plan is optional: destinations still list if route maps cannot be read.
                routeMaps = try {
                    apiClient.getService().getRouteMaps()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            } catch (e: CancellationException) { throw e
            } catch (t: Exception) {
                actionError = ApiErrorParser.parse(t).message
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadDestinations()
        try {
            val robots = apiClient.getService().getMyRobots()
            val preferred = robots.firstOrNull()
            roverRobotId = preferred?.id
            roverName = preferred?.name ?: "Rover"
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Destinations still work on the map-based path without a rover.
        }
    }

    val filteredDestinations = remember(destinations, showOnlyHome) {
        if (showOnlyHome) destinations.filter { it.is_home } else destinations
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    addName = ""
                    formError = null
                    addIsHome = false
                    showAddDialog = true
                },
                containerColor = ActionBlue,
                contentColor = PureWhite,
                shape = RoundedCornerShape(Radius.md),
                modifier = Modifier.testTag("add_destination_fab")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Destination",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add destination", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        },
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Destinations",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SourceCodeProFamily,
                    color = TextSecondary
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (roverRobotId != null) {
                        TextButton(
                            onClick = { showAddStop = true },
                            modifier = Modifier.testTag("add_stop_button")
                        ) { Text("Add stop", fontSize = 12.sp) }
                        TextButton(
                            enabled = !syncingRoutes,
                            onClick = {
                                val robotId = roverRobotId ?: return@TextButton
                                syncingRoutes = true
                                syncMessage = null
                                scope.launch {
                                    try {
                                        val response = apiClient.getService().syncRobotRoutes(robotId)
                                        if (!response.isSuccessful) throw retrofit2.HttpException(response)
                                        syncMessage = "Routes synced"
                                        loadDestinations()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        syncMessage = ApiErrorParser.parse(e).message
                                    } finally {
                                        syncingRoutes = false
                                    }
                                }
                            }
                        ) {
                            Text(if (syncingRoutes) "Syncing…" else "Sync routes", fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    FilterChip(
                        selected = showOnlyHome,
                        onClick = { showOnlyHome = !showOnlyHome },
                        label = { Text("Home only", fontSize = 12.sp) },
                        shape = RoundedCornerShape(Radius.xs),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { loadDestinations() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (!actionError.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(StatusRedBg)
                        .border(1.dp, StatusRedBorder, RoundedCornerShape(Radius.xs))
                        .padding(10.dp)
                ) {
                    Text(
                        text = actionError!!,
                        color = StatusRed,
                        fontSize = 12.sp,
                        fontFamily = SourceCodeProFamily
                    )
                }
            }

            syncMessage?.let { message ->
                Text(
                    text = message,
                    color = if (message == "Routes synced") StatusGreen else StatusRed,
                    fontSize = 12.sp,
                    fontFamily = SourceCodeProFamily
                )
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Loading destinations...",
                            fontSize = 14.sp,
                            color = TextSecondary
                        )
                    }
                }
                filteredDestinations.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showOnlyHome) "No home destinations found. Clear the filter to see all destinations." else "No destinations yet. Finish a mapping session, then add a named destination.",
                            fontSize = 14.sp,
                            color = TextSecondary
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "floor_plan") { FloorPlan(routeMaps) }
                        // Routes in slot order, each route's stops in the order the rover passes them.
                        val groups = StopRules.grouped(filteredDestinations)
                        groups.forEach { (slot, members) ->
                            if (slot != null && members.size > 1) {
                                item(key = "route_header_$slot") {
                                    Text(
                                        text = "Route slot $slot - ${members.size} stops",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SourceCodeProFamily,
                                        color = TextSecondary
                                    )
                                }
                            }
                            items(members, key = { it.id }) { dest ->
                            Card(
                                shape = RoundedCornerShape(Radius.md),
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                                    .testTag("destination_card_${dest.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Slot badge: the rover route is
                                        // identified by the slot number.
                                        dest.route_slot?.let { slot ->
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(RoundedCornerShape(Radius.md))
                                                    .background(SurfaceCanvas)
                                                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                                                    .testTag("destination_slot_$slot"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = slot.toString(),
                                                    fontSize = 13.sp,
                                                    fontFamily = SourceCodeProFamily,
                                                    color = Slate800
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = dest.name,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = TextPrimary
                                                )
                                                if (dest.is_home) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    StatusBadge(status = "HOME")
                                                }
                                            }
                                            Text(
                                                text = if (StopRules.stopLine(dest) != null) {
                                                    buildString {
                                                        append(StopRules.stopLine(dest))
                                                        StopRules.stateLabel(dest.stop_state)?.let { append(" - $it") }
                                                    }
                                                } else if (dest.route_slot != null) {
                                                    buildString {
                                                        append("${dest.route_steps ?: 0} STEPS")
                                                        val checkpoints = dest.route_checkpoints ?: 0
                                                        if (checkpoints > 0) {
                                                            append(" - $checkpoints CHECKPOINTS")
                                                        }
                                                        dest.route_room?.let { append(" - ROOM $it") }
                                                    }
                                                } else {
                                                    "Map: ${dest.map_id ?: "default"}"
                                                },
                                                fontSize = 12.sp,
                                                color = TextSecondary,
                                                fontFamily = SourceCodeProFamily
                                            )
                                        }

                                        if (StopRules.isStop(dest)) {
                                            TextButton(
                                                onClick = { markerStop = dest },
                                                modifier = Modifier.testTag("marker_button_${dest.id}")
                                            ) { Text("Marker", fontSize = 12.sp) }
                                        }
                                        IconButton(
                                            onClick = {
                                                deleteError = null
                                                pendingDelete = dest
                                            },
                                            enabled = !dest.is_home,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = if (dest.is_home) "Home destination cannot be deleted" else "Delete ${dest.name}",
                                                tint = StatusRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    // Coordinates only mean something for a
                                    // map waypoint. A rover route is a slot.
                                    if (dest.route_slot == null) {
                                        Spacer(modifier = Modifier.height(8.dp))

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(SurfaceCanvas, RoundedCornerShape(Radius.xs))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "x: ${"%.2f".format(dest.x)}m",
                                                fontSize = 12.sp,
                                                fontFamily = SourceCodeProFamily,
                                                color = Slate700
                                            )
                                            Text(
                                                text = "y: ${"%.2f".format(dest.y)}m",
                                                fontSize = 12.sp,
                                                fontFamily = SourceCodeProFamily,
                                                color = Slate700
                                            )
                                            Text(
                                                text = "θ: ${"%.2f".format(dest.theta)}rad",
                                                fontSize = 12.sp,
                                                fontFamily = SourceCodeProFamily,
                                                color = Slate700
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }

        if (showAddStop) {
            roverRobotId?.let { robotId ->
                AddStopDialog(
                    apiClient = apiClient,
                    robotId = robotId,
                    onDismiss = { showAddStop = false },
                    onCreated = { showAddStop = false; loadDestinations() }
                )
            }
        }
        markerStop?.let { stop -> MarkerDialog(apiClient, stop) { markerStop = null } }

        pendingDelete?.let { target ->
            AlertDialog(
                onDismissRequest = { if (!deleting) pendingDelete = null },
                title = { Text("Delete ${target.name}?") },
                text = { Column {
                    Text("This removes the saved destination. Deliveries may still refer to it; the server will check before deleting.")
                    deleteError?.let { Text(it, color = StatusRed, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                } },
                confirmButton = { TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    deleteError = null
                    scope.launch {
                        try {
                            val response = apiClient.getService().deleteDestination(target.id)
                            if (!response.isSuccessful) throw retrofit2.HttpException(response)
                            pendingDelete = null
                            loadDestinations()
                        } catch (e: CancellationException) { throw e
                        } catch (e: Exception) { deleteError = ApiErrorParser.parse(e).message
                        } finally { deleting = false }
                    }
                }) { Text(if (deleting) "Deleting…" else "Delete", color = StatusRed) } },
                dismissButton = { TextButton(enabled = !deleting, onClick = { pendingDelete = null }) { Text("Keep destination") } }
            )
        }
        if (showAddDialog) {
            AlertDialog(
                onDismissRequest = { if (!saving) showAddDialog = false },
                title = { Text("New Destination") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pick the route slot the rover already has saved. The app sends only the slot number; the rover replays its own timed route.", style = MaterialTheme.typography.bodyMedium)
                        formError?.let { Text(it, color = StatusRed, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        OutlinedTextField(
                            value = addName,
                            onValueChange = { addName = it },
                            label = { Text("Destination name") },
                            enabled = !saving,
                            isError = addName.length > 100,
                            supportingText = { Text("Required · up to 100 characters") },
                            singleLine = true,
                            shape = RoundedCornerShape(Radius.md),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Robot: $roverName", style = MaterialTheme.typography.bodySmall)
                        Text("Route slot", style = MaterialTheme.typography.titleSmall)
                        if (roverRobotId == null) {
                            Text("No rover is registered. Sync the routes once the rover is online.", color = StatusRed, fontSize = 12.sp)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                (0..4).forEach { slot ->
                                    FilterChip(
                                        selected = addRouteSlot == slot.toString(),
                                        enabled = !saving,
                                        onClick = { addRouteSlot = slot.toString() },
                                        label = { Text("Slot $slot", fontSize = 12.sp) },
                                        shape = RoundedCornerShape(Radius.xs)
                                    )
                                }
                            }
                            Text(
                                "The rover replays the timed route saved in this slot. The app sends only the slot number.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !saving) { addIsHome = !addIsHome }
                        ) {
                            Checkbox(
                                checked = addIsHome,
                                onCheckedChange = { addIsHome = it },
                                enabled = !saving,
                                colors = CheckboxDefaults.colors(checkedColor = ActionBlue)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mark as Home Base", fontSize = 13.sp, color = Slate800)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (!validForm || saving) return@Button
                            val name = addName.trim()
                            saving = true
                            formError = null
                            scope.launch {
                                actionError = null
                                try {
                                    apiClient.getService().createDestination(
                                        CreateDestinationRequest(
                                            name = name,
                                            robot_id = roverRobotId,
                                            route_slot = selectedRouteSlot,
                                            is_home = addIsHome
                                        )
                                    )
                                    showAddDialog = false
                                    loadDestinations()
                                } catch (e: CancellationException) { throw e
                                } catch (e: Exception) {
                                    formError = ApiErrorParser.parse(e).message
                                } finally { saving = false }
                            }
                        },
                        enabled = validForm && !saving,
                        shape = RoundedCornerShape(Radius.md),
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                    ) {
                        Text(if (saving) "Creating…" else "Create destination")
                    }
                },
                dismissButton = {
                    TextButton(enabled = !saving, onClick = { showAddDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
