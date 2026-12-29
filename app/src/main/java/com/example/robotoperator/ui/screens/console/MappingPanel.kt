package com.example.robotoperator.ui.screens.console

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.ClearMappingBody
import com.example.robotoperator.data.model.MappingCommandResponse
import com.example.robotoperator.data.model.MapsResponse
import com.example.robotoperator.data.model.SelectMapBody
import com.example.robotoperator.data.model.MappingRules
import com.example.robotoperator.data.robot.RouteMapState
import com.example.robotoperator.ui.components.RouteMapController
import com.example.robotoperator.data.model.StartMappingBody
import com.example.robotoperator.data.model.StopMappingBody
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Admin Mode 1 route recording for a ROS 2 rover, entirely through the FastAPI backend.
 * Every button shows the robot's real command_result (success or the exact failure text); there is no
 * silent failure and no SMART-MATE Wi-Fi requirement. Only ever composed for administrators.
 */
@Composable
fun MappingPanel(apiClient: ApiClient, map: RouteMapController, onDestinationsChanged: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val robotId = map.robotId
    val noRos2 = map.noRos2
    val status = map.status
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var destName by remember { mutableStateOf("") }
    var clearFirst by remember { mutableStateOf(false) }
    var activateNav by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var maps by remember { mutableStateOf<MapsResponse?>(null) }
    var chosenMap by remember { mutableStateOf<String?>(null) }      // a map being created or picked; null = follow the rover
    var newMapName by remember { mutableStateOf("") }
    var pendingSelect by remember { mutableStateOf<String?>(null) }
    val workingMap = MappingRules.workingMap(chosenMap, status, maps)
    suspend fun loadMaps() {
        val id = robotId ?: return
        try { maps = apiClient.getService().getMaps(id) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
    LaunchedEffect(robotId) { while (isActive) { loadMaps(); delay(5000) } }

    fun call(action: String, block: suspend (String) -> MappingCommandResponse) {
        val id = robotId ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                val r = block(id)
                message = MappingRules.summarize(action, r)
                isError = false
                if (action.startsWith("Record")) map.recordedNow(r.destination)
                map.refresh()
                loadMaps()
                onDestinationsChanged()
            } catch (e: CancellationException) { throw e
            } catch (t: Exception) {
                message = "$action failed: ${ApiErrorParser.parse(t).message}"
                isError = true
            } finally { busy = false }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear the map?") },
            text = { Text("This deletes the recorded route on the rover and removes its saved destinations from the booking list.") },
            confirmButton = { TextButton(onClick = {
                confirmClear = false
                call("Clear map") { apiClient.getService().clearMapping(it, ClearMappingBody(map_name = workingMap)).also { map.clearNow() } }
            }) { Text("Clear map", color = StatusRed) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Back") } }
        )
    }

    pendingSelect?.let { name ->
        AlertDialog(
            onDismissRequest = { pendingSelect = null },
            title = { Text("Use map $name?") },
            text = { Text("Deliveries will run on this map and its rooms become the booking list. The rover restarts delivery mode on it. Not possible while a delivery is running.") },
            confirmButton = { TextButton(onClick = {
                pendingSelect = null
                call("Use map $name") { apiClient.getService().selectMap(it, SelectMapBody(name)).also { chosenMap = null } }
            }) { Text("Use map") } },
            dismissButton = { TextButton(onClick = { pendingSelect = null }) { Text("Back") } }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.md)).background(PureWhite)
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md)).padding(Spacing.lg).testTag("mapping_panel"),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text("MODE 1 - RECORD ROUTE", style = SmartMateType.labelMono, color = TextSecondary)
        if (noRos2) {
            Text("No ROS 2 rover is assigned to this account.", style = SmartMateType.bodySm, color = TextSecondary)
            return@Column
        }
        // ---- several maps: pick the one deliveries run on, or create a new one to record
        Text("MAPS", style = SmartMateType.labelMono, color = TextSecondary)
        val saved = maps?.maps.orEmpty()
        if (saved.isEmpty()) Text("No saved maps yet. Create one below.", style = SmartMateType.bodySm, color = TextSecondary)
        saved.forEach { m ->
            Row(Modifier.fillMaxWidth().testTag("map_row_${m.name}"), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(MappingRules.mapLine(m), style = SmartMateType.bodySm,
                    color = if (m.name == workingMap) TextPrimary else TextSecondary, modifier = Modifier.weight(1f))
                if (!m.active) OutlinedButton(
                    onClick = { pendingSelect = m.name }, enabled = !busy && status?.connected == true,
                    shape = RoundedCornerShape(Radius.sm), modifier = Modifier.testTag("map_use_${m.name}")
                ) { Text("Use") }
            }
        }
        Text("Working on: $workingMap", style = SmartMateType.monoSm, color = TextSecondary, modifier = Modifier.testTag("working_map"))
        OutlinedTextField(
            value = newMapName, onValueChange = { newMapName = it.take(40) }, singleLine = true,
            label = { Text("New map name") }, modifier = Modifier.fillMaxWidth().testTag("new_map_name")
        )
        val newMapError = if (newMapName.isBlank()) null else MappingRules.newMapError(newMapName, saved)
        newMapError?.let { Text(it, style = SmartMateType.bodySm, color = StatusRed) }
        OutlinedButton(
            onClick = {
                val clean = MappingRules.cleanMapName(newMapName) ?: return@OutlinedButton
                chosenMap = clean; newMapName = ""
                call("Start Mode 1 on $clean") { apiClient.getService().startMapping(it, StartMappingBody(map_name = clean)) .also { map.clearNow() } }
            },
            enabled = status?.connected == true && !busy && newMapName.isNotBlank() && newMapError == null,
            shape = RoundedCornerShape(Radius.sm), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("map_create")
        ) { Text("Create map & start recording", style = SmartMateType.labelLg) }
        val live = status?.mapping
        val recording = MappingRules.isRecording(live)
        Text(
            when {
                robotId == null -> "Looking for the rover..."
                status?.connected != true -> "Rover is not connected to the backend."
                recording -> "Recording: ${live?.waypoints ?: 0} waypoints, ${live?.edges ?: 0} edges"
                else -> "Connected. Mode 1 is not running."
            },
            style = SmartMateType.bodySm, color = if (status?.connected == true) TextPrimary else StatusAmber,
            modifier = Modifier.testTag("mapping_status")
        )
        val ready = robotId != null && status?.connected == true && !busy
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Switch(checked = clearFirst, onCheckedChange = { clearFirst = it })
            Text("Clear the old map first", style = SmartMateType.bodySm)
        }
        Button(
            onClick = { call("Start Mode 1") { apiClient.getService().startMapping(it, StartMappingBody(map_name = workingMap, clear = clearFirst)).also { if (clearFirst) map.clearNow() } } },
            enabled = ready, shape = RoundedCornerShape(Radius.sm),
            colors = ButtonDefaults.buttonColors(containerColor = ActionBlue),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mapping_start")
        ) { Text("Start Mode 1 Recording", style = SmartMateType.labelLg) }
        Text("Drive the rover with the pad above, then record the dock and each destination.",
            style = SmartMateType.bodySm, color = TextSecondary)
        OutlinedButton(
            onClick = { call("Record dock") { id ->
                val body = MappingRules.recordBody(destName, asDock = true, mapName = workingMap)!!
                apiClient.getService().recordMapping(id, body)
            } },
            enabled = ready && recording, shape = RoundedCornerShape(Radius.sm),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mapping_record_dock")
        ) { Text("Record Dock", style = SmartMateType.labelLg) }
        OutlinedTextField(
            value = destName, onValueChange = { destName = it.take(64) }, singleLine = true,
            label = { Text("Destination name") }, modifier = Modifier.fillMaxWidth().testTag("mapping_dest_name")
        )
        OutlinedButton(
            onClick = { MappingRules.recordBody(destName, asDock = false, mapName = workingMap)?.let { body ->
                call("Record destination") { id -> apiClient.getService().recordMapping(id, body).also { destName = "" } }
            } },
            enabled = ready && recording && MappingRules.cleanName(destName) != null, shape = RoundedCornerShape(Radius.sm),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mapping_record_destination")
        ) { Text("Record Destination", style = SmartMateType.labelLg) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Switch(checked = activateNav, onCheckedChange = { activateNav = it })
            Text("Ready delivery mode (Mode 2) after saving", style = SmartMateType.bodySm)
        }
        Button(
            onClick = { call("Save / stop Mode 1") { apiClient.getService().stopMapping(it, StopMappingBody(activate_navigation = activateNav, map_name = workingMap)) } },
            enabled = ready, shape = RoundedCornerShape(Radius.sm),
            colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mapping_stop")
        ) { Text("Save / Stop Mode 1", style = SmartMateType.labelLg) }
        OutlinedButton(
            onClick = { call("Reset pose to dock") { apiClient.getService().resetMappingPose(it, ClearMappingBody(map_name = workingMap)) } },
            enabled = ready, shape = RoundedCornerShape(Radius.sm),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mapping_reset_pose")
        ) { Text("Reset pose to dock (rover must be on the dock)", style = SmartMateType.labelLg) }
        OutlinedButton(
            onClick = { call("Sync destinations") { id ->
                val r = apiClient.getService().syncMappingDestinations(id, ClearMappingBody(map_name = workingMap))
                MappingCommandResponse(status = r.status, detail = "booking list now matches the rover map", destinations = r.destinations)
            } },
            enabled = ready, shape = RoundedCornerShape(Radius.sm),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mapping_sync")
        ) { Text("Sync destinations from rover", style = SmartMateType.labelLg) }
        OutlinedButton(
            onClick = { confirmClear = true }, enabled = ready, shape = RoundedCornerShape(Radius.sm),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mapping_clear")
        ) { Text("Clear Map", style = SmartMateType.labelLg, color = StatusRed) }
        message?.let {
            Text(it, style = SmartMateType.bodySm, color = if (isError) StatusRed else StatusGreen,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("mapping_message"))
        }
        val dests = status?.destinations.orEmpty()
        Text(
            if (dests.isEmpty()) "No saved destinations yet." else "Saved destinations: " + dests.joinToString { (if (it.is_home) "Dock" else it.name) },
            style = SmartMateType.bodySm, color = TextSecondary
        )
    }
}
