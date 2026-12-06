package com.example.robotoperator.ui.screens.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.SystemEvent
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventsScreen(
    apiClient: ApiClient,
    onNavigateBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var events by remember { mutableStateOf<List<SystemEvent>>(emptyList()) }
    var totalCount by remember { mutableStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedSeverityFilter by rememberSaveable { mutableStateOf("ALL") }
    var search by rememberSaveable { mutableStateOf("") }

    var page by remember { mutableStateOf(1) }
    var requestVersion by remember { mutableStateOf(0) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    // The design names the actor by email; the account list resolves it.
    var actors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(Unit) {
        try {
            actors = apiClient.getService().getUsers().associate { it.id to it.email }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            actors = emptyMap()
        }
    }

    fun loadEvents(append: Boolean = false) {
        if (append && isLoading) return
        val version = ++requestVersion
        loadJob?.cancel()
        val requestedPage = if (append) page + 1 else 1
        val severity = selectedSeverityFilter.takeUnless { it == "ALL" }
        isLoading = true
        errorMessage = null
        loadJob = coroutineScope.launch {
            try {
                val resp = apiClient.getService().getEvents(severity = severity, page = requestedPage, pageSize = 50)
                if (version != requestVersion) return@launch
                events = if (append) (events + resp.items).distinctBy { it.id } else resp.items
                totalCount = resp.total
                page = requestedPage
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = ApiErrorParser.parseErrorMessage(e)
            } finally { if (version == requestVersion) isLoading = false }
        }
    }

    LaunchedEffect(selectedSeverityFilter) {
        events = emptyList()
        totalCount = 0
        page = 1
        loadEvents()
    }

    val filteredEvents = events.filter { event ->
        search.isBlank() ||
            event.type.contains(search, true) ||
            event.severity.contains(search, true) ||
            event.user_id.orEmpty().contains(search, true) ||
            event.robot_id.orEmpty().contains(search, true) ||
            eventSummary(event).contains(search, true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "SYSTEM EVENTS",
                        style = SmartMateType.headlineSm,
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("events_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { loadEvents() },
                        enabled = !isLoading,
                        modifier = Modifier.testTag("events_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh events"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PureWhite
                )
            )
        },
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search and severity filter from the design.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PureWhite)
                    .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search event type, actor, or detail", style = SmartMateType.bodySm) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(Radius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("events_search")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    listOf("ALL", "INFO", "WARN", "ERROR").forEach { severity ->
                        FilterChip(
                            selected = selectedSeverityFilter == severity,
                            onClick = { selectedSeverityFilter = severity },
                            label = { Text(severity, style = SmartMateType.labelMono) },
                            shape = RoundedCornerShape(Radius.xs),
                            modifier = Modifier.testTag("severity_filter_$severity")
                        )
                    }
                }
            }

            HorizontalDivider(color = BorderHairline, thickness = 1.dp)
            if (isLoading && events.isNotEmpty()) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (events.isNotEmpty()) Text("${events.size} of $totalCount events", modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm), style = SmartMateType.bodySm, color = TextSecondary)
            if (errorMessage != null && events.isNotEmpty()) {
                Text(errorMessage!!, color = StatusRed, style = SmartMateType.bodySm, modifier = Modifier.padding(horizontal = Spacing.screen))
                TextButton(enabled = !isLoading, onClick = { loadEvents() }) { Text("Retry refresh") }
            }

            if (isLoading && events.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ActionBlue)
                }
            } else if (errorMessage != null && events.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = errorMessage ?: "Failed to load events",
                            color = StatusRed,
                            style = SmartMateType.bodyMd
                        )
                        Button(
                            onClick = { loadEvents() },
                            colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                        ) {
                            Text("Retry")
                        }
                    }
                }
            } else if (filteredEvents.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (events.isEmpty()) "No system events logged" else "No events matching '$selectedSeverityFilter'",
                        color = TextSecondary,
                        style = SmartMateType.bodyMd
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("events_list"),
                    contentPadding = PaddingValues(Spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    items(filteredEvents, key = { it.id }) { item ->
                        EventItemCard(item, actors[item.user_id])
                    }
                    if (events.size < totalCount) item {
                        OutlinedButton(onClick = { loadEvents(append = true) }, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isLoading) "Loading…" else "Load older events")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventItemCard(event: SystemEvent, actorEmail: String? = null) {
    val borderColor = when (event.severity.uppercase()) {
        "CRITICAL", "ERROR" -> StatusRedBorder
        "WARN", "WARNING" -> StatusAmberBorder
        else -> BorderHairline
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(PureWhite, RoundedCornerShape(Radius.md))
            .border(1.dp, borderColor, RoundedCornerShape(Radius.md))
            .padding(Spacing.md)
            .testTag("event_item_${event.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = event.type.ifBlank { "SYSTEM_EVENT" },
                    style = SmartMateType.monoSm,
                    color = TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = eventTime(event.created_at),
                    style = SmartMateType.monoSm,
                    color = TextSecondary
                )
            }

            Text(
                text = eventSummary(event, actorEmail),
                style = SmartMateType.bodySm,
                color = TextSecondary
            )
        }
    }
}

/** "09:24:11" from the backend's ISO timestamp. */
private fun eventTime(raw: String?): String {
    if (raw.isNullOrBlank()) return "--:--:--"
    val time = raw.substringAfter('T', "").takeIf { it.isNotBlank() }
    return (time ?: raw).take(8)
}

/**
 * One plain line for an event: who did it, to which rover, and the reason the
 * backend recorded. Nothing is invented when the payload has no detail.
 */
private fun eventSummary(event: SystemEvent, actorEmail: String? = null): String {
    val parts = mutableListOf<String>()
    val actor = event.user_id?.takeIf { it.isNotBlank() }
    if (actor != null) {
        parts += if (actorEmail.isNullOrBlank()) "Actor: $actor" else "Actor: $actorEmail"
    }
    event.robot_id?.takeIf { it.isNotBlank() }?.let { parts += "Robot ${it.take(8)}" }
    listOf("reason", "detail", "message", "note", "description").forEach { key ->
        val value = event.payload_json[key] as? String
        if (!value.isNullOrBlank()) {
            parts += value
            return@forEach
        }
    }
    if (parts.isEmpty()) parts += "Recorded by the backend"
    return parts.joinToString(" · ")
}
