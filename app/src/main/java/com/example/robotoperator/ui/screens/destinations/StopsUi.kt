package com.example.robotoperator.ui.screens.destinations

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.CreateStopRequest
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.RouteMap
import com.example.robotoperator.data.robot.StopRules
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val routeColors = listOf(
    Color(0xFF2563EB), Color(0xFF16A34A), Color(0xFFD97706), Color(0xFF9333EA), Color(0xFFDC2626)
)

/** Every saved route from the common start point, each in its own colour, with its stops as dots. */
@Composable
fun FloorPlan(maps: List<RouteMap>, modifier: Modifier = Modifier) {
    val drawable = maps.filter { it.path.size >= 2 }
    if (drawable.isEmpty()) {
        Text("No recorded routes to draw yet. Record a route, then sync routes.", fontSize = 12.sp, color = TextSecondary)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                .testTag("floor_plan")
        ) {
            val fit = StopRules.fitToBox(drawable, size.width, size.height)
            drawable.forEach { map ->
                val color = routeColors[map.route_slot % routeColors.size]
                val path = Path()
                map.path.forEachIndexed { i, p ->
                    val point = Offset(fit.x(p[0]), fit.y(p[1]))
                    if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                }
                drawPath(path, color, style = Stroke(width = 4f))
                map.stops.forEach { stop ->
                    // stop x/y are metres from the start; the path is in centimetres
                    val centre = Offset(fit.x(stop.x * 100.0), fit.y(stop.y * 100.0))
                    drawCircle(Color.White, radius = 10f, center = centre)
                    drawCircle(color, radius = 8f, center = centre, style = if (stop.is_route_end) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = 3f))
                }
            }
            val start = drawable.first().path.first()
            drawCircle(Color(0xFF0F172A), radius = 7f, center = Offset(fit.x(start[0]), fit.y(start[1])))
        }
        drawable.forEach { map ->
            val color = routeColors[map.route_slot % routeColors.size]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(10.dp).border(5.dp, color, RoundedCornerShape(5.dp)))
                Text(
                    "Slot ${map.route_slot} ${map.name}: " +
                        if (map.stops.isEmpty()) "no marker stops" else map.stops.joinToString(" > ") { "${it.name} (${it.room})" },
                    fontSize = 11.sp,
                    color = Slate700
                )
            }
        }
        Text("Dot filled = route end, ring = mid-route stop. Black dot = start. Distances are the rover's own dead reckoning.", fontSize = 10.sp, color = TextSecondary)
    }
}

/** Define a stop (name and optional room) before the route is recorded. */
@Composable
fun AddStopDialog(
    apiClient: ApiClient,
    robotId: String,
    onDismiss: () -> Unit,
    onCreated: (Destination) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var room by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val roomNumber = room.trim().toIntOrNull()
    val roomOk = room.isBlank() || (roomNumber != null && roomNumber in 1..999)
    val valid = name.trim().isNotEmpty() && name.trim().length <= 100 && roomOk

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("New stop") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "A stop is a marker room on a route. Print its marker, place it, then drive the rover past it while recording.",
                    style = MaterialTheme.typography.bodyMedium
                )
                error?.let { Text(it, color = StatusRed) }
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Stop name") },
                    singleLine = true, enabled = !saving, modifier = Modifier.fillMaxWidth().testTag("stop_name")
                )
                OutlinedTextField(
                    value = room, onValueChange = { room = it.filter(Char::isDigit).take(3) },
                    label = { Text("Room number (1-999, optional)") },
                    supportingText = { Text("Left empty, the lowest free number is used.") },
                    isError = !roomOk, singleLine = true, enabled = !saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("stop_room")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = valid && !saving,
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            onCreated(apiClient.getService().createStop(CreateStopRequest(robotId, name.trim(), roomNumber)))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = ApiErrorParser.parse(e).message
                        } finally {
                            saving = false
                        }
                    }
                }
            ) { Text(if (saving) "Creating…" else "Create stop") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Shows the printable marker sheet (ArUco + QR) for a stop and lets the user share it to print. */
@Composable
fun MarkerDialog(apiClient: ApiClient, stop: Destination, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(stop.id) {
        try {
            bytes = withContext(Dispatchers.IO) { apiClient.getService().getMarker(stop.id, "sheet").use { it.bytes() } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = ApiErrorParser.parse(e).message
        }
    }
    val bitmap = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Marker for ${stop.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Room ${stop.stop_room}. Print at full size (the ArUco square at least 12 cm), stick it flat at the stop where the rover's phone camera can see it.",
                    style = MaterialTheme.typography.bodySmall
                )
                when {
                    error != null -> Text(error!!, color = StatusRed)
                    bitmap == null -> CircularProgressIndicator()
                    else -> Image(
                        bitmap = bitmap, contentDescription = "Marker sheet for room ${stop.stop_room}",
                        contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().testTag("marker_image")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = bytes != null,
                onClick = { bytes?.let { shareMarker(context, stop, it) } },
                modifier = Modifier.testTag("marker_share")
            ) { Text("Share / print") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

private fun shareMarker(context: Context, stop: Destination, png: ByteArray) {
    val dir = File(context.cacheDir, "markers").apply { mkdirs() }
    val file = File(dir, "marker_room_${stop.stop_room ?: 0}.png").apply { writeBytes(png) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share marker").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
