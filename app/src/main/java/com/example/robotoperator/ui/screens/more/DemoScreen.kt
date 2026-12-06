package com.example.robotoperator.ui.screens.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.Delivery
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.RobotStatus
import com.example.robotoperator.data.model.SystemEvent
import com.example.robotoperator.data.model.User
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** One row of the checklist: a real check, its result, and how to open it. */
private data class DemoCheck(
    val title: String,
    val detail: String,
    val verified: Boolean,
    val target: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoScreen(
    apiClient: ApiClient,
    onNavigateBack: () -> Unit,
    // The design's "Open" links go to the screen that proves each check.
    onNavigateTo: (String) -> Unit = {}
) {
    var robot by remember { mutableStateOf<RobotStatus?>(null) }
    var destinations by remember { mutableStateOf<List<Destination>>(emptyList()) }
    var deliveries by remember { mutableStateOf<List<Delivery>>(emptyList()) }
    var events by remember { mutableStateOf<SystemEvent?>(null) }
    var account by remember { mutableStateOf<User?>(null) }
    var health by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("Loading live demo data…") }
    val scope = rememberCoroutineScope()

    fun refresh() = scope.launch {
        try {
            val service = apiClient.getService()
            health = runCatching { service.checkHealth() }.getOrNull()?.status
            account = runCatching { service.getMe() }.getOrNull()
            robot = runCatching { service.getRobotStatus() }.getOrNull()
            destinations = runCatching { service.getDestinations() }.getOrDefault(emptyList())
            deliveries = runCatching { service.getDeliveries() }.getOrDefault(emptyList())
            events = runCatching { service.getEvents(page = 1, pageSize = 1) }.getOrNull()?.items?.firstOrNull()
            message = "Live data loaded from the configured backend."
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { message = ApiErrorParser.parse(e).message }
    }
    LaunchedEffect(Unit) { refresh() }

    val routeSlots = destinations.count { it.route_slot != null }
    val hasOtpReceipt = deliveries.any { it.verification_method == "rover_otp" }
    val estopSeen = robot?.safety_state.equals("EMERGENCY_STOP", ignoreCase = true)

    val checks = listOf(
        DemoCheck(
            "1. Backend health",
            health?.let { "200 OK · $it" } ?: "Not reachable",
            health == "ok",
            "settings"
        ),
        DemoCheck(
            "2. Role-based login",
            account?.let { "${it.role} · ${it.email}" } ?: "No session",
            account != null,
            "more"
        ),
        DemoCheck(
            "3. Registered robot",
            robot?.let { "${it.name.ifBlank { it.id.take(8) }} · ${it.status}" } ?: "No robot registered",
            robot != null,
            "dashboard"
        ),
        DemoCheck(
            "4. Route sync",
            if (routeSlots > 0) "$routeSlots slots synced" else "No slots synced",
            routeSlots > 0,
            "destinations"
        ),
        DemoCheck(
            "5. Audit log",
            if (events != null) "Events recorded" else "No events yet",
            events != null,
            "events"
        ),
        DemoCheck(
            "6. Delivery lifecycle",
            if (deliveries.isEmpty()) "No deliveries yet" else "${deliveries.size} deliveries on record",
            deliveries.isNotEmpty(),
            "deliveries"
        ),
        DemoCheck(
            "7. Recipient code",
            if (hasOtpReceipt) "Receipt confirmed on the rover" else "Pending arrival",
            hasOtpReceipt,
            "deliveries"
        ),
        DemoCheck(
            "8. E-stop request",
            if (estopSeen) "Backend reports E-stop" else "Not tested this session",
            estopSeen,
            "console"
        )
    )
    val verifiedCount = checks.count { it.verified }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("VIVA DEMO CHECKLIST", style = SmartMateType.headlineSm, color = TextPrimary) },
            navigationIcon = { IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("demo_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PureWhite)
        )
    }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(Spacing.screen)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            // Progress card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PureWhite, RoundedCornerShape(Radius.md))
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text("VERIFICATION PROGRESS", style = SmartMateType.labelMono, color = TextSecondary)
                Text(
                    text = "%d / %d VERIFIED".format(verifiedCount, checks.size),
                    style = SmartMateType.titleMono,
                    color = if (verifiedCount == checks.size) StatusGreen else StatusAmber
                )
                Text(message, style = SmartMateType.bodySm, color = TextSecondary)
            }

            val verified = checks.filter { it.verified }
            val pending = checks.filterNot { it.verified }

            if (verified.isNotEmpty()) {
                ChecklistSection("VERIFIED (${verified.size})", verified, onNavigateTo)
            }
            if (pending.isNotEmpty()) {
                ChecklistSection("NOT VERIFIED (${pending.size})", pending, onNavigateTo)
            }

            Text(
                "Dispatch requires a real robot gateway. This page never invents telemetry or robot state.",
                style = SmartMateType.bodySm,
                color = StatusAmber
            )

            Button(
                onClick = { refresh() },
                shape = RoundedCornerShape(Radius.sm),
                colors = ButtonDefaults.buttonColors(containerColor = ActionBlue),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("demo_refresh")
            ) { Text("Refresh live data", style = SmartMateType.labelLg) }
        }
    }
}

@Composable
private fun ChecklistSection(title: String, checks: List<DemoCheck>, onOpen: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PureWhite, RoundedCornerShape(Radius.md))
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md)),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Text(
            text = title,
            style = SmartMateType.labelMono,
            color = TextSecondary,
            modifier = Modifier.padding(Spacing.lg)
        )
        checks.forEachIndexed { index, check ->
            if (index > 0) HorizontalDivider(color = BorderHairline, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(check.title, style = SmartMateType.labelMd, color = TextPrimary)
                    Text(
                        check.detail,
                        style = SmartMateType.monoSm,
                        color = if (check.verified) TextSecondary else StatusAmber
                    )
                }
                // The design's link opens the screen that proves the check.
                Text(
                    text = if (check.verified) "Open" else "Verify",
                    style = SmartMateType.labelMd,
                    color = ActionBlue,
                    modifier = Modifier
                        .clickable { onOpen(check.target) }
                        .testTag("demo_check_${check.target}")
                )
            }
        }
    }
}
