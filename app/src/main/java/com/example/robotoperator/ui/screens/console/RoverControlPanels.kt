package com.example.robotoperator.ui.screens.console

import com.example.ui.theme.Radius
import com.example.ui.theme.TextSecondary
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelCard("DIRECT ROVER CONTROLS") {
            Text(
                text = "These controls talk to the rover directly, so the phone must be on the SMART-MATE Wi-Fi. " +
                    "They are not in the backend audit log. Manual drive and emergency stop above still go through the backend.",
                fontSize = 11.sp,
                color = TextSecondary
            )
            if (settingsStore.roverIp != ServerSettingsStore.DEFAULT_ROVER_IP) {
                Text(
                    text = "Android only allows plain HTTP to ${ServerSettingsStore.DEFAULT_ROVER_IP}. " +
                        "Another rover address will be blocked.",
                    fontSize = 11.sp,
                    color = StatusAmber
                )
            }
            Text(
                text = when {
                    status == null && !state.reachable -> "Looking for the rover…"
                    !state.reachable -> "Rover not reachable from this phone"
                    else -> "Rover reachable · state ${status?.state ?: "?"}"
                },
                fontSize = 12.sp,
                fontFamily = SourceCodeProFamily,
                color = if (state.reachable) StatusGreen else StatusRed,
                modifier = Modifier.testTag("rover_direct_state")
            )
            message?.let {
                Text(
                    it,
                    fontSize = 12.sp,
                    fontFamily = SourceCodeProFamily,
                    color = if (messageIsError) StatusRed else StatusGreen,
                    modifier = Modifier.testTag("rover_direct_message")
                )
            }
        }

        if (status != null) {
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
                }
            )
            EventLogCard(status)
        }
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
    status: RoverFirmwareStatus,
    reachable: Boolean,
    busy: Boolean,
    routeName: String,
    onRouteName: (String) -> Unit,
    onCommand: (String, String?, List<Pair<String, String>>) -> Unit,
    onSave: () -> Unit,
    onShowMap: (Int) -> Unit,
    markersPassed: List<Int> = emptyList()
) {
    val c = RoverActions.controlsFor(status)
    val enabled = reachable && !busy
    val selected = status.dests.firstOrNull { it.i == status.dest }?.n

    PanelCard("ROUTES") {
        RoverActions.blockedReason(status)?.let { Text(it, fontSize = 11.sp, color = StatusAmber) }
        if (status.state == "RECORDING") {
            Text("Recording - drive the route with the pad above, then give it a name and Save.", fontSize = 12.sp, color = StatusRed)
            Text(
                text = if (markersPassed.isEmpty()) "No marker passed yet. Each marker the camera reads becomes a stop."
                else "Stops so far: " + markersPassed.joinToString(" > ") { "ROOM $it" },
                fontSize = 12.sp,
                fontFamily = SourceCodeProFamily,
                color = Slate700,
                modifier = Modifier.testTag("recording_stops")
            )
        }
        Button(
            onClick = { onCommand("record", null, emptyList()) },
            enabled = enabled && c.record,
            shape = RoundedCornerShape(Radius.md),
            colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("route_record")
        ) { Text("Record a new route") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = routeName,
                onValueChange = onRouteName,
                label = { Text("Route name (max ${RoverActions.MAX_NAME_LENGTH})") },
                singleLine = true,
                enabled = enabled && c.save,
                modifier = Modifier.weight(1f).testTag("route_name")
            )
            Button(
                onClick = onSave,
                enabled = enabled && c.save,
                shape = RoundedCornerShape(Radius.md),
                modifier = Modifier.testTag("route_save")
            ) { Text("Save") }
        }

        Text(
            text = if (selected != null) "Selected route: $selected" else "No route selected.",
            fontSize = 12.sp,
            color = TextSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommandButton("Replay", "route_replay", enabled && c.replay, Modifier.weight(1f)) { onCommand("replay", selected, emptyList()) }
            CommandButton("Return home", "route_return", enabled && c.returnHome, Modifier.weight(1f)) { onCommand("return", null, emptyList()) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommandButton("Pause", "route_pause", enabled && c.pause, Modifier.weight(1f)) { onCommand("pause", null, emptyList()) }
            CommandButton("Resume", "route_resume", enabled && c.resume, Modifier.weight(1f)) { onCommand("resume", null, emptyList()) }
            CommandButton("Stop", "route_stop", enabled && c.stop, Modifier.weight(1f)) { onCommand("cancel", null, emptyList()) }
        }

        Text(
            text = "SAVED ROUTES  ${status.dests.size}/${RoverActions.MAX_SLOTS}",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = SourceCodeProFamily,
            color = TextSecondary
        )
        if (status.dests.isEmpty()) {
            Text("No saved routes. Record one, drive to the destination, then Save.", fontSize = 12.sp, color = TextSecondary)
        }
        status.dests.forEach { r ->
            val isSelected = r.i == status.dest
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) ActionBlue else BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(10.dp)
                    .testTag("route_row_${r.i}"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text((if (isSelected) "▶ " else "") + r.n, fontWeight = FontWeight.SemiBold, color = Slate800)
                Text("${r.c} steps · ${r.q} QR checkpoints · delivered ${r.d}x", fontSize = 11.sp, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CommandButton("Select", "route_select_${r.i}", enabled && c.editRoutes, Modifier.weight(1f)) {
                        onCommand("select", r.n, listOf("i" to r.i.toString()))
                    }
                    CommandButton("Map", "route_map_${r.i}", reachable, Modifier.weight(1f)) { onShowMap(r.i) }
                    CommandButton("Delete", "route_delete_${r.i}", enabled && c.editRoutes, Modifier.weight(1f), danger = true) {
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
    ) { Text(label, fontSize = 12.sp, color = if (danger && enabled) StatusRed else Color.Unspecified) }
}

// ------------------------------------------------------------------------------------------ receiver code
@Composable
private fun ReceiverCodeCard(status: RoverFirmwareStatus) {
    val d = status.d
    PanelCard("RECEIVER CODE") {
        when {
            status.managed -> Text(
                "Cloud-managed: the code is shown only to the assigned recipient, not on this console.",
                fontSize = 12.sp, color = TextSecondary
            )
            d.active && d.verified -> Text("Delivery confirmed by the receiver.", fontSize = 13.sp, color = StatusGreen)
            d.active && d.otp.isNotBlank() -> {
                Text(
                    text = d.otp,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SourceCodeProFamily,
                    color = StatusAmber,
                    modifier = Modifier.testTag("receiver_otp")
                )
                Text(
                    text = "valid ${d.left}s · ${d.tries}/${d.max} wrong tries used" +
                        (if (d.ref.isNotBlank()) " · reference ${d.ref}" else ""),
                    fontSize = 11.sp,
                    color = TextSecondary
                )
                Text("Give this code to the person receiving the parcel.", fontSize = 11.sp, color = TextSecondary)
            }
            else -> Text(
                "No delivery is waiting for a receiver. The code appears here when the rover arrives.",
                fontSize = 12.sp, color = TextSecondary
            )
        }
    }
}

// ------------------------------------------------------------------------------------------ camera
@Composable
private fun CameraCard(status: RoverFirmwareStatus, frame: ByteArray?, on: Boolean, onToggle: (Boolean) -> Unit) {
    PanelCard("CAMERA") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = on, onCheckedChange = onToggle, modifier = Modifier.testTag("camera_switch"))
            Text("Show the rover's phone camera", fontSize = 13.sp)
        }
        if (on) {
            val bitmap = remember(frame) {
                frame?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Rover phone camera",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(Radius.md)).testTag("camera_image")
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp))
                    Text(
                        "No frame yet. Open the rover's /phonecam page on the mounted phone and tap START CAMERA.",
                        fontSize = 12.sp, color = TextSecondary
                    )
                }
            }
        }
        Text(
            text = "mounted phone ${if (status.pcam) "sending" else "not sending"} · ESP32-CAM ${if (status.q.cam) "online" else "offline"}",
            fontSize = 11.sp,
            fontFamily = SourceCodeProFamily,
            color = TextSecondary
        )
    }
}

// ------------------------------------------------------------------------------------------ log
@Composable
private fun EventLogCard(status: RoverFirmwareStatus) {
    PanelCard("EVENT LOG") {
        if (status.log.isEmpty()) Text("No events yet.", fontSize = 12.sp, color = TextSecondary)
        status.log.asReversed().take(30).forEach {
            Text(it, fontSize = 11.sp, fontFamily = SourceCodeProFamily, color = Slate800)
        }
        if (status.hist.isNotEmpty()) {
            Text(
                text = "DELIVERY HISTORY",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = SourceCodeProFamily,
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
            status.hist.asReversed().forEach {
                Text(it, fontSize = 11.sp, fontFamily = SourceCodeProFamily, color = Slate800)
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
                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RouteCanvas(m)
                    Text(
                        "${m.steps} steps, ends about ${m.end.getOrNull(0)?.toInt() ?: 0}, ${m.end.getOrNull(1)?.toInt() ?: 0} cm " +
                            "from the start (timed estimate, not measured).",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    m.cps.forEach {
                        Text("QR checkpoint: room ${it.room} at step ${it.step}", fontSize = 11.sp, color = TextSecondary)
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
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = SourceCodeProFamily,
            color = TextSecondary
        )
        content()
    }
}
