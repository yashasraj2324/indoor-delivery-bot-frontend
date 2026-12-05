package com.example.robotoperator.ui.screens.rover

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.api.RoverConsoleSupport
import com.example.robotoperator.data.model.*
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TABS = listOf("Drive", "Routes", "Delivery", "Camera", "Log")
private const val POLL_MS = 700L
private const val DRIVE_REPEAT_MS = 200L
private const val FRAME_MS = 500L

private fun toneColor(tone: String): Color = when (tone) {
    "danger" -> StatusRed
    "warn" -> StatusAmber
    "ok" -> StatusGreen
    "info" -> ActionBlue
    else -> StatusGrey
}

/**
 * Full console for a SMART-MATE rover, via the backend's /rover API. Everything the firmware dashboard offers:
 * status and radar, hold-to-drive and speed, E-STOP/reset, auto, record/save/replay/pause/resume/stop/return,
 * the five route slots (select, map, delete), delivery with receiver code, QR checkpoints, camera and event log.
 * The firmware and backend remain authoritative: a refused command shows the firmware's own message.
 */
@Composable
fun RoverConsoleScreen(apiClient: ApiClient, onNavigateBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var robots by remember { mutableStateOf<List<RoverRobotSummary>>(emptyList()) }
    var robotId by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            robots = apiClient.getService().getRoverRobots()
            robotId = robots.firstOrNull()?.robot_id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = ApiErrorParser.parseErrorMessage(e)
        } finally {
            loaded = true
        }
    }

    Column(Modifier.fillMaxSize().background(SurfaceCanvas)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Rover console", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Slate900)
        }
        when {
            !loaded -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            loadError != null -> Notice("Could not load rovers: $loadError", StatusRed)
            robots.isEmpty() -> Notice(
                "No robot has a rover link yet. An administrator links one with PUT /rover/robots/{id}/link " +
                    "(for example http://192.168.4.1) and enables ROVER_LAN_ENABLED on the backend.", StatusAmber
            )
            else -> {
                if (robots.size > 1) {
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        robots.forEach { r ->
                            FilterChip(selected = r.robot_id == robotId, onClick = { robotId = r.robot_id }, label = { Text(r.name) })
                        }
                    }
                }
                robotId?.let { id -> key(id) { ConsoleBody(apiClient, id) } }
            }
        }
    }
}

@Composable
private fun Notice(text: String, color: Color) {
    Box(Modifier.padding(16.dp).fillMaxWidth().background(PureWhite, RoundedCornerShape(6.dp))
        .border(1.dp, color, RoundedCornerShape(6.dp)).padding(16.dp)) {
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ConsoleBody(apiClient: ApiClient, robotId: String) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var env by remember { mutableStateOf<RoverStatusEnvelope?>(null) }
    var pollError by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var held by remember { mutableStateOf<String?>(null) }

    // status poll
    LaunchedEffect(robotId) {
        while (true) {
            try {
                env = apiClient.getService().getRoverStatus(robotId)
                pollError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pollError = ApiErrorParser.parseErrorMessage(e)
            }
            delay(POLL_MS)
        }
    }

    suspend fun send(call: suspend () -> retrofit2.Response<RoverActionReply>, quiet: Boolean = false): RoverActionReply? = try {
        val reply = RoverConsoleSupport.parseReply(call())
        if (!quiet || !reply.ok) snackbar.showSnackbar(reply.msg.ifBlank { if (reply.ok) "Done" else "Refused" })
        reply
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        snackbar.showSnackbar(ApiErrorParser.parseErrorMessage(e)); null
    }

    fun action(name: String, req: RoverActionRequest = RoverActionRequest()) {
        scope.launch { send({ apiClient.getService().roverAction(robotId, name, req) }) }
    }

    // hold-to-drive: repeat while held; the firmware stops the motors 450 ms after the last command
    LaunchedEffect(held) {
        val dir = held ?: return@LaunchedEffect
        while (true) {
            try { RoverConsoleSupport.parseReply(apiClient.getService().roverDrive(robotId, RoverDriveRequest(dir))) }
            catch (e: CancellationException) { throw e } catch (_: Exception) { }
            delay(DRIVE_REPEAT_MS)
        }
    }
    DisposableEffect(robotId) {
        onDispose { held = null }     // leaving the screen releases the button; the watchdog does the rest
    }

    val status = env?.firmware
    val controls = status?.let { RoverConsoleSupport.controlsFor(it) }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = SurfaceCanvas) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (status == null) {
                Notice(pollError?.let { "Rover unreachable: $it" } ?: "Connecting to the rover...", if (pollError != null) StatusRed else StatusGrey)
                return@Column
            }
            StatusHeader(env!!, onEstop = { held = null; action("estop") }, onReset = { action("reset") }, controls = controls!!)
            RoverConsoleSupport.blockedBanner(status)?.let { Notice(it, StatusAmber) }
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp, containerColor = SurfaceCanvas) {
                TABS.forEachIndexed { i, title -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) }) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> DriveTab(status, controls!!, onHold = { held = it }, onSpeed = { v ->
                        scope.launch { send({ apiClient.getService().roverSpeed(robotId, RoverSpeedRequest(v)) }, quiet = true) }
                    }, onAction = ::action)
                    1 -> RoutesTab(apiClient, robotId, status, controls!!, ::action)
                    2 -> DeliveryTab(status, controls!!, ::action)
                    3 -> CameraTab(apiClient, robotId, status)
                    else -> LogTab(status)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ header
@Composable
private fun StatusHeader(env: RoverStatusEnvelope, onEstop: () -> Unit, onReset: () -> Unit, controls: RoverConsoleSupport.Controls) {
    val s = env.firmware
    val color = toneColor(RoverConsoleSupport.stateTone(s.state))
    Row(
        Modifier.fillMaxWidth().padding(12.dp).background(PureWhite, RoundedCornerShape(6.dp))
            .border(1.dp, BorderHairline, RoundedCornerShape(6.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.state, color = color, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.testTag("rover_state"))
            Text("${s.mode}  -  link ${env.link.state}${if (env.link.stale) " (stale)" else ""}  -  fw ${s.fw}",
                style = MaterialTheme.typography.bodySmall, color = Slate600)
            Text("${env.normalized.safety_state} safety  -  step ${s.ei}/${s.en}", style = MaterialTheme.typography.bodySmall, color = Slate600)
        }
        if (controls.resetEstop) {
            OutlinedButton(onClick = onReset, modifier = Modifier.testTag("rover_reset")) { Text("Reset") }
        }
        Button(
            onClick = onEstop, colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
            modifier = Modifier.height(52.dp).testTag("rover_estop")
        ) { Text("E-STOP", fontWeight = FontWeight.Bold) }
    }
}

// ------------------------------------------------------------------------------------------ drive
@Composable
private fun DriveTab(
    s: RoverFirmwareStatus, c: RoverConsoleSupport.Controls, onHold: (String?) -> Unit,
    onSpeed: (Int) -> Unit, onAction: (String, RoverActionRequest) -> Unit
) {
    var speed by remember { mutableFloatStateOf(s.spd.toFloat()) }
    var sliderTouched by remember { mutableStateOf(false) }
    LaunchedEffect(s.spd) { if (!sliderTouched) speed = s.spd.toFloat() }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("FRONT", "${s.f.toInt()} cm", if (RoverConsoleSupport.rangeWarning(s.f, s.th)) StatusRed else Slate900, Modifier.weight(1f))
            Tile("SIDE", "${s.s.toInt()} cm", if (RoverConsoleSupport.rangeWarning(s.s, s.th)) StatusRed else Slate900, Modifier.weight(1f))
            Tile("LOCATION", if (s.q.room >= 0) "Room ${s.q.room}" else "-", Slate900, Modifier.weight(1f))
        }
        Card("Manual drive") {
            Text("Hold a button to move; releasing stops. Forward is refused when an obstacle is ahead.", style = MaterialTheme.typography.bodySmall, color = Slate600)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DriveButton(Icons.Default.KeyboardArrowUp, "Forward", "F", c.drive, onHold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DriveButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Left", "L", c.drive, onHold)
                    DriveButton(Icons.Default.KeyboardArrowDown, "Back", "B", c.drive, onHold)
                    DriveButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Right", "R", c.drive, onHold)
                }
            }
            Text("Speed ${speed.toInt()}", fontWeight = FontWeight.SemiBold)
            Slider(
                value = speed, onValueChange = { speed = it; sliderTouched = true },
                valueRange = RoverConsoleSupport.MIN_SPEED.toFloat()..RoverConsoleSupport.MAX_SPEED.toFloat(),
                onValueChangeFinished = { onSpeed(speed.toInt()); sliderTouched = false }
            )
        }
        Card("Modes") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAction("auto", RoverActionRequest()) }, enabled = c.auto, modifier = Modifier.weight(1f)) { Text("Auto") }
                OutlinedButton(onClick = { onAction("cancel", RoverActionRequest()) }, enabled = c.stop, modifier = Modifier.weight(1f)) { Text("Stop / manual") }
                OutlinedButton(onClick = { onAction("zero", RoverActionRequest()) }, enabled = c.editRoutes, modifier = Modifier.weight(1f)) { Text("Zero pose") }
            }
        }
        Card("Position and checkpoints") {
            Mono("pose  x ${"%.0f".format(s.x)} cm   y ${"%.0f".format(s.y)} cm   heading ${"%.0f".format(s.h)} deg")
            Mono("QR  ${s.q.ok}/${s.q.tot} verified, ${s.q.miss} missed   ESP32-CAM ${if (s.q.cam) "online" else "offline"}")
            Mono("clients ${s.cli}   phone camera ${if (s.pcam) "on" else "off"}   uptime ${s.up}s")
            Mono("deliveries ${s.cnt.deliv}   cancelled ${s.cnt.cancel}   detours ${s.cnt.avok} ok / ${s.cnt.avfail} failed")
            Text("Pose is dead reckoning from the start of the run, not a map position.", style = MaterialTheme.typography.bodySmall, color = Slate500)
        }
    }
}

@Composable
private fun DriveButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, dir: String, enabled: Boolean, onHold: (String?) -> Unit) {
    val current by rememberUpdatedState(onHold)
    Box(
        Modifier.size(width = 92.dp, height = 68.dp)
            .background(if (enabled) ActionBlueSubtle else Slate100, RoundedCornerShape(10.dp))
            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
            .testTag("drive_$dir")
            .pointerInput(enabled, dir) {
                if (enabled) detectTapGestures(onPress = {
                    current(dir)
                    try { tryAwaitRelease() } finally { current(null) }
                })
            },
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = if (enabled) ActionBlue else Slate400) }
}

// ------------------------------------------------------------------------------------------ routes
@Composable
private fun RoutesTab(
    apiClient: ApiClient, robotId: String, s: RoverFirmwareStatus, c: RoverConsoleSupport.Controls,
    onAction: (String, RoverActionRequest) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var mapFor by remember { mutableStateOf<Int?>(null) }
    var deleteSlot by remember { mutableStateOf<RoverRoute?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.state == "RECORDING") Notice("Recording - drive the route on the Drive tab, then name it and Save.", StatusRed)
        Card("Record a route") {
            Button(onClick = { onAction("record", RoverActionRequest()) }, enabled = c.record, colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                modifier = Modifier.fillMaxWidth()) { Text("Record") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name, onValueChange = { name = RoverConsoleSupport.cleanRouteName(it) }, singleLine = true,
                    label = { Text("Route name (max 14)") }, modifier = Modifier.weight(1f).testTag("route_name")
                )
                Button(onClick = { onAction("save", RoverActionRequest(dest = name.trim().ifBlank { null })); name = "" }, enabled = c.save) { Text("Save") }
            }
        }
        Card("Run the selected route") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAction("replay", RoverActionRequest()) }, enabled = c.replay, modifier = Modifier.weight(1f)) { Text("Replay") }
                Button(onClick = { onAction("return", RoverActionRequest()) }, enabled = c.returnHome, modifier = Modifier.weight(1f)) { Text("Return home") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onAction("pause", RoverActionRequest()) }, enabled = c.pause, modifier = Modifier.weight(1f)) { Text("Pause") }
                OutlinedButton(onClick = { onAction("resume", RoverActionRequest()) }, enabled = c.resume, modifier = Modifier.weight(1f)) { Text("Resume") }
                OutlinedButton(onClick = { onAction("cancel", RoverActionRequest()) }, enabled = c.stop, modifier = Modifier.weight(1f)) { Text("Stop") }
            }
        }
        Card("Saved routes (${s.dests.size}/${RoverConsoleSupport.MAX_SLOTS})") {
            if (s.dests.isEmpty()) Text("No saved routes. Record one, drive to the destination, then Save.", color = Slate600)
            s.dests.forEach { r ->
                val selected = r.i == s.dest
                Column(
                    Modifier.fillMaxWidth().border(if (selected) 2.dp else 1.dp, if (selected) ActionBlue else BorderHairline, RoundedCornerShape(6.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text((if (selected) "> " else "") + r.n, fontWeight = FontWeight.SemiBold, color = Slate900)
                    Text("${r.c} steps - ${r.q} QR checkpoints - delivered ${r.d}x", style = MaterialTheme.typography.bodySmall, color = Slate600)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onAction("select", RoverActionRequest(i = r.i)) }, enabled = c.editRoutes, modifier = Modifier.weight(1f)) { Text("Select") }
                        OutlinedButton(onClick = { mapFor = r.i }, modifier = Modifier.weight(1f)) { Text("Map") }
                        OutlinedButton(onClick = { deleteSlot = r }, enabled = c.editRoutes, modifier = Modifier.weight(1f)) { Text("Delete", color = StatusRed) }
                    }
                }
            }
        }
    }
    deleteSlot?.let { r ->
        AlertDialog(
            onDismissRequest = { deleteSlot = null }, title = { Text("Delete route?") },
            text = { Text("'${r.n}' will be removed from the rover. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { onAction("delete", RoverActionRequest(i = r.i)); deleteSlot = null }) { Text("Delete", color = StatusRed) } },
            dismissButton = { TextButton(onClick = { deleteSlot = null }) { Text("Cancel") } }
        )
    }
    mapFor?.let { slot -> RouteMapDialog(apiClient, robotId, slot) { mapFor = null } }
}

@Composable
private fun RouteMapDialog(apiClient: ApiClient, robotId: String, slot: Int, onClose: () -> Unit) {
    var map by remember { mutableStateOf<RoverRouteMap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(slot) {
        try {
            val r = apiClient.getService().getRoverRouteMap(robotId, slot)
            map = r.body()
            if (map == null) error = RoverConsoleSupport.parseErrorBody(r.errorBody(), r.code()).msg
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = ApiErrorParser.parseErrorMessage(e) }
    }
    AlertDialog(
        onDismissRequest = onClose, confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        title = { Text(map?.n?.ifBlank { null } ?: "Route map") },
        text = {
            val m = map
            when {
                error != null -> Text(error!!, color = StatusRed)
                m == null -> CircularProgressIndicator()
                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RouteCanvas(m)
                    Text("${m.steps} steps, ends at ${m.end.getOrNull(0)?.toInt() ?: 0}, ${m.end.getOrNull(1)?.toInt() ?: 0} cm (timed estimate).", style = MaterialTheme.typography.bodySmall)
                    m.cps.forEach { Text("QR checkpoint: Room ${it.room} at step ${it.step}", style = MaterialTheme.typography.bodySmall, color = Slate600) }
                }
            }
        }
    )
}

@Composable
private fun RouteCanvas(m: RoverRouteMap) {
    Canvas(Modifier.fillMaxWidth().height(220.dp).background(Slate50).border(1.dp, BorderHairline)) {
        val pts = m.path.mapNotNull { if (it.size >= 2) it[0] to it[1] else null }
        if (pts.size < 2) return@Canvas
        val minX = pts.minOf { it.first }; val maxX = pts.maxOf { it.first }
        val minY = pts.minOf { it.second }; val maxY = pts.maxOf { it.second }
        val span = maxOf(maxX - minX, maxY - minY, 1f)
        val pad = 16f
        val scale = (minOf(size.width, size.height) - 2 * pad) / span
        fun map(x: Float, y: Float) = Offset(pad + (x - minX) * scale, size.height - pad - (y - minY) * scale)
        for (i in 1 until pts.size) drawLine(ActionBlue, map(pts[i - 1].first, pts[i - 1].second), map(pts[i].first, pts[i].second), strokeWidth = 5f)
        drawCircle(StatusGreen, 9f, map(pts.first().first, pts.first().second))
        drawCircle(StatusRed, 9f, map(pts.last().first, pts.last().second))
        m.cps.forEach { drawCircle(StatusAmber, 10f, map(it.x, it.y), style = Stroke(width = 4f)) }
    }
}

// ------------------------------------------------------------------------------------------ delivery
@Composable
private fun DeliveryTab(s: RoverFirmwareStatus, c: RoverConsoleSupport.Controls, onAction: (String, RoverActionRequest) -> Unit) {
    var ref by rememberSaveable { mutableStateOf("") }
    val d = s.d
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card("Delivery") {
            val headline = when {
                !d.active -> "No active delivery"
                d.verified -> "Delivered"
                s.state == "WAITING" -> "Waiting for the receiver"
                else -> "On the way"
            }
            Text(headline, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.testTag("delivery_headline"))
            if (d.active && d.ref.isNotBlank()) Text("reference ${d.ref}", color = Slate600)
            when {
                s.managed -> Text("Cloud-managed: the receiver code is shown only to the assigned recipient.", color = Slate600)
                d.active && !d.verified && d.otp.isNotBlank() -> {
                    Text("RECEIVER CODE", style = MaterialTheme.typography.labelSmall, color = Slate500)
                    Text(d.otp, fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = StatusAmber, modifier = Modifier.testTag("receiver_otp"))
                    Text("valid ${d.left}s - ${d.tries}/${d.max} wrong tries used", color = Slate600)
                }
            }
        }
        Card("Start a delivery") {
            val routeName = s.dests.firstOrNull { it.i == s.dest }?.n
            Text(if (routeName != null) "Selected route: $routeName" else "Select a route on the Routes tab first.", color = Slate600)
            OutlinedTextField(
                value = ref, onValueChange = { ref = RoverConsoleSupport.cleanReference(it) }, singleLine = true,
                label = { Text("Reference (optional)") }, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAction("delivery", RoverActionRequest(ref = ref.ifBlank { null })) }, enabled = c.deliver, modifier = Modifier.weight(1f)) { Text("Deliver") }
                OutlinedButton(onClick = { onAction("newcode", RoverActionRequest()) }, enabled = c.newCode, modifier = Modifier.weight(1f)) { Text("New code") }
            }
            Text("Confirming a delivery is done by the recipient's verification, not from this console.", style = MaterialTheme.typography.bodySmall, color = Slate500)
        }
    }
}

// ------------------------------------------------------------------------------------------ camera
@Composable
private fun CameraTab(apiClient: ApiClient, robotId: String, s: RoverFirmwareStatus) {
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(robotId) {
        while (true) {
            try {
                val r = apiClient.getService().getRoverCameraFrame(robotId)
                val body = r.body()
                if (r.isSuccessful && body != null) {
                    val bmp = withContext(Dispatchers.IO) { body.use { BitmapFactory.decodeStream(it.byteStream()) } }
                    frame = bmp?.asImageBitmap(); message = if (bmp == null) "Frame could not be decoded." else null
                } else {
                    message = "No frame yet - open the rover's /phonecam page on the mounted phone and tap START CAMERA."
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { message = ApiErrorParser.parseErrorMessage(e) }
            delay(FRAME_MS)
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card("Rover phone camera (about 2 fps)") {
            frame?.let { Image(it, contentDescription = "Rover phone camera", modifier = Modifier.fillMaxWidth().height(240.dp), contentScale = ContentScale.Fit) }
            message?.let { Text(it, color = Slate600) }
            Mono("phone camera ${if (s.pcam) "sending" else "not sending"}   ESP32-CAM ${if (s.q.cam) "online" else "offline"}")
        }
        Text("The ESP32-CAM's own MJPEG stream is plain HTTP on the rover network and is not relayed by the backend.", style = MaterialTheme.typography.bodySmall, color = Slate500)
    }
}

// ------------------------------------------------------------------------------------------ log
@Composable
private fun LogTab(s: RoverFirmwareStatus) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card("Event log") {
            if (s.log.isEmpty()) Text("No events yet", color = Slate600)
            s.log.asReversed().forEach { Mono(it) }
        }
        Card("Delivery history") {
            if (s.hist.isEmpty()) Text("No deliveries yet", color = Slate600)
            s.hist.asReversed().forEach { Mono(it) }
        }
    }
}

// ------------------------------------------------------------------------------------------ small pieces
@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(PureWhite, RoundedCornerShape(6.dp)).border(1.dp, BorderHairline, RoundedCornerShape(6.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Slate500, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun Tile(label: String, value: String, valueColor: Color, modifier: Modifier) {
    Column(modifier.background(PureWhite, RoundedCornerShape(6.dp)).border(1.dp, BorderHairline, RoundedCornerShape(6.dp)).padding(10.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Slate500)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = valueColor)
    }
}

@Composable
private fun Mono(text: String) = Text(text, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Slate700)
