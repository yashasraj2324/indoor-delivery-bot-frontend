package com.example.robotoperator.ui.screens.deliveries

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.example.robotoperator.data.model.isDeliveryLifecycleComplete
import com.example.robotoperator.data.model.DeliveryAction
import com.example.robotoperator.data.model.BookingMapInfo
import com.example.robotoperator.data.model.BookingMaps
import com.example.robotoperator.data.model.DeliveryWorkflow
import com.example.robotoperator.data.model.StopPlan
import com.example.robotoperator.data.model.deliveryActionLabel
import com.example.robotoperator.data.model.nextDeliveryAction
import com.example.robotoperator.data.model.DeliveryDefaults
import com.example.robotoperator.data.model.nextStepHint
import com.example.robotoperator.data.model.deliveryLifecycleIndex
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.CreateDeliveryRequest
import com.example.robotoperator.data.model.Delivery
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.isAdministratorRole
import com.example.robotoperator.data.model.isDeliveryActionVisible
import com.example.robotoperator.data.model.isValidDeliveryRoute
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.state.AuthManager
import com.example.robotoperator.data.robot.StopRules
import com.example.robotoperator.state.RobotStateHolder
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun DeliveriesScreen(
    apiClient: ApiClient,
    stateHolder: RobotStateHolder,
    settingsStore: ServerSettingsStore,
    authManager: AuthManager,
    onSelectDelivery: (String) -> Unit
) {
    var deliveries by remember { mutableStateOf<List<Delivery>>(emptyList()) }
    var destinations by remember { mutableStateOf<List<Destination>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isCreating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    // Mid-route stops can be booked only when the rover firmware reports it (unknown counts as no).
    var multiStop by remember { mutableStateOf(false) }

    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var selectedDestinationId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSourceId by rememberSaveable { mutableStateOf<String?>(null) }

    var search by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("ACTIVE") }
    var destinationSearch by rememberSaveable { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }
    var pendingAction by remember { mutableStateOf<Pair<DeliveryAction, String>?>(null) }
    var isExecutingAction by remember { mutableStateOf(false) }
    var extraStops by remember { mutableStateOf<List<String>>(emptyList()) }
    var bookingMaps by remember { mutableStateOf<List<BookingMapInfo>>(emptyList()) }
    var selectedMapId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    // The design's receipt card: the code the recipient reads off the rover.
    var verificationCode by rememberSaveable { mutableStateOf("") }
    val searchFiltered = deliveries.filter { search.isBlank() ||
        it.id.contains(search, true) || it.destination_name.orEmpty().contains(search, true) || it.source_name.orEmpty().contains(search, true) ||
        DeliveryWorkflow.statusLabel(it).contains(search, true) }
    // The design's segmented filter: what still needs the operator, what is
    // finished, and everything the backend has recorded.
    val filteredDeliveries = searchFiltered.filter {
        when (statusFilter) {
            "ACTIVE" -> DeliveryWorkflow.bucket(it) == "ACTIVE"
            "COMPLETED" -> DeliveryWorkflow.bucket(it) == "COMPLETED"
            "CANCELLED" -> DeliveryWorkflow.bucket(it) == "CANCELLED"
            else -> true
        }
    }
    val activeCount = searchFiltered.count { DeliveryWorkflow.bucket(it) == "ACTIVE" }
    val completedCount = searchFiltered.count { DeliveryWorkflow.bucket(it) == "COMPLETED" }
    val cancelledCount = searchFiltered.count { DeliveryWorkflow.bucket(it) == "CANCELLED" }
    val robotStatus by stateHolder.robotStatus.collectAsState()
    val currentUser by authManager.currentUser.collectAsState()
    val isAdmin = isAdministratorRole(currentUser?.role)
    val scope = rememberCoroutineScope()

    fun loadData() {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                val service = apiClient.getService()
                // Role-based list: ADMIN gets full deliveries list; USER gets only their own deliveries
                deliveries = if (isAdmin) {
                    service.getDeliveries()
                } else {
                    service.getMyDeliveries()
                }
                destinations = service.getDestinations()
                bookingMaps = try { service.getBookingMaps() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
                multiStop = try {
                    service.getRoverCapabilities().multi_stop
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
            } catch (e: CancellationException) { throw e
            } catch (t: Exception) {
                errorMessage = ApiErrorParser.parse(t).message
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(currentUser?.role) {
        loadData()
    }

    // The design's "Confirm" on the receipt card: it records the hand-over on
    // the delivery that is waiting for it. The code itself is verified by the
    // rover, so it is shown to the operator but never sent as a secret.
    fun onConfirmReceipt() {
        val target = deliveries.firstOrNull {
            !isDeliveryLifecycleComplete(it) && it.status.equals("ARRIVED", ignoreCase = true)
        }
        if (target == null) {
            actionError = "No delivery is waiting for a receipt confirmation."
            return
        }
        scope.launch {
            isExecutingAction = true
            actionError = null
            try {
                apiClient.getService().confirmPickupDelivery(target.id)
                verificationCode = ""
                loadData()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Exception) {
                actionError = ApiErrorParser.parse(t).message
            } finally {
                isExecutingAction = false
            }
        }
    }

    Scaffold(
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isAdmin) "DELIVERIES" else "MY DELIVERIES",
                    style = SmartMateType.headlineSm,
                    color = TextPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            selectedDestinationId = null
                            extraStops = emptyList()
                            selectedMapId = null          // start on the rover's active map
                            selectedSourceId = null
                            destinationSearch = ""
                            createError = null
                            showCreateDialog = true
                        },
                        modifier = Modifier.testTag("new_delivery_action")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = ActionBlue
                        )
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("New delivery", style = SmartMateType.labelMd, color = ActionBlue)
                    }
                    IconButton(
                        onClick = { loadData() },
                        enabled = !isLoading,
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

            // Segmented status filter from the design: what still needs the
            // operator, what is finished, and everything on record.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                listOf(
                    "ACTIVE" to "Active ($activeCount)",
                    "COMPLETED" to "Completed ($completedCount)",
                    "CANCELLED" to "Cancelled ($cancelledCount)",
                    "ALL" to "All"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { statusFilter = key },
                        label = { Text(label, style = SmartMateType.labelMd) },
                        shape = RoundedCornerShape(Radius.xs),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("delivery_filter_$key")
                    )
                }
            }

            if (isAdmin && DeliveryWorkflow.clearableCount(deliveries) > 0) {
                OutlinedButton(
                    onClick = { confirmClear = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("clear_cancelled_button"),
                    shape = RoundedCornerShape(Radius.sm)
                ) { Text("Clear cancelled & stopped (${DeliveryWorkflow.clearableCount(deliveries)})", color = StatusRed) }
            }

            if (!errorMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(StatusRedBg)
                        .border(1.dp, StatusRedBorder, RoundedCornerShape(Radius.xs))
                        .padding(Spacing.md)
                ) {
                    Text(
                        text = errorMessage!!,
                        style = SmartMateType.monoSm,
                        color = StatusRed
                    )
                }
            }

            OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Search pickup, destination, status or ID") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("delivery_search"))
            if (!isAdmin) Text("Use New delivery to choose pickup and destination. An operator dispatches the robot.", style = SmartMateType.bodySm, color = TextSecondary)

            // The design's receipt card. The backend has no verification
            // endpoint, so this renders as guidance only — it never claims a
            // verification was submitted or accepted.
            if (!isAdmin) {
                Card(
                    shape = RoundedCornerShape(Radius.md),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                        .testTag("receipt_verification_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Scan QR code to verify",
                                style = SmartMateType.titleMd,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "The recipient confirms the hand-over with the code shown on the rover. " +
                                "Verification is recorded by the backend; this app does not submit receipt codes.",
                            style = SmartMateType.bodySm,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = verificationCode,
                            onValueChange = { verificationCode = it.filter { c -> c.isDigit() }.take(4) },
                            label = { Text("Verification code (optional)") },
                            singleLine = true,
                            enabled = !isExecutingAction,
                            modifier = Modifier.fillMaxWidth().testTag("verification_code_input")
                        )
                        Button(
                            onClick = { onConfirmReceipt() },
                            enabled = !isExecutingAction,
                            shape = RoundedCornerShape(Radius.sm),
                            colors = ButtonDefaults.buttonColors(containerColor = ActionBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("verification_confirm_button")
                        ) {
                            Text("Confirm", style = SmartMateType.labelLg)
                        }
                    }
                }
            }

            if (errorMessage != null) TextButton(onClick = { loadData() }) { Text("Retry") }
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Loading deliveries...",
                            style = SmartMateType.bodyMd,
                            color = TextSecondary
                        )
                    }
                }
                filteredDeliveries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (errorMessage != null) "Deliveries could not be loaded. Tap Retry to try again." else if (search.isNotBlank()) "No matching deliveries. Try a different search." else when (statusFilter) {
                                "ACTIVE" -> "No deliveries waiting on an action."
                                "COMPLETED" -> "No completed deliveries yet."
                                else -> if (isAdmin) "No deliveries yet — Create a delivery to assign a saved route slot." else "No deliveries assigned to your account yet."
                            },
                            style = SmartMateType.bodyMd,
                            color = TextSecondary
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredDeliveries, key = { it.id }) { delivery ->
                            val nextAction = nextDeliveryAction(delivery)
                            Card(
                                shape = RoundedCornerShape(Radius.md),
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                                    .clickable { onSelectDelivery(delivery.id) }
                                    .testTag("delivery_item_${delivery.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(Spacing.lg),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    // Status and the delivery reference on one line.
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusBadge(
                                            status = DeliveryWorkflow.statusLabel(delivery)
                                        )
                                        Spacer(modifier = Modifier.width(Spacing.sm))
                                        Text(
                                            text = "${delivery.id.take(8).uppercase()} · ${formatDeliveryTime(delivery.created_at)}",
                                            style = SmartMateType.monoSm,
                                            color = TextSecondary,
                                            maxLines = 1
                                        )
                                    }

                                    Text(
                                        text = (if (delivery.stop_count > 1)
                                                listOf(delivery.source_name ?: "Dock") + delivery.stop_names.map { it ?: "?" } + (delivery.source_name ?: "Dock")
                                            else listOf(delivery.source_name, delivery.destination_name))
                                            .filterNot { it.isNullOrBlank() }
                                            .joinToString(" → ")
                                            .ifBlank { "Delivery ${delivery.id.take(8)}" },
                                        style = SmartMateType.titleMd,
                                        color = TextPrimary
                                    )

                                    // The saved route slot the rover replays, when the
                                    // backend has one on record for this destination.
                                    val routeSlot = destinations.firstOrNull { it.id == delivery.destination_id }
                                        ?.route_slot
                                    val slotLine = routeSlot?.let { "Route Slot %02d".format(it) }
                                    val recipient = delivery.recipient_name
                                    if (slotLine != null || !recipient.isNullOrBlank()) {
                                        Text(
                                            text = listOf(
                                                slotLine,
                                                recipient?.takeIf { it.isNotBlank() }?.let { "Recipient: $it" }
                                            ).filterNotNull().joinToString(" · "),
                                            style = SmartMateType.bodySm,
                                            color = TextSecondary
                                        )
                                    }

                                    StopRules.markerCheckText(delivery.marker_check)?.let { text ->
                                        Text(
                                            text = text,
                                            style = SmartMateType.monoSm,
                                            color = if (delivery.marker_check == "NOT_SEEN") StatusRed else TextSecondary,
                                            modifier = Modifier.testTag("marker_check_${delivery.id}")
                                        )
                                    }

                                    nextStepHint(delivery)?.let { hint ->
                                        // The design's user card numbers the step;
                                        // the admin card shows the plain hint.
                                        val stepNo = deliveryLifecycleIndex(delivery) + 1
                                        Text(
                                            text = if (isAdmin) hint else "Step $stepNo/8 · $hint",
                                            style = SmartMateType.bodySm,
                                            color = TextSecondary
                                        )
                                    }

                                    // Exactly one action per card, and only
                                    // when the delivery is waiting for it. The
                                    // backend decides what this role may do, so
                                    // a user who must confirm a pickup sees the
                                    // same action the detail screen offers.
                                    val visibleAction = nextAction?.takeIf {
                                        isDeliveryActionVisible(currentUser?.role, it)
                                    }
                                    val waitingForAdmin = DeliveryWorkflow.awaitingApproval(delivery) && !isAdmin
                                    if (waitingForAdmin) {
                                        Text(
                                            DeliveryWorkflow.AWAITING_APPROVAL_TEXT,
                                            style = SmartMateType.labelMd,
                                            color = StatusAmber,
                                            modifier = Modifier.fillMaxWidth().testTag("awaiting_approval_${delivery.id}")
                                        )
                                    }
                                    if (DeliveryWorkflow.canReject(currentUser?.role, currentUser?.id, delivery)) {
                                        OutlinedButton(
                                            onClick = { pendingAction = DeliveryAction.CANCEL to delivery.id },
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("reject_delivery_${delivery.id}"),
                                            shape = RoundedCornerShape(Radius.sm)
                                        ) { Text(if (isAdmin) "Reject" else "Withdraw booking", color = StatusRed) }
                                    }
                                    if (DeliveryWorkflow.canDelete(currentUser?.role, currentUser?.id, delivery)) {
                                        OutlinedButton(
                                            onClick = { pendingDelete = delivery.id },
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete_delivery_${delivery.id}"),
                                            shape = RoundedCornerShape(Radius.sm)
                                        ) { Text("Delete", color = StatusRed) }
                                    }
                                    if (visibleAction != null) {
                                        Button(
                                            onClick = { pendingAction = visibleAction to delivery.id },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("delivery_action_${delivery.id}"),
                                            shape = RoundedCornerShape(Radius.sm),
                                            colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                                        ) {
                                            Text(
                                                deliveryActionLabel(visibleAction),
                                                style = SmartMateType.labelLg
                                            )
                                        }
                                    } else if (!isAdmin) {
                                        // The design's user card: every delivery
                                        // opens its detail from here.
                                        OutlinedButton(
                                            onClick = { onSelectDelivery(delivery.id) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("delivery_status_${delivery.id}"),
                                            shape = RoundedCornerShape(Radius.sm)
                                        ) {
                                            Text(
                                                "Check status",
                                                style = SmartMateType.labelLg,
                                                color = ActionBlue
                                            )
                                        }
                                    } else if (nextAction == null && !isDeliveryLifecycleComplete(delivery)) {
                                        Text(
                                            text = "Waiting for the rover - no action needed",
                                            style = SmartMateType.bodySm,
                                            color = TextSecondary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("delivery_waiting_${delivery.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Map rovers always start from the dock: pre-select it so only the destination has to be chosen.
        // Map first: the user picks a map, then only that map's dock and stops are offered.
        val mapChoices = BookingMaps.maps(destinations, bookingMaps)
        val currentMap = BookingMaps.resolve(mapChoices, selectedMapId)
        val mapDestinations = BookingMaps.forMap(destinations, currentMap?.id)
        LaunchedEffect(mapDestinations, showCreateDialog) {
            if (showCreateDialog) {
                val dock = DeliveryDefaults.defaultSource(mapDestinations)
                    ?.takeIf { mapDestinations.none { d -> d.route_slot != null } }
                // the start is always the chosen map's dock (also repairs a start left over from another map)
                if (dock != null && selectedSourceId != dock.id) selectedSourceId = dock.id
            }
        }

        if (showCreateDialog) {
            AlertDialog(
                onDismissRequest = { if (!isCreating) showCreateDialog = false },
                title = { Text("Create delivery") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Choose where to send the rover. It leaves its dock, drives to each stop in order, and returns to the dock after you scan the QR code at the last one.${if (isAdmin) "" else " An admin approves and dispatches your request."}", style = SmartMateType.bodyMd)
                        createError?.let { Text(it, color = StatusRed, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        if (destinations.isEmpty()) {
                            Text(errorMessage ?: "No destinations found. Create one in More > Destinations first.", style = SmartMateType.bodySm, color = StatusRed)
                            TextButton(enabled = !isLoading, onClick = { loadData() }) { Text("Reload destinations") }
                        } else {
                            if (mapChoices.isNotEmpty()) {
                                Text("1. Select map", style = SmartMateType.labelMono, color = TextSecondary)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("booking_map_chips")
                                ) {
                                    mapChoices.forEach { m ->
                                        FilterChip(
                                            selected = m.id == currentMap?.id,
                                            enabled = !isCreating,
                                            onClick = {
                                                if (m.id != currentMap?.id) {
                                                    // a different map: stops chosen on the old one do not carry over
                                                    extraStops = BookingMaps.stopsAfterSwitch(extraStops, destinations, m.id)
                                                    selectedDestinationId = null
                                                    selectedSourceId = BookingMaps.dockOf(destinations, m.id)?.id
                                                    selectedMapId = m.id
                                                }
                                            },
                                            label = { Text(m.name + if (m.active) " ●" else "", style = SmartMateType.labelMd) },
                                            modifier = Modifier.testTag("booking_map_${m.name}")
                                        )
                                    }
                                }
                                Text(BookingMaps.describe(currentMap), style = SmartMateType.bodySm, color = TextSecondary,
                                    modifier = Modifier.testTag("booking_map_hint"))
                                Text("2. Choose where to go", style = SmartMateType.labelMono, color = TextSecondary)
                            }
                            DeliveryLocationSelection(
                                locations = mapDestinations,
                                sourceId = selectedSourceId,
                                destinationId = selectedDestinationId,
                                enabled = !isCreating,
                                onSourceSelected = { selectedSourceId = it; selectedDestinationId = null },
                                onDestinationSelected = { selectedDestinationId = it; extraStops = extraStops.filterNot { s -> s == it } },
                                multiStop = multiStop
                            )
                            if (selectedDestinationId != null) {
                                val first = mapDestinations.firstOrNull { it.id == selectedDestinationId }
                                val route = listOfNotNull(selectedDestinationId) + extraStops
                                val names = route.map { id -> destinations.firstOrNull { it.id == id }?.name ?: "?" }
                                val dockName = DeliveryDefaults.dock(mapDestinations)?.name ?: "Dock"
                                Text(StopPlan.summary(dockName, names), style = SmartMateType.labelMd, color = TextPrimary,
                                    modifier = Modifier.testTag("route_summary"))
                                extraStops.forEachIndexed { i, id ->
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Text("Stop ${i + 2}: ${destinations.firstOrNull { it.id == id }?.name ?: id}", modifier = Modifier.weight(1f), style = SmartMateType.bodySm)
                                        TextButton(enabled = i > 0, onClick = { extraStops = StopPlan.moveUp(extraStops, i) }) { Text("↑") }
                                        TextButton(enabled = i < extraStops.lastIndex, onClick = { extraStops = StopPlan.moveDown(extraStops, i) }) { Text("↓") }
                                        TextButton(onClick = { extraStops = StopPlan.remove(extraStops, id) }) { Text("Remove", color = StatusRed) }
                                    }
                                }
                                val candidates = mapDestinations.filter { d ->
                                    !d.is_home && d.id != selectedDestinationId && d.id !in extraStops &&
                                        d.robot_id == first?.robot_id && d.map_id == first?.map_id
                                }
                                if (candidates.isNotEmpty() && route.size < StopPlan.MAX_STOPS) {
                                    Text("Add another stop", style = SmartMateType.labelMono, color = TextSecondary)
                                    candidates.take(8).forEach { d ->
                                        TextButton(onClick = { extraStops = StopPlan.add(extraStops, d.id) },
                                            modifier = Modifier.testTag("add_stop_${d.id}")) { Text("+ ${d.name}") }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val destId = selectedDestinationId ?: return@Button
                            val source = destinations.firstOrNull { it.id == selectedSourceId }
                            val destination = destinations.firstOrNull { it.id == destId }
                            if (!isValidDeliveryRoute(source, destination)) {
                                createError = "Choose a destination on the selected robot. Map destinations need a matching pickup location."
                                return@Button
                            }
                            val robotId = destination!!.robot_id!!

                            if (isCreating) return@Button
                            isCreating = true
                            createError = null
                            scope.launch {
                                try {
                                    val newDel = apiClient.getService().createDelivery(
                                        CreateDeliveryRequest(
                                            destination_id = destId,
                                            source_id = source?.id,
                                            robot_id = robotId,
                                            extra_stop_ids = extraStops
                                        )
                                    )
                                    // An admin's booking starts at once; a user's booking waits for an admin to approve it.
                                    if (isAdmin && DeliveryDefaults.dock(mapDestinations)?.id == source?.id) {
                                        try { apiClient.getService().dispatchDelivery(newDel.id) }
                                        catch (e: CancellationException) { throw e }
                                        catch (_: Exception) { /* the detail screen shows the state and the Dispatch retry */ }
                                    }
                                    showCreateDialog = false
                                    loadData()
                                    onSelectDelivery(newDel.id)
                                } catch (e: CancellationException) { throw e
                                } catch (t: Exception) {
                                    val parsed = ApiErrorParser.parse(t)
                                    createError = if (parsed.statusCode == 403) {
                                        "You don't have access to this robot. Ask an admin to grant access."
                                    } else {
                                        parsed.message
                                    }
                                } finally {
                                    isCreating = false
                                }
                            }
                        },
                        enabled = isValidDeliveryRoute(destinations.firstOrNull { it.id == selectedSourceId }, destinations.firstOrNull { it.id == selectedDestinationId }) && !isCreating,
                        shape = RoundedCornerShape(Radius.sm),
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                    ) {
                        Text(if (isCreating) "Sending…" else if (isAdmin) "Book & Start" else "Request delivery", style = SmartMateType.labelLg)
                    }
                },
                dismissButton = {
                    TextButton(enabled = !isCreating, onClick = { showCreateDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        pendingDelete?.let { id ->
            AlertDialog(
                onDismissRequest = { if (!isExecutingAction) pendingDelete = null },
                title = { Text("Delete this delivery?") },
                text = {
                    Column {
                        Text("It is removed from the history for good. Only cancelled or stopped deliveries can be deleted.", style = SmartMateType.bodyMd)
                        actionError?.let { Text(it, color = StatusRed) }
                    }
                },
                confirmButton = {
                    TextButton(enabled = !isExecutingAction, onClick = {
                        isExecutingAction = true; actionError = null
                        scope.launch {
                            try { apiClient.getService().deleteDelivery(id); pendingDelete = null; loadData() }
                            catch (e: CancellationException) { throw e }
                            catch (t: Exception) { actionError = ApiErrorParser.parse(t).message }
                            finally { isExecutingAction = false }
                        }
                    }) { Text(if (isExecutingAction) "Deleting…" else "Delete", color = StatusRed) }
                },
                dismissButton = { TextButton(enabled = !isExecutingAction, onClick = { pendingDelete = null }) { Text("Back") } }
            )
        }
        if (confirmClear) {
            AlertDialog(
                onDismissRequest = { if (!isExecutingAction) confirmClear = false },
                title = { Text("Clear cancelled & stopped?") },
                text = {
                    Column {
                        Text("Deletes all ${DeliveryWorkflow.clearableCount(deliveries)} cancelled and emergency-stopped deliveries. Completed deliveries are kept.", style = SmartMateType.bodyMd)
                        actionError?.let { Text(it, color = StatusRed) }
                    }
                },
                confirmButton = {
                    TextButton(enabled = !isExecutingAction, onClick = {
                        isExecutingAction = true; actionError = null
                        scope.launch {
                            try { apiClient.getService().clearCancelledDeliveries(); confirmClear = false; loadData() }
                            catch (e: CancellationException) { throw e }
                            catch (t: Exception) { actionError = ApiErrorParser.parse(t).message }
                            finally { isExecutingAction = false }
                        }
                    }) { Text(if (isExecutingAction) "Clearing…" else "Clear", color = StatusRed) }
                },
                dismissButton = { TextButton(enabled = !isExecutingAction, onClick = { confirmClear = false }) { Text("Back") } }
            )
        }

        // The card action is confirmed before it is sent, so a tap never
        // drives the rover by accident.
        pendingAction?.let { (action, deliveryId) ->
            AlertDialog(
                onDismissRequest = { if (!isExecutingAction) pendingAction = null },
                title = {
                    Text(
                        when (action) {
                            DeliveryAction.DISPATCH -> "Approve & dispatch this delivery?"
                            DeliveryAction.CONFIRM_LOADING -> "Confirm package loaded?"
                            DeliveryAction.CONFIRM_PICKUP -> "Confirm package received?"
                            DeliveryAction.CANCEL -> "Cancel this delivery?"
                        }
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            when (action) {
                                DeliveryAction.DISPATCH -> "The rover leaves its dock and drives to the destination. At each stop, scan the QR code it shows; after the last stop it returns to the dock."
                                DeliveryAction.CONFIRM_LOADING -> "The rover starts the saved route to the destination. The recipient verifies the parcel with the code on the rover."
                                DeliveryAction.CONFIRM_PICKUP -> "Record the hand-over. The recipient normally verifies the parcel with the code shown on the rover."
                                DeliveryAction.CANCEL -> "A booking that was not dispatched yet is simply cancelled. For a delivery in progress this requests the cancellation; it does not confirm the rover has physically stopped."
                            },
                            style = SmartMateType.bodyMd
                        )
                        actionError?.let {
                            Text(
                                it,
                                color = StatusRed,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !isExecutingAction,
                        onClick = {
                            isExecutingAction = true
                            actionError = null
                            scope.launch {
                                try {
                                    val service = apiClient.getService()
                                    when (action) {
                                        DeliveryAction.DISPATCH -> service.dispatchDelivery(deliveryId)
                                        DeliveryAction.CONFIRM_LOADING -> service.confirmLoadingDelivery(deliveryId)
                                        DeliveryAction.CONFIRM_PICKUP -> service.confirmPickupDelivery(deliveryId)
                                        DeliveryAction.CANCEL -> service.cancelDelivery(deliveryId)
                                    }
                                    pendingAction = null
                                    loadData()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (t: Exception) {
                                    actionError = ApiErrorParser.parse(t).message
                                } finally {
                                    isExecutingAction = false
                                }
                            }
                        }
                    ) { Text(if (isExecutingAction) "Sending…" else "Confirm") }
                },
                dismissButton = {
                    TextButton(enabled = !isExecutingAction, onClick = { pendingAction = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

/** "09:12" from the backend's ISO timestamp, so cards read like the design. */
private fun formatDeliveryTime(raw: String?): String {
    if (raw.isNullOrBlank()) return "--:--"
    val time = raw.substringAfter('T', "").takeIf { it.isNotBlank() }
    return (time ?: raw).take(5)
}
