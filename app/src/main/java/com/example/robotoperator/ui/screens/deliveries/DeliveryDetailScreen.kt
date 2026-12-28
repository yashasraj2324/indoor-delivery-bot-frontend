package com.example.robotoperator.ui.screens.deliveries

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.example.robotoperator.data.model.isDeliveryActionAvailable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.Delivery
import com.example.robotoperator.data.model.DeliveryAction
import com.example.robotoperator.data.model.DeliveryWorkflow
import com.example.robotoperator.data.model.DeliveryHistoryItem
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.deliveryProgressIndex
import com.example.robotoperator.data.model.deliveryProgressSteps
import com.example.robotoperator.data.model.deliveryLifecycleIndex
import com.example.robotoperator.data.model.deliveryLifecycleSteps
import com.example.robotoperator.data.model.QrScanInbox
import com.example.robotoperator.data.model.QrVerification
import com.example.robotoperator.data.model.isDeliveryActionVisible
import com.example.robotoperator.data.model.isAdministratorRole
import com.example.robotoperator.data.model.isDeliveryLifecycleComplete
import com.example.robotoperator.ui.components.KeyValRow
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.SocketTimeoutException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryDetailScreen(
    deliveryId: String,
    apiClient: ApiClient,
    userRole: String?,
    onNavigateBack: () -> Unit
) {
    var delivery by remember { mutableStateOf<Delivery?>(null) }
    var destinations by remember { mutableStateOf<List<Destination>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var pendingAction by remember { mutableStateOf<DeliveryAction?>(null) }
    var isExecutingAction by remember { mutableStateOf(false) }
    var confirmReturn by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var qrError by remember { mutableStateOf<String?>(null) }
    var qrCode by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current
    val pendingScan by QrScanInbox.pending.collectAsState()
    var showScanner by remember { mutableStateOf(false) }
    var cameraDenied by remember { mutableStateOf(false) }
    val cameraPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraDenied = !granted
        if (granted) showScanner = true
        else qrError = "Camera permission denied. Type the code shown under the QR instead."
    }

    fun verifyQr(raw: String) {
        val scan = QrVerification.parse(raw)
        val body = scan?.let { QrVerification.requestFor(it, deliveryId) }
        if (body == null) {
            qrError = if (scan?.deliveryId != null) "This QR belongs to a different delivery." else "That is not a delivery verification code."
            return
        }
        if (isExecutingAction) return
        isExecutingAction = true
        qrError = null
        scope.launch {
            try {
                delivery = apiClient.getService().verifyDeliveryQr(deliveryId, body)
                qrCode = ""
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { qrError = ApiErrorParser.parse(e).message
            } finally { isExecutingAction = false }
        }
    }

    // A scan made with the phone's own camera arrives as a smartmate:// link.
    LaunchedEffect(pendingScan, delivery?.status) {
        val raw = pendingScan ?: return@LaunchedEffect
        val d = delivery ?: return@LaunchedEffect
        if (QrVerification.isAwaitingVerification(d)) { QrScanInbox.consume(); verifyQr(raw) }
    }

    suspend fun fetchDelivery() {
        try {
            val fetched = apiClient.getService().getDelivery(deliveryId)
            fetchError = null
            val previous = delivery
            delivery = fetched.copy(
                physical_execution_confirmed = fetched.physical_execution_confirmed
                    ?: previous?.physical_execution_confirmed,
                cancellation_requested = fetched.cancellation_requested
                    ?: previous?.cancellation_requested
            )
        } catch (e: CancellationException) { throw e
        } catch (t: Exception) {
            fetchError = ApiErrorParser.parse(t).message
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(deliveryId) {
        // The route slot belongs to the destination record, so the summary can
        // only show a slot the backend actually stored.
        destinations = try {
            apiClient.getService().getDestinations()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        while (isActive) {
            if (!isExecutingAction) fetchDelivery()
            delay(3000)
        }
    }

    if (confirmReturn) {
        AlertDialog(
            onDismissRequest = { if (!isExecutingAction) confirmReturn = false },
            title = { Text("Send the rover back to the dock?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("The current leg is abandoned and the rover drives home. If its emergency stop is latched it will refuse until someone clears it on the rover; this app never clears it.")
                actionError?.let { Text(it, color = StatusRed, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            } },
            confirmButton = { TextButton(enabled = !isExecutingAction, onClick = {
                isExecutingAction = true; actionError = null
                scope.launch {
                    try { delivery = apiClient.getService().returnDeliveryToDock(deliveryId); confirmReturn = false }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { actionError = ApiErrorParser.parse(e).message }
                    finally { isExecutingAction = false }
                }
            }) { Text(if (isExecutingAction) "Sending…" else "Return to Dock") } },
            dismissButton = { TextButton(enabled = !isExecutingAction, onClick = { confirmReturn = false; actionError = null }) { Text("Back") } }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!isExecutingAction) confirmDelete = false },
            title = { Text("Delete this delivery?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("It is removed from the history for good. Only cancelled or stopped deliveries can be deleted.")
                actionError?.let { Text(it, color = StatusRed) }
            } },
            confirmButton = { TextButton(enabled = !isExecutingAction, onClick = {
                isExecutingAction = true; actionError = null
                scope.launch {
                    try { apiClient.getService().deleteDelivery(deliveryId); confirmDelete = false; onNavigateBack() }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { actionError = ApiErrorParser.parse(e).message }
                    finally { isExecutingAction = false }
                }
            }) { Text(if (isExecutingAction) "Deleting…" else "Delete", color = StatusRed) } },
            dismissButton = { TextButton(enabled = !isExecutingAction, onClick = { confirmDelete = false; actionError = null }) { Text("Back") } }
        )
    }

    pendingAction?.let { action ->
        val stillAvailable = delivery?.let { isDeliveryActionVisible(userRole, action) && isDeliveryActionAvailable(it, action) } == true
        AlertDialog(
            onDismissRequest = { if (!isExecutingAction) pendingAction = null },
            title = { Text(when(action) {
                DeliveryAction.DISPATCH -> "Approve & dispatch this delivery?"
                DeliveryAction.CONFIRM_PICKUP -> "Confirm package received?"
                DeliveryAction.CONFIRM_LOADING -> "Confirm package loaded?"
                DeliveryAction.CANCEL -> "Request cancellation?"
            }) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(when(action) {
                    DeliveryAction.DISPATCH -> "The rover leaves its dock and drives to the destination. When it arrives, scan the QR code it shows; it then returns to the dock."
                    DeliveryAction.CONFIRM_LOADING -> "Step 2: the rover starts the saved route to the destination. The recipient verifies the parcel with the code on the rover."
                    DeliveryAction.CONFIRM_PICKUP -> "Step 3: record the hand-over. The recipient normally verifies the parcel with the code shown on the rover; this only records what the operator saw."
                    DeliveryAction.CANCEL -> "This requests cancellation. It does not confirm the robot has physically stopped."
                })
                if (!stillAvailable) Text("The delivery state has changed. Close this dialog to review it.")
                actionError?.let { Text(it, color = StatusRed, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            } },
            confirmButton = { TextButton(enabled = stillAvailable && !isExecutingAction && fetchError == null, onClick = {
                isExecutingAction = true
                actionError = null
                scope.launch {
                    try {
                        delivery = when(action) {
                            DeliveryAction.DISPATCH -> apiClient.getService().dispatchDelivery(deliveryId)
                            DeliveryAction.CONFIRM_PICKUP -> apiClient.getService().confirmPickupDelivery(deliveryId)
                            DeliveryAction.CONFIRM_LOADING -> apiClient.getService().confirmLoadingDelivery(deliveryId)
                            DeliveryAction.CANCEL -> apiClient.getService().cancelDelivery(deliveryId)
                        }
                        pendingAction = null
                    } catch (e: CancellationException) { throw e
                    } catch (e: SocketTimeoutException) {
                        actionError = "Connection timed out while the robot was active. Its current state is unknown; check the dashboard before retrying."
                    } catch (e: Exception) { actionError = ApiErrorParser.parse(e).message
                    } finally { isExecutingAction = false }
                }
            }) { Text(if (isExecutingAction) "Sending…" else "Confirm") } },
            dismissButton = { TextButton(enabled = !isExecutingAction, onClick = { pendingAction = null; actionError = null }) { Text("Back") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = deliveryId.take(8).uppercase(),
                        style = SmartMateType.headlineSm,
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = TextPrimary
                        )
                    }
                },
                actions = {
                    // The design's overflow action on the detail header.
                    var menuOpen by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(40.dp).testTag("delivery_overflow")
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
                                text = { Text("Refresh", style = SmartMateType.bodyMd) },
                                onClick = {
                                    menuOpen = false
                                    scope.launch { fetchDelivery() }
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PureWhite,
                    titleContentColor = TextPrimary
                )
            )
        },
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        if (isLoading && delivery == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Loading delivery details...",
                    style = SmartMateType.bodyMd,
                    color = TextSecondary
                )
            }
        } else if (delivery == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = fetchError ?: "Delivery not found",
                        style = SmartMateType.bodyMd,
                        color = StatusRed
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { scope.launch { fetchDelivery() } }) {
                        Text("Retry")
                    }
                }
            }
        } else {
            val d = delivery!!
            val steps = deliveryLifecycleSteps.map { it.first }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.screen),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                if (!actionError.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(if (actionError!!.contains("Not available", ignoreCase = true)) StatusAmberBg else StatusRedBg)
                            .border(1.dp, if (actionError!!.contains("Not available", ignoreCase = true)) StatusAmberBorder else StatusRedBorder, RoundedCornerShape(Radius.xs))
                            .padding(Spacing.md)
                    ) {
                        Text(
                            text = actionError!!,
                            color = if (actionError!!.contains("Not available", ignoreCase = true)) StatusAmber else StatusRed,
                            style = SmartMateType.monoSm
                        )
                    }
                }

                // Header summary: what this delivery is, read before the rail.
                Card(
                    shape = RoundedCornerShape(Radius.md),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                        .testTag("delivery_summary_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadge(
                                status = if (isDeliveryLifecycleComplete(d)) "COMPLETED" else d.status
                            )
                            destinations.firstOrNull { it.id == d.destination_id }
                                ?.route_slot
                                ?.let { slot ->
                                    Text(
                                        text = "SLOT %02d".format(slot),
                                        style = SmartMateType.monoSm,
                                        color = TextSecondary
                                    )
                                }
                        }

                        HorizontalDivider(thickness = 1.dp, color = BorderHairline)

                        SummaryField(
                            label = "SOURCE",
                            value = d.source_name ?: d.source_id ?: "Not recorded"
                        )
                        SummaryField(
                            label = "DESTINATION",
                            value = d.destination_name ?: d.destination_id ?: "Not recorded"
                        )
                        SummaryField(
                            label = "RECIPIENT",
                            value = when {
                                !d.recipient_name.isNullOrBlank() && !d.recipient_email.isNullOrBlank() ->
                                    "${d.recipient_name} (${d.recipient_email})"
                                !d.recipient_name.isNullOrBlank() -> d.recipient_name
                                !d.recipient_email.isNullOrBlank() -> d.recipient_email
                                else -> "Not recorded"
                            }
                        )
                    }
                }

                // Safety notice from the design: motion halts are backend
                // requests and must be visually verified, never assumed.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(StatusAmberBg)
                        .border(1.dp, StatusAmberBorder, RoundedCornerShape(Radius.xs))
                        .padding(Spacing.md)
                        .testTag("delivery_safety_notice")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = StatusAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    currentDeliveryPhase(d) != null -> currentDeliveryPhase(d)!!
                                    isDeliveryLifecycleComplete(d) -> "Delivery finished"
                                    else -> "In progress"
                                },
                                style = SmartMateType.labelMd,
                                color = StatusAmber
                            )
                            Text(
                                text = "If E-stop or cancellation is triggered, rover motion halts are backend-requested and must be visually verified.",
                                style = SmartMateType.bodySm,
                                color = StatusAmber
                            )
                        }
                    }
                }

                // Vertical Stepper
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
                            .padding(Spacing.lg)
                    ) {
                        Text(
                            text = "DELIVERY LIFECYCLE",
                            style = SmartMateType.labelMono,
                            color = TextSecondary,
                            modifier = Modifier.padding(bottom = Spacing.md)
                        )

                        val currentStatus = d.status.uppercase()
                        val currentIndex = deliveryLifecycleIndex(d)
                        // DELIVERED still has the return legs to run, so only a
                        // rover back at the dock shows the whole rail finished.
                        val lifecycleCompleted =
                            isDeliveryLifecycleComplete(d) && currentIndex >= steps.lastIndex
                        val isEmergency = currentStatus == "EMERGENCY_STOP"

                        steps.forEachIndexed { index, stepName ->
                            val isCompleted = !isEmergency && (lifecycleCompleted || currentIndex > index)
                            val isCurrent = !isEmergency && !lifecycleCompleted && currentIndex == index

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isCompleted -> StatusGreenBg
                                                isCurrent -> ActionBlue
                                                else -> PureWhite
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                isCompleted -> StatusGreen
                                                isCurrent -> ActionBlue
                                                else -> OutlineStrong
                                            },
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCompleted) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = StatusGreen,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    } else if (isCurrent) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(PureWhite, CircleShape)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(Spacing.md))

                                Column {
                                    val reachedAt = d.history
                                        .firstOrNull {
                                            it.to.equals(deliveryLifecycleSteps[index].second, true)
                                        }
                                        ?.timestamp
                                    Text(
                                        text = buildString {
                                            append("${index + 1}. ")
                                            append(stepName)
                                            if (reachedAt != null) {
                                                append(" · ")
                                                append(reachedAt.substringAfter('T', reachedAt).take(16))
                                            }
                                        },
                                        style = if (isCurrent) SmartMateType.labelMd else SmartMateType.bodySm,
                                        color = if (isCurrent) TextPrimary else TextSecondary
                                    )
                                }
                            }

                            if (index < steps.size - 1) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 9.dp)
                                        .width(2.dp)
                                        .height(16.dp)
                                        .background(if (isCompleted) StatusGreen else BorderHairline)
                                )
                            }
                        }

                        if (isEmergency) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(StatusRedBg, RoundedCornerShape(Radius.xs))
                                    .padding(Spacing.sm)
                            ) {
                                Text(
                                    text = "Delivery workflow stopped",
                                    style = SmartMateType.labelMd,
                                    color = StatusRed
                                )
                                Text(
                                    text = "This backend delivery state does not confirm a physical emergency stop.",
                                    style = SmartMateType.bodySm,
                                    color = StatusRed
                                )
                            }
                        }
                        if (lifecycleCompleted) {
                            Text(
                                    text = "Delivery reached its destination. Any physical repositioning is handled by an operator.",
                                style = SmartMateType.labelMd,
                                color = StatusGreen
                            )
                        } else if (currentStatus == "IDLE" && !isEmergency) {
                            Text("Delivery not started", style = SmartMateType.bodySm, color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.height(Spacing.sm))
                        Text(
                            text = "Progress is reported by the backend. A successful request does not confirm physical robot movement.",
                            style = SmartMateType.bodySm,
                            color = TextSecondary
                        )
                    }
                }

                // Recipient verification by QR: scan the code on the rover's screen once it has arrived.
                if (showScanner && QrVerification.isAwaitingVerification(d)) {
                    QrScannerDialog(
                        deliveryId = deliveryId,
                        onScanned = { raw -> showScanner = false; verifyQr(raw) },
                        onDismiss = { showScanner = false }
                    )
                }
                if (QrVerification.isAwaitingVerification(d)) {
                    Card(
                        shape = RoundedCornerShape(Radius.md),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        modifier = Modifier.fillMaxWidth().border(1.dp, BorderHairline, RoundedCornerShape(Radius.md)).testTag("qr_verify_card")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Text("VERIFY DELIVERY", style = SmartMateType.labelMono, color = TextSecondary)
                            Text("The rover has arrived. Scan the QR code on its screen to receive your delivery; it then returns to its dock.",
                                style = SmartMateType.bodySm, color = TextSecondary)
                            Button(
                                onClick = {
                                    qrError = null
                                    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                        context, android.Manifest.permission.CAMERA
                                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    if (granted) showScanner = true else cameraPermission.launch(android.Manifest.permission.CAMERA)
                                },
                                enabled = !isExecutingAction,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("scan_qr_button"),
                                shape = RoundedCornerShape(Radius.sm),
                                colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                            ) { Text("Scan QR to Verify", style = SmartMateType.labelLg) }
                            OutlinedTextField(
                                value = qrCode,
                                onValueChange = { qrCode = it.take(64); qrError = null },
                                label = { Text("Or type the code under the QR") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("qr_code_input")
                            )
                            OutlinedButton(
                                onClick = { verifyQr(qrCode) },
                                enabled = !isExecutingAction && qrCode.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("verify_code_button"),
                                shape = RoundedCornerShape(Radius.sm)
                            ) { Text("Verify code", style = SmartMateType.labelLg) }
                            qrError?.let { Text(it, style = SmartMateType.bodySm, color = StatusRed, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        }
                    }
                }

                // Delivery Actions (dispatch, confirm-pickup, cancel)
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
                            .padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Text(
                            text = "DELIVERY ACTIONS",
                            style = SmartMateType.labelMono,
                            color = TextSecondary
                        )

                        val availableActions = DeliveryAction.values().filter {
                            isDeliveryActionVisible(userRole, it) && isDeliveryActionAvailable(d, it)
                        }
                        if (availableActions.isEmpty()) Text(
                            if (isDeliveryLifecycleComplete(d)) "This delivery is complete." else "No action is available at this stage. Progress updates automatically.",
                            style = SmartMateType.bodySm, color = TextSecondary
                        )

                        // One primary action per step. Everything else stays
                        // secondary so the operator cannot act on a step that
                        // is not due yet.
                        val primaryAction = when {
                            availableActions.contains(DeliveryAction.DISPATCH) -> DeliveryAction.DISPATCH
                            availableActions.contains(DeliveryAction.CONFIRM_LOADING) -> DeliveryAction.CONFIRM_LOADING
                            availableActions.contains(DeliveryAction.CONFIRM_PICKUP) -> DeliveryAction.CONFIRM_PICKUP
                            else -> null
                        }

                        availableActions.forEach { action ->
                            val isPrimary = action == primaryAction
                            val label = when (action) {
                                DeliveryAction.DISPATCH -> "Approve & Dispatch"
                                DeliveryAction.CONFIRM_PICKUP -> "Confirm pickup"
                                DeliveryAction.CONFIRM_LOADING -> "Confirm loading"
                                DeliveryAction.CANCEL -> if (DeliveryWorkflow.awaitingApproval(d)) "Reject / cancel booking" else "Cancel delivery"
                            }
                            val hint = when (action) {
                                DeliveryAction.DISPATCH -> "Approves this booking: the rover leaves the dock and visits every stop in order."
                                DeliveryAction.CONFIRM_LOADING -> "Only for deliveries with a separate pickup point: the rover starts the route."
                                DeliveryAction.CONFIRM_PICKUP -> "Step 3 - the recipient already verified the code on the rover."
                                DeliveryAction.CANCEL -> "Stops the mission. It does not confirm the rover stopped."
                            }
                            if (isPrimary) {
                                Button(
                                    onClick = { pendingAction = action },
                                    enabled = !isExecutingAction && fetchError == null,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(
                                        when (action) {
                                            DeliveryAction.DISPATCH -> "dispatch_delivery_button"
                                            DeliveryAction.CONFIRM_PICKUP -> "confirm_pickup_button"
                                            DeliveryAction.CONFIRM_LOADING -> "confirm_loading_button"
                                            DeliveryAction.CANCEL -> "cancel_delivery_button"
                                        }
                                    ),
                                    shape = RoundedCornerShape(Radius.sm),
                                    colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                                ) {
                                    Column(modifier = Modifier.padding(vertical = 2.dp)) {
                                        Text(label, style = SmartMateType.labelLg)
                                        Text(hint, style = SmartMateType.bodySm, color = PureWhite.copy(alpha = 0.85f))
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { pendingAction = action },
                                    enabled = !isExecutingAction && fetchError == null,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(
                                        when (action) {
                                            DeliveryAction.DISPATCH -> "dispatch_delivery_button"
                                            DeliveryAction.CONFIRM_PICKUP -> "confirm_pickup_button"
                                            DeliveryAction.CONFIRM_LOADING -> "confirm_loading_button"
                                            DeliveryAction.CANCEL -> "cancel_delivery_button"
                                        }
                                    ),
                                    shape = RoundedCornerShape(Radius.sm)
                                ) { Text(label, style = SmartMateType.labelLg) }
                            }
                        }
                        if (DeliveryWorkflow.awaitingApproval(d) && !isAdministratorRole(userRole)) {
                            Text(DeliveryWorkflow.AWAITING_APPROVAL_TEXT, style = SmartMateType.labelMd, color = StatusAmber,
                                modifier = Modifier.testTag("awaiting_approval_banner"))
                        }
                        // Admin: the road is blocked or the rover is stuck, so send it home.
                        if (DeliveryWorkflow.canReturnToDock(userRole, d)) {
                            OutlinedButton(
                                onClick = { confirmReturn = true },
                                enabled = !isExecutingAction && fetchError == null,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("return_to_dock_button"),
                                shape = RoundedCornerShape(Radius.sm)
                            ) {
                                Column(modifier = Modifier.padding(vertical = 2.dp)) {
                                    Text("Return to Dock", style = SmartMateType.labelLg)
                                    Text("Abandons this leg and drives the rover home.", style = SmartMateType.bodySm, color = TextSecondary)
                                }
                            }
                        }
                        if (DeliveryWorkflow.canDelete(userRole, null, d) || (d.status.uppercase() in setOf("CANCELLED", "EMERGENCY_STOP") && !isAdministratorRole(userRole))) {
                            OutlinedButton(
                                onClick = { confirmDelete = true },
                                enabled = !isExecutingAction,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete_delivery_button"),
                                shape = RoundedCornerShape(Radius.sm)
                            ) { Text("Delete", color = StatusRed) }
                        }
                        if (isExecutingAction) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        fetchError?.let { Text("Updates unavailable: $it. Retrying automatically.", style = SmartMateType.bodySm, color = StatusRed, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }

                    }
                }

                // Recipient verification: how the hand-over is proven.
                if (!isDeliveryLifecycleComplete(d)) {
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
                                .padding(Spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Text(
                                text = "RECIPIENT VERIFICATION",
                                style = SmartMateType.labelMono,
                                color = TextSecondary
                            )
                            Text(
                                text = "Upon arrival at ${d.destination_name ?: "the destination"}, the recipient enters the 4-digit code shown on the rover display to confirm receipt in the app.",
                                style = SmartMateType.bodyMd,
                                color = TextPrimary
                            )
                        }
                    }
                }

                // The design's audit trail: one row per recorded transition,
                // the event name, the actor and the time.
                Card(
                    shape = RoundedCornerShape(Radius.md),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                        .testTag("delivery_audit_trail")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "AUDIT TRAIL",
                            style = SmartMateType.labelMono,
                            color = TextSecondary,
                            modifier = Modifier.padding(start = Spacing.screen, top = Spacing.md, end = Spacing.screen)
                        )
                        if (d.history.isEmpty()) {
                            Text(
                                text = "No transitions recorded.",
                                style = SmartMateType.bodySm,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm)
                            )
                        } else {
                            d.history.reversed().forEach { transition ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.screen, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = transitionEventName(transition),
                                        style = SmartMateType.labelMd,
                                        color = TextPrimary
                                    )
                                    val details = listOfNotNull(
                                        transition.timestamp?.let { formatAuditTime(it) },
                                        transition.actor_id?.let { "($it)" }
                                    )
                                    if (details.isNotEmpty()) {
                                        Text(
                                            details.joinToString(" "),
                                            style = SmartMateType.bodySm,
                                            color = TextSecondary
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

/** One label-over-value pair in the delivery summary card. */
@Composable
private fun SummaryField(
    label: String,
    value: String,
    isMono: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = label,
            style = SmartMateType.labelMono,
            color = TextSecondary
        )
        Text(
            text = value,
            style = if (isMono) SmartMateType.monoSm else SmartMateType.labelLg,
            color = TextPrimary
        )
    }
}

/** The design's audit-trail event name for one recorded transition. */
private fun transitionEventName(transition: DeliveryHistoryItem): String = when (transition.to?.uppercase()) {
    "IDLE" -> "BOOKED"
    "GO_TO_SOURCE" -> "DISPATCHED"
    "AT_SOURCE" -> "LOADING_CONFIRMED"
    "GO_TO_DESTINATION" -> "EN_ROUTE"
    "ARRIVED" -> "ARRIVED_PICKUP"
    "DELIVERED" -> "DELIVERED"
    "RETURN_HOME" -> "RETURNING_HOME"
    "HOME" -> "HOME"
    "CANCELLED" -> "CANCELLED"
    "EMERGENCY_STOP" -> "E-STOP_REQUESTED"
    else -> transition.to ?: transition.from ?: "EVENT"
}

/** "09:24:03" from the backend's timestamp. */
private fun formatAuditTime(raw: String): String {
    val time = raw.substringAfter('T', "").takeIf { it.isNotBlank() }
    return (time ?: raw).take(8).ifBlank { raw }
}

/**
 * The notice headline for the safety banner, derived only from the status the
 * backend reports. Null when the delivery is finished and no notice applies.
 */private fun currentDeliveryPhase(d: Delivery): String? = when (d.status.uppercase()) {
    "IDLE" -> "Awaiting dispatch"
    "GO_TO_SOURCE" -> "Rover heading to pickup"
    "AT_SOURCE" -> "Awaiting loading confirmation"
    "GO_TO_DESTINATION" -> "Rover en route to destination"
    "ARRIVED" -> "Awaiting recipient verification"
    "DELIVERED", "RETURN_HOME" -> "Delivery in progress"
    "HOME" -> null
    "EMERGENCY_STOP" -> "E-stop requested"
    "CANCELLED" -> "Cancellation requested"
    else -> null
}
