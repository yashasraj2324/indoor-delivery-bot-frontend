package com.example.robotoperator.ui.screens.console

import com.example.ui.theme.Radius
import com.example.ui.theme.SmartMateType
import com.example.ui.theme.Spacing
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.SourceCodeProFamily

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.data.robot.RoverActions
import com.example.robotoperator.data.robot.RoverFirmwareMap
import com.example.robotoperator.data.robot.RoverFirmwareStatus
import com.example.robotoperator.data.robot.RoverPanelsController
import com.example.robotoperator.data.robot.RoverPanelsState
import com.example.robotoperator.data.robot.StopRules
import com.example.ui.theme.ActionBlue
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class PendingCommand(val name: String, val question: String, val params: List<Pair<String, String>>)

/**
 * Routes, receiver code, camera and event log of the rover console.
 *
 * These talk to the rover directly from the phone (it has to be on the SMART-MATE Wi-Fi) because the
 * backend has no endpoints for them. Manual drive and emergency stop stay on the backend.
 */
@Composable
fun RoverControlPanels(
    state: RoverPanelsState,
    controller: RoverPanelsController,
    settingsStore: ServerSettingsStore,
    apiClient: ApiClient,
    modifier: Modifier = Modifier,
    // Called after the rover accepted "save", so the backend can pick up the new route and its stops.
    onRouteSaved: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val status = state.status
    var markersPassed by remember { mutableStateOf<List<Int>>(emptyList()) }
    val recording = status?.state == "RECORDING"
    LaunchedEffect(recording, status?.q?.room) {
        markersPassed = if (recording) StopRules.notePassedRoom(markersPassed, status?.q?.room ?: -1) else emptyList()
    }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingCommand?>(null) }
    var routeName by remember { mutableStateOf("") }
    var mapSlot by remember { mutableStateOf<Int?>(null) }
    var cameraOn by remember { mutableStateOf(false) }

    fun run(name: String, params: List<Pair<String, String>> = emptyList()) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val reply = controller.perform(name, *params.toTypedArray())
                message = reply.msg.ifBlank { if (reply.ok) "Done" else "The rover refused" }
                messageIsError = !reply.ok
                if (reply.ok && name == "save") onRouteSaved()
            } finally {
                busy = false
            }
        }
    }

    /** Commands that move the rover or delete a route ask first. */
    fun request(name: String, routeLabel: String? = null, params: List<Pair<String, String>> = emptyList()) {
        val question = RoverActions.confirmation(name, routeLabel)
        if (question != null) pending = PendingCommand(name, question, params) else run(name, params)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        PanelCard("DIRECT ROVER CONTROLS") {
            Text(
                text = "These controls talk to the rover directly, so the phone must be on the SMART-MATE Wi-Fi. " +
                    "They are not in the backend audit log. Manual drive and emergency stop above still go through the backend.",
                style = SmartMateType.bodySm,
                color = TextSecondary
            )
            if (settingsStore.roverIp != ServerSettingsStore.DEFAULT_ROVER_IP) {
                Text(
                    text = "Android only allows plain HTTP to ${ServerSettingsStore.DEFAULT_ROVER_IP}. " +
                        "Another rover address will be blocked.",
                    style = SmartMateType.bodySm,
                    color = StatusAmber
                )
            }
            Text(
                text = when {
                    status == null && !state.reachable -> "Looking for the rover…"
                    !state.reachable -> "Rover not reachable from this phone"
                    else -> "Rover reachable · state ${status?.state ?: "?"}"
                },
                style = SmartMateType.monoSm,
                color = if (state.reachable) StatusGreen else StatusRed,
                modifier = Modifier.testTag("rover_direct_state")
            )
            message?.let {
                Text(
                    it,
                    style = SmartMateType.monoSm,
                    color = if (messageIsError) StatusRed else StatusGreen,
                    modifier = Modifier.testTag("rover_direct_message")
                )
            }
            // The design groups the rover's own commands under one card.
            val c = if (status != null) RoverActions.controlsFor(status) else null
            val directEnabled = state.reachable && !busy && status != null
            val selectedRoute = status?.dests?.firstOrNull { it.i == status.dest }?.n
            Button(
                onClick = { request("record", null, emptyList()) },
                enabled = directEnabled && c?.record == true,
                shape = RoundedCornerShape(Radius.md),
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("route_record")
            ) { Text("Record", style = SmartMateType.labelLg) }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                CommandButton("Pause", "route_pause", directEnabled && c?.pause == true, Modifier.weight(1f)) { request("pause", null, emptyList()) }
                CommandButton("Resume", "route_resume", directEnabled && c?.resume == true, Modifier.weight(1f)) { request("resume", null, emptyList()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                CommandButton("Replay", "route_replay", directEnabled && c?.replay == true, Modifier.weight(1f)) {
                    request("replay", selectedRoute, emptyList())
                }
                CommandButton("Return home", "route_return", directEnabled && c?.returnHome == true, Modifier.weight(1f)) { request("return", null, emptyList()) }
                CommandButton("Stop", "route_stop", directEnabled && c?.stop == true, Modifier.weight(1f)) { request("cancel", null, emptyList()) }
            }
        }

        // The design shows every panel on the console screen. They stay
        // visible when the rover is unreachable; their controls are disabled.
        RoutesCard(
            status = status,
            reachable = state.reachable,
            busy = busy,
            routeName = routeName,
            onRouteName = { routeName = RoverActions.cleanRouteName(it) },
            onCommand = ::request,
            onSave = {
                run("save", if (routeName.isBlank()) emptyList() else listOf("dest" to routeName.trim()))
                routeName = ""
            },
            onShowMap = { mapSlot = it },
            markersPassed = markersPassed
        )
        ReceiverCodeCard(status)
        CameraCard(
            status = status,
            frame = state.frame,
            on = cameraOn,
            onToggle = {
                cameraOn = it
                controller.setCameraEnabled(it)
            },
            apiClient = apiClient
        )
        EventLogCard(status)
    }

    pending?.let { p ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Are you sure?") },
            text = { Text(p.question) },
            confirmButton = {
                TextButton(
                    onClick = { pending = null; run(p.name, p.params) },
                    modifier = Modifier.testTag("rover_confirm_yes")
                ) { Text(if (p.name in RoverActions.DESTRUCTIVE) "Delete" else "Go", color = StatusRed) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
        )
    }

    mapSlot?.let { slot -> RouteMapDialog(controller, slot) { mapSlot = null } }
}

// ------------------------------------------------------------------------------------------ routes
@Composable
private fun RoutesCard(
    status: RoverFirmwareStatus?,
    reachable: Boolean,
    busy: Boolean,
    routeName: String,
    onRouteName: (String) -> Unit,
    onCommand: (String, String?, List<Pair<String, String>>) -> Unit,
    onSave: () -> Unit,
    onShowMap: (Int) -> Unit,
    markersPassed: List<Int> = emptyList()
) {
    val c = status?.let { RoverActions.controlsFor(it) }
    val enabled = reachable && !busy && status != null
    val selected = status?.dests?.firstOrNull { it.i == status.dest }?.n
    // The design shows the route slots as a pick row next to the name field.
    var selectedSlot by remember { mutableStateOf<Int?>(null) }

    PanelCard("SAVE RECORDED ROUTE") {
        if (status == null) {
            Text("The rover has not reported yet.", style = SmartMateType.bodySm, color = TextSecondary)
        }
        RoverActions.blockedReason(status)?.let { Text(it, style = SmartMateType.bodySm, color = StatusAmber) }
        if (status != null && status.state == "RECORDING") {
            Text("Recording - drive the route with the pad above, then give it a name and Save.", style = SmartMateType.bodySm, color = StatusRed)
            Text(
                text = if (markersPassed.isEmpty()) "No marker passed yet. Each marker the camera reads becomes a stop."
                else "Stops so far: " + markersPassed.joinToString(" > ") { "ROOM $it" },
                style = SmartMateType.monoSm,
                color = TextSecondary,
                modifier = Modifier.testTag("recording_stops")
            )
        }
        OutlinedTextField(
            value = routeName,
            onValueChange = onRouteName,
            label = { Text("Route name") },
            singleLine = true,
            enabled = enabled && c?.save == true,
            modifier = Modifier.fillMaxWidth().testTag("route_name")
        )
        Text(
            text = "Slot",
            style = SmartMateType.labelMono,
            color = TextSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            (0 until RoverActions.MAX_SLOTS).forEach { slot ->
                val saved = status?.dests?.firstOrNull { it.i == slot }
                FilterChip(
                    selected = slot == selectedSlot,
                    onClick = {
                        selectedSlot = slot
                        // The rover replaces the slot whose name matches, so
                        // picking a saved slot pre-fills its name.
                        saved?.let { onRouteName(it.n) }
                    },
                    label = { Text(slot.toString(), style = SmartMateType.labelMd) },
                    shape = RoundedCornerShape(Radius.xs),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("route_slot_$slot")
                )
            }
        }
        Text(
            text = if (selectedSlot != null && status?.dests?.none { it.i == selectedSlot } != false) {
                "Slot $selectedSlot is free - the rover stores the route in the first free slot."
            } else {
                "Saving with a saved slot's name replaces that slot."
            },
            style = SmartMateType.bodySm,
            color = TextSecondary
        )
        Button(
            onClick = onSave,
            enabled = enabled && c?.save == true,
            shape = RoundedCornerShape(Radius.md),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("route_save")
        ) { Text("Save route to slot", style = SmartMateType.labelLg) }
        Text(
            text = if (selected != null) "Selected route: $selected" else "No route selected.",
            style = SmartMateType.bodySm,
            color = TextSecondary
        )
        // The design puts Replay, Return home, Pause and Resume under
        // DIRECT ROVER CONTROLS, so they are not repeated here.

        Text(
            text = "SAVED ROUTES  ${status?.dests?.size ?: 0}/${RoverActions.MAX_SLOTS}",
            style = SmartMateType.labelMono,
            color = TextSecondary
        )
        if (status?.dests.isNullOrEmpty()) {
            Text("No saved routes. Record one, drive to the destination, then Save.", style = SmartMateType.bodySm, color = TextSecondary)
        }
        status?.dests.orEmpty().forEach { r ->
            val isSelected = r.i == status?.dest
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) ActionBlue else BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(Spacing.md)
                    .testTag("route_row_${r.i}"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text((if (isSelected) "▶ " else "") + r.n, style = SmartMateType.titleMd, color = TextPrimary)
                Text("${r.c} steps · ${r.q} QR checkpoints · delivered ${r.d}x", style = SmartMateType.bodySm, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CommandButton("Select", "route_select_${r.i}", enabled && c?.editRoutes == true, Modifier.weight(1f)) {
                        onCommand("select", r.n, listOf("i" to r.i.toString()))
                    }
                    CommandButton("Map", "route_map_${r.i}", reachable, Modifier.weight(1f)) { onShowMap(r.i) }
                    CommandButton("Delete", "route_delete_${r.i}", enabled && c?.editRoutes == true, Modifier.weight(1f), danger = true) {
                        onCommand("delete", r.n, listOf("i" to r.i.toString()))
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandButton(
    label: String,
    tag: String,
    enabled: Boolean,
    modifier: Modifier,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(Radius.md),
        modifier = modifier.heightIn(min = 44.dp).testTag(tag)
    ) { Text(label, style = SmartMateType.labelMd, color = if (danger && enabled) StatusRed else Color.Unspecified) }
}

// ------------------------------------------------------------------------------------------ receiver code
@Composable
private fun ReceiverCodeCard(status: RoverFirmwareStatus?) {
    PanelCard("RECEIVER CODE") {
        if (status == null) {
            Text(
                "The rover has not reported yet. The code appears here when the rover arrives.",
                style = SmartMateType.bodySm, color = TextSecondary
            )
            return@PanelCard
        }
        val d = status.d
        when {
            status.managed -> Text(
                "Cloud-managed: the code is shown only to the assigned recipient, not on this console.",
                style = SmartMateType.bodySm, color = TextSecondary
            )
            d.active && d.verified -> Text("Delivery confirmed by the receiver.", style = SmartMateType.bodyMd, color = StatusGreen)
            d.active && d.otp.isNotBlank() -> {
                Text(
                    text = d.otp,
                    style = SmartMateType.monoXl,
                    color = StatusAmber,
                    modifier = Modifier.testTag("receiver_otp")
                )
                Text(
                    text = "valid ${d.left}s · ${d.tries}/${d.max} wrong tries used" +
                        (if (d.ref.isNotBlank()) " · reference ${d.ref}" else ""),
                    style = SmartMateType.bodySm,
                    color = TextSecondary
                )
                Text("Give this code to the person receiving the parcel.", style = SmartMateType.bodySm, color = TextSecondary)
            }
            else -> Text(
                "No delivery is waiting for a receiver. The code appears here when the rover arrives.",
                style = SmartMateType.bodySm, color = TextSecondary
            )
        }
    }
}

// ------------------------------------------------------------------------------------------ camera
@Composable
private fun CameraCard(
    status: RoverFirmwareStatus?,
    frame: ByteArray?,
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    apiClient: ApiClient
) {
    // The rover's own camera is on the rover's Wi-Fi, which the phone may not
    // be on. The backend can reach the rover, so the frame is asked for there
    // when the direct link has nothing.
    var backendFrame by remember { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(on) {
        backendFrame = null
        if (!on) return@LaunchedEffect
        while (isActive) {
            backendFrame = try {
                withContext(Dispatchers.IO) {
                    apiClient.getService().getCameraFrame().use { it.bytes() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            delay(700)
        }
    }
    val shown = frame ?: backendFrame
    PanelCard("CAMERA") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Switch(checked = on, onCheckedChange = onToggle, modifier = Modifier.testTag("camera_switch"))
            Text("Show the rover's phone camera", style = SmartMateType.bodyMd)
        }
        if (!on) {
            // The design's empty camera state: no feed, stated plainly.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.testTag("camera_no_feed")
            ) {
                Icon(
                    imageVector = Icons.Default.VideocamOff,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(20.dp)
                )
                Text("No camera feed", style = SmartMateType.bodyMd, color = TextSecondary)
            }
        }
        if (on) {
            val bitmap = remember(shown) {
                shown?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Rover phone camera",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(Radius.md)).testTag("camera_image")
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp))
                    Text(
                        "No frame yet. Open the rover's /phonecam page on the mounted phone and tap START CAMERA.",
                        style = SmartMateType.bodySm, color = TextSecondary
                    )
                }
            }
        }
        Text(
            text = "mounted phone ${if (status?.pcam == true) "sending" else "not sending"} · ESP32-CAM ${if (status?.q?.cam == true) "online" else "offline"}",
            style = SmartMateType.monoSm,
            color = TextSecondary
        )
    }
}

// ------------------------------------------------------------------------------------------ log
@Composable
private fun EventLogCard(status: RoverFirmwareStatus?) {
    PanelCard("COMPACT EVENT LOG") {
        if (status == null) {
            Text("The rover has not reported yet.", style = SmartMateType.bodySm, color = TextSecondary)
            return@PanelCard
        }
        if (status.log.isEmpty()) Text("No events yet.", style = SmartMateType.bodySm, color = TextSecondary)
        status.log.asReversed().take(30).forEach {
            Text(it, style = SmartMateType.monoSm, color = TextPrimary)
        }
        if (status.hist.isNotEmpty()) {
            Text(
                text = "DELIVERY HISTORY",
                style = SmartMateType.labelMono,
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
            status.hist.asReversed().forEach {
                Text(it, style = SmartMateType.monoSm, color = TextPrimary)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ route map
@Composable
private fun RouteMapDialog(controller: RoverPanelsController, slot: Int, onClose: () -> Unit) {
    var map by remember { mutableStateOf<RoverFirmwareMap?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(slot) {
        try {
            map = controller.routeMap(slot)
            failed = map == null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        title = { Text(map?.n?.ifBlank { null } ?: "Route map") },
        text = {
            val m = map
            when {
                failed -> Text("The route could not be read from the rover.", color = StatusRed)
                m == null -> CircularProgressIndicator()
                else -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    RouteCanvas(m)
                    Text(
                        "${m.steps} steps, ends about ${m.end.getOrNull(0)?.toInt() ?: 0}, ${m.end.getOrNull(1)?.toInt() ?: 0} cm " +
                            "from the start (timed estimate, not measured).",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                    m.cps.forEach {
                        Text("QR checkpoint: room ${it.room} at step ${it.step}", style = SmartMateType.bodySm, color = TextSecondary)
                    }
                }
            }
        }
    )
}

@Composable
private fun RouteCanvas(m: RoverFirmwareMap) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(PureWhite)
            .border(1.dp, BorderHairline)
            .testTag("route_canvas")
    ) {
        val pts = m.path.mapNotNull { if (it.size >= 2) it[0] to it[1] else null }
        if (pts.size < 2) return@Canvas
        val minX = pts.minOf { it.first }
        val maxX = pts.maxOf { it.first }
        val minY = pts.minOf { it.second }
        val maxY = pts.maxOf { it.second }
        val span = maxOf(maxX - minX, maxY - minY, 1f)
        val pad = 16f
        val scale = (minOf(size.width, size.height) - 2 * pad) / span
        fun at(x: Float, y: Float) = Offset(pad + (x - minX) * scale, size.height - pad - (y - minY) * scale)
        for (i in 1 until pts.size) {
            drawLine(ActionBlue, at(pts[i - 1].first, pts[i - 1].second), at(pts[i].first, pts[i].second), strokeWidth = 5f)
        }
        drawCircle(StatusGreen, 9f, at(pts.first().first, pts.first().second))
        drawCircle(StatusRed, 9f, at(pts.last().first, pts.last().second))
        m.cps.forEach { drawCircle(StatusAmber, 10f, at(it.x, it.y), style = Stroke(width = 4f)) }
    }
}

// ------------------------------------------------------------------------------------------ shared
@Composable
private fun PanelCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .background(PureWhite)
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            text = title,
            style = SmartMateType.labelMono,
            color = TextSecondary
        )
        content()
    }
}
