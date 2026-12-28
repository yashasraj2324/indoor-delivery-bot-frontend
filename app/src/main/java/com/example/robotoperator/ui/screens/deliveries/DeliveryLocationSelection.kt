package com.example.robotoperator.ui.screens.deliveries

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.model.DeliveryDefaults
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.robot.StopRules
import com.example.ui.theme.SmartMateType

@Composable
internal fun DeliveryLocationSelection(
    locations: List<Destination>,
    sourceId: String?,
    destinationId: String?,
    enabled: Boolean,
    onSourceSelected: (String) -> Unit,
    onDestinationSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    // Whether the rover firmware can stop at a mid-route marker (GET /robot/capabilities).
    multiStop: Boolean = false
) {
    // Map rovers: the rover always starts at its dock, so only the destination is chosen (dock excluded).
    val dock = DeliveryDefaults.dock(locations)
    if (locations.none { it.route_slot != null }) {
        val choices = DeliveryDefaults.destinationChoices(locations)
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                (dock?.let { DeliveryDefaults.summary(it, choices.firstOrNull { c -> c.id == destinationId }) })
                    ?: "No dock is saved on this rover yet. Ask an admin to sync destinations from the rover.",
                modifier = Modifier.testTag("delivery_summary")
            )
            Text("Destination")
            if (choices.isEmpty()) Text("No destinations are saved on this rover yet.", style = SmartMateType.bodySm)
            LazyColumn(Modifier.heightIn(max = 220.dp).testTag("destination_locations")) {
                items(choices, key = { it.id }) { location ->
                    TextButton(
                        enabled = enabled && dock != null,
                        onClick = { dock?.let { onSourceSelected(it.id) }; onDestinationSelected(location.id) },
                        modifier = Modifier.fillMaxWidth().testTag("destination_${location.id}")
                    ) { Text((if (location.id == destinationId) "Selected: " else "") + location.name) }
                }
            }
        }
        return
    }
    val source = locations.firstOrNull { it.id == sourceId }
    // A rover route destination carries its own pickup and drop-off timing, so
    // no separate source is required. Map-backed destinations still need one.
    val hasRouteDestination = locations.any { it.route_slot != null }
    val destinationCandidates = locations.filter { candidate ->
        when {
            candidate.id == source?.id -> false
            source == null -> candidate.route_slot != null
            else -> candidate.robot_id == source.robot_id &&
                (candidate.route_slot != null || candidate.map_id == source.map_id)
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (hasRouteDestination) "Pickup / Source (optional for rover routes)" else "Pickup / Source")
        LazyColumn(Modifier.heightIn(max = 140.dp).testTag("source_locations")) {
            items(locations.filter { it.route_slot == null }, key = { it.id }) { location ->
                TextButton(
                    enabled = enabled,
                    onClick = { onSourceSelected(location.id) },
                    modifier = Modifier.fillMaxWidth().testTag("source_${location.id}")
                ) { Text((if (location.id == sourceId) "Selected: " else "") + location.name) }
            }
        }
        Text("Destination")
        LazyColumn(Modifier.heightIn(max = 140.dp).testTag("destination_locations")) {
            items(destinationCandidates, key = { it.id }) { location ->
                val blocked = StopRules.blockedReason(location, multiStop)
                Column(Modifier.fillMaxWidth()) {
                    TextButton(
                        enabled = enabled && blocked == null,
                        onClick = { onDestinationSelected(location.id) },
                        modifier = Modifier.fillMaxWidth().testTag("destination_${location.id}")
                    ) {
                        val line = StopRules.stopLine(location)
                        Text(
                            (if (location.id == destinationId) "Selected: " else "") + location.name +
                                (if (line != null) "  ($line)" else "")
                        )
                    }
                    if (blocked != null) {
                        Text(
                            blocked,
                            style = SmartMateType.bodySm,
                            modifier = Modifier.testTag("destination_blocked_${location.id}")
                        )
                    }
                }
            }
        }
    }
}
