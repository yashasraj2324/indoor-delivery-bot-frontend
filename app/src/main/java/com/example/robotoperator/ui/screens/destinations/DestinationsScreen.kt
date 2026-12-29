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
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.CreateDestinationRequest
import com.example.robotoperator.data.model.BookingMapInfo
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.DestinationLayout
import com.example.robotoperator.data.model.RouteMap
import com.example.robotoperator.data.model.UpdateDestinationRequest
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

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var addName by rememberSaveable { mutableStateOf("") }
    var addIsHome by rememberSaveable { mutableStateOf(false) }

    var formError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Destination?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    // Renaming a route label in the app.
    var renameTarget by remember { mutableStateOf<Destination?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }
    var renameError by remember { mutableStateOf<String?>(null) }

    // The physical rover drives saved timed routes, not map coordinates.
    var roverRobotId by remember { mutableStateOf<String?>(null) }
    var roverName by remember { mutableStateOf("Rover") }
    var addRouteSlot by rememberSaveable { mutableStateOf("0") }
    var syncingRoutes by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var routeMaps by remember { mutableStateOf<List<RouteMap>>(emptyList()) }
    var bookingMaps by remember { mutableStateOf<List<BookingMapInfo>>(emptyList()) }
    // The design's slot list is the whole screen; the floor plan is not shown.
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
                bookingMaps = try { apiClient.getService().getBookingMaps() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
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

    val filteredDestinations = remember(destinations) { destinations }

    Scaffold(
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.md))
                    .background(ActionBlueSubtle)
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(Spacing.md)
            ) {
                Text(
                    text = "The rover replays a saved timed route. The app sends only the slot number.",
                    style = SmartMateType.bodySm,
                    color = TextSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SAVED ROUTE SLOTS (0–4)",
                    style = SmartMateType.labelMono,
                    color = TextSecondary
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            addName = ""
                            formError = null
                            showAddDialog = true
                        },
                        modifier = Modifier.testTag("add_destination_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = ActionBlue
                        )
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Add destination", style = SmartMateType.labelMd, color = ActionBlue)
                    }
                    if (roverRobotId != null) {
                        TextButton(
                            onClick = { showAddStop = true },
                            modifier = Modifier.testTag("add_stop_button")
                        ) { Text("Add stop", style = SmartMateType.labelMd) }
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
                            Text(if (syncingRoutes) "Syncing…" else "Sync routes", style = SmartMateType.labelMd)
                        }
                        Spacer(modifier = Modifier.width(Spacing.xs))
                    }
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
                        .padding(Spacing.md)
                ) {
                    Text(
                        text = actionError!!,
                        color = StatusRed,
                        style = SmartMateType.monoSm
                    )
                }
            }

            syncMessage?.let { message ->
                Text(
                    text = message,
                    style = SmartMateType.monoSm,
                    color = if (message == "Routes synced") StatusGreen else StatusRed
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
                            style = SmartMateType.bodyMd,
                            color = TextSecondary
                        )
                    }
                }
                filteredDestinations.isEmpty() -> {
                    // The design still lists the five slots when nothing is
                    // synced yet, with the note under them.
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        (0 until 5).forEach { slot ->
                            item(key = "slot_$slot") {
                                SlotRow(
                                    slot = slot,
                                    members = emptyList(),
                                    onPrintMarker = { dest -> markerStop = dest },
                                    onDelete = { dest ->
                                        deleteError = null
                                        pendingDelete = dest
                                    },
                                    onAssign = {
                                        addName = ""
                                        formError = null
                                        addRouteSlot = slot.toString()
                                        showAddDialog = true
                                    }
                                )
                            }
                        }
                        item(key = "no_routes_note") {
                            Text(
                                text = "No routes synced. Start the rover, then sync.",
                                style = SmartMateType.bodySm,
                                color = TextSecondary
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        if (DestinationLayout.showSlots(filteredDestinations)) {
                        // The design lists the five route slots in order. A slot
                            // with no route yet shows as unassigned.
                            (0 until 5).forEach { slot ->
                                val members = filteredDestinations.filter { it.route_slot == slot }
                                item(key = "slot_$slot") {
                                    SlotRow(
                                        slot = slot,
                                        members = members,
                                        onPrintMarker = { dest -> markerStop = dest },
                                        onDelete = { dest ->
                                            deleteError = null
                                            pendingDelete = dest
                                        },
                                        onAssign = {
                                            addName = ""
                                            formError = null
                                            addRouteSlot = slot.toString()
                                            showAddDialog = true
                                        },
                                        onRename = { dest ->
                                            renameText = dest.name
                                            renameError = null
                                            renameTarget = dest
                                        }
                                    )
                                }
                            }
                        }
                        // The design's empty-state note.
                        if (DestinationLayout.showSlots(filteredDestinations) && filteredDestinations.none { it.route_slot != null }) {
                            item(key = "no_routes_note") {
                                Text(
                                    text = "No routes synced. Start the rover, then sync.",
                                    style = SmartMateType.bodySm,
                                    color = TextSecondary
                                )
                            }
                        }
                        // ROS 2 rovers: stops grouped by the map they were recorded on.
                        DestinationLayout.sections(filteredDestinations, bookingMaps).forEach { section ->
                            item(key = "map_${section.mapId}") {
                                Column(Modifier.fillMaxWidth().testTag("map_section_${section.name}")) {
                                    Text(section.title.uppercase(), style = SmartMateType.labelMono,
                                        color = if (section.active) TextPrimary else TextSecondary)
                                    Text(section.subtitle, style = SmartMateType.bodySm, color = TextSecondary)
                                }
                            }
                            section.dock?.let { dock ->
                                item(key = "dock_${dock.id}") {
                                    DestinationCard(dest = dock, onPrintMarker = { markerStop = dock },
                                        onDelete = { deleteError = null; pendingDelete = dock })
                                }
                            }
                            items(section.stops, key = { it.id }) { dest ->
                                DestinationCard(dest = dest, onPrintMarker = { markerStop = dest },
                                    onDelete = { deleteError = null; pendingDelete = dest })
                            }
                        }
                        val loose = DestinationLayout.unmapped(filteredDestinations)
                        if (loose.isNotEmpty()) {
                            item(key = "loose_header") {
                                Text("OTHER DESTINATIONS", style = SmartMateType.labelMono, color = TextSecondary)
                            }
                            items(loose, key = { it.id }) { dest ->
                                DestinationCard(dest = dest, onPrintMarker = { markerStop = dest },
                                    onDelete = { deleteError = null; pendingDelete = dest })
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
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text("Pick the route slot the rover already has saved. The app sends only the slot number; the rover replays its own timed route.", style = SmartMateType.bodyMd)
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
                        Text("Robot: $roverName", style = SmartMateType.bodySm)
                        Text("Route slot", style = SmartMateType.titleMd)
                        if (roverRobotId == null) {
                            Text("No rover is registered. Sync the routes once the rover is online.", color = StatusRed, style = SmartMateType.bodySm)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                (0..4).forEach { slot ->
                                    FilterChip(
                                        selected = addRouteSlot == slot.toString(),
                                        enabled = !saving,
                                        onClick = { addRouteSlot = slot.toString() },
                                        label = { Text("Slot $slot", style = SmartMateType.labelMd) },
                                        shape = RoundedCornerShape(Radius.xs)
                                    )
                                }
                            }
                            Text(
                                "The rover replays the timed route saved in this slot. The app sends only the slot number.",
                                style = SmartMateType.bodySm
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
                            Text("Mark as Home Base", style = SmartMateType.bodyMd, color = TextPrimary)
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

        // Renaming a route label in the app.
        renameTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { if (!renaming) renameTarget = null },
                title = { Text("Rename ${target.name}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            label = { Text("Name") },
                            singleLine = true,
                            enabled = !renaming,
                            isError = renameText.length > 100,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "This renames the route in the app. The rover keeps the name it has in its own memory.",
                            style = SmartMateType.bodySm,
                            color = TextSecondary
                        )
                        renameError?.let { Text(it, color = StatusRed, style = SmartMateType.bodySm) }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = renameText.isNotBlank() && !renaming,
                        onClick = {
                            renaming = true
                            renameError = null
                            scope.launch {
                                try {
                                    apiClient.getService().updateDestination(
                                        target.id,
                                        UpdateDestinationRequest(name = renameText.trim())
                                    )
                                    renameTarget = null
                                    loadDestinations()
                                } catch (e: CancellationException) { throw e
                                } catch (e: Exception) {
                                    renameError = ApiErrorParser.parse(e).message
                                } finally { renaming = false }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                    ) { Text(if (renaming) "Saving…" else "Save") }
                },
                dismissButton = {
                    TextButton(enabled = !renaming, onClick = { renameTarget = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

/**
 * One route slot from the design's slot list.
 *
 * The rover identifies a saved route by its slot number, so the slot is the
 * heading and the stops of that route are named under it.
 */
@Composable
private fun SlotRow(
    slot: Int,
    members: List<Destination>,
    onPrintMarker: (Destination) -> Unit,
    onDelete: (Destination) -> Unit,
    onAssign: () -> Unit,
    onRename: (Destination) -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(Radius.md),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
            .testTag("slot_card_$slot")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                        style = SmartMateType.monoSm,
                        color = TextPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (members.isEmpty()) "— Unassigned" else members.first().name,
                            style = SmartMateType.titleMd,
                            color = if (members.isEmpty()) TextSecondary else TextPrimary,
                            modifier = Modifier.clickable(enabled = members.isNotEmpty()) {
                                members.firstOrNull()?.let { onRename(it) }
                            }
                        )
                        if (members.any { it.is_home }) {
                            Spacer(modifier = Modifier.width(6.dp))
                            StatusBadge(status = "HOME")
                        }
                    }
                    if (members.isNotEmpty()) {
                        Text(
                            text = slotRouteLine(members),
                            style = SmartMateType.monoSm,
                            color = TextSecondary
                        )
                    }
                }

                if (members.isEmpty()) {
                    TextButton(
                        onClick = onAssign,
                        modifier = Modifier.testTag("assign_slot_$slot")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Route,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = ActionBlue
                        )
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Assign", style = SmartMateType.labelMd, color = ActionBlue)
                    }
                }
            }

            members.forEach { dest ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = StopRules.stopLine(dest) ?: dest.name,
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (StopRules.isStop(dest)) {
                            TextButton(
                                onClick = { onPrintMarker(dest) },
                                modifier = Modifier.testTag("marker_button_${dest.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = ActionBlue
                                )
                                Spacer(modifier = Modifier.width(Spacing.xs))
                                Text("Print marker", style = SmartMateType.labelMd, color = ActionBlue)
                            }
                        }
                        IconButton(
                            onClick = { onDelete(dest) },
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
                }
            }
        }
    }
}

/** "24 steps · 4 checkpoints · Room 101" for one saved route slot. */
private fun slotRouteLine(members: List<Destination>): String {
    val route = members.firstOrNull { it.route_steps != null } ?: members.first()
    val steps = route.route_steps ?: 0
    val checkpoints = route.route_checkpoints ?: 0
    return buildString {
        append("$steps steps")
        if (checkpoints > 0) append(" · $checkpoints checkpoints")
        route.route_room?.let { append(" · Room $it") }
    }
}

/** A map destination that is not a saved route slot. */
@Composable
private fun DestinationCard(
    dest: Destination,
    onPrintMarker: (Destination) -> Unit,
    onDelete: (Destination) -> Unit
) {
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
                .padding(Spacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dest.name,
                        style = SmartMateType.titleMd,
                        color = TextPrimary
                    )
                    Text(
                        text = "Map: ${dest.map_id ?: "default"}",
                        style = SmartMateType.monoSm,
                        color = TextSecondary
                    )
                }
                if (StopRules.isStop(dest)) {
                    TextButton(
                        onClick = { onPrintMarker(dest) },
                        modifier = Modifier.testTag("marker_button_${dest.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = ActionBlue
                        )
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Print marker", style = SmartMateType.labelMd, color = ActionBlue)
                    }
                }
                IconButton(
                    onClick = { onDelete(dest) },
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
        }
    }
}
