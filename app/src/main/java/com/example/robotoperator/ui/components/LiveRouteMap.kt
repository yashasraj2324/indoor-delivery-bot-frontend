package com.example.robotoperator.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.model.MappedDestination
import com.example.robotoperator.data.model.MappingRules
import com.example.robotoperator.data.model.MappingStatusResponse
import com.example.robotoperator.data.robot.RouteMap
import com.example.robotoperator.data.robot.RouteMapState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// The exact colours of rover_console.py's canvas, card and legend.
private val CardBg = Color(0xFF151A23)
private val CardBorder = Color(0xFF263042)
private val MapBg = Color(0xFF0D1117)
private val EdgeSlate = Color(0xFF334155)
private val TrailTeal = Color(0xFF38B2AC)
private val DockGreen = Color(0xFF48BB78)
private val DestYellow = Color(0xFFECC94B)
private val WaypointBlue = Color(0xFF63B3ED)
private val ArrowRed = Color(0xFFF56565)
private val TextLight = Color(0xFFE2E8F0)
private val TextDim = Color(0xFF94A3B8)
private val TitleBlue = Color(0xFF90CDF4)

/**
 * One live map shared by the LIVE ROUTE & POSE card and the Mode 1 panel, so Clear Map / Record Dock /
 * Record Destination change the canvas at once instead of waiting for the next poll.
 */
class RouteMapController(private val apiClient: ApiClient, private val scope: CoroutineScope) {
    var robotId by mutableStateOf<String?>(null); private set
    var noRos2 by mutableStateOf(false); private set
    var status by mutableStateOf<MappingStatusResponse?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    private var holdClearUntil = 0L
    private val pending = ArrayList<Pair<MappedDestination, Long>>()

    private fun now() = System.currentTimeMillis()

    suspend fun resolveRobot() {
        if (robotId != null) return
        try {
            val ros2 = apiClient.getService().getMyRobots().firstOrNull { MappingRules.isRos2(it.platform) }
            robotId = ros2?.id; noRos2 = ros2 == null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = "Rover not found" }
    }

    suspend fun refresh() {
        val id = robotId ?: return
        try {
            val fresh = apiClient.getService().getMappingStatus(id)
            pending.removeAll { now() - it.second > RouteMapState.HOLD_MS }
            status = RouteMapState.merge(fresh, now() < holdClearUntil, pending.map { it.first })
            error = null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = "Map unavailable" }
    }

    /** Clear Map: the canvas is empty right now. */
    fun clearNow() {
        holdClearUntil = now() + RouteMapState.HOLD_MS; pending.clear()
        status = RouteMapState.cleared(status)
    }

    /** Record Dock / Record Destination: the marker is on the map right now. */
    fun recordedNow(d: MappedDestination?) {
        if (d == null) return
        pending += d to now()
        status = RouteMapState.withRecorded(status, d)
    }

    fun refreshSoon() { scope.launch { refresh() } }
}

/** Polls every [intervalMs] while composed (~600 ms: driving and recording feel live, like :8090's 250 ms). */
@Composable
fun rememberRouteMapController(apiClient: ApiClient, intervalMs: Long = 600L): RouteMapController {
    val scope = rememberCoroutineScope()
    val controller = remember(apiClient) { RouteMapController(apiClient, scope) }
    LaunchedEffect(controller) {
        controller.resolveRobot()
        while (isActive) { controller.refresh(); delay(intervalMs) }
    }
    return controller
}

/** LIVE ROUTE & POSE, drawn exactly like rover_console.py (:8090): same colours, same +Y-up projection. */
@Composable
fun LiveRouteCard(
    controller: RouteMapController,
    mode: String?,
    safety: String?,
    modifier: Modifier = Modifier,
    height: Int = 300
) {
    val st = controller.status
    val recording = MappingRules.isRecording(st?.mapping)
    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp)).background(CardBg).padding(12.dp)
            .testTag("live_route_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("LIVE ROUTE & POSE", color = TitleBlue, style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
            Text(st?.map_name ?: st?.mapping?.map_name ?: "", color = TextDim, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        }
        RouteCanvas(st, Modifier.fillMaxWidth().height(height.dp).testTag("live_route_canvas"))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("▬ Map", color = Color(0xFF4A5568), fontSize = 11.sp)
            Text("▬ EKF / Live Pose", color = TrailTeal, fontSize = 11.sp)
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MapBg).padding(8.dp).testTag("live_route_status"),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val mono = androidx.compose.ui.text.font.FontFamily.Monospace
            Text(RouteMap.poseLine(st?.pose, mode, safety), color = TextLight, fontFamily = mono, fontSize = 12.sp,
                modifier = Modifier.testTag("live_route_pose_line"))
            Text(RouteMap.usLine(st?.us.orEmpty()), color = TextLight, fontFamily = mono, fontSize = 12.sp)
            Text(RouteMap.phaseLine(st, recording), color = TextLight, fontFamily = mono, fontSize = 12.sp)
        }
        val note = when {
            controller.error != null -> controller.error
            st != null && st.graph.nodes.isEmpty() -> "No recorded route on this map yet. Record one in Mode 1."
            st?.graph?.truncated == true -> "Large map: only part of the route is shown."
            else -> null
        }
        if (note != null) Text(note, color = TextDim, fontSize = 12.sp)
    }
}

@Composable
private fun RouteCanvas(st: MappingStatusResponse?, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(MapBg).border(1.dp, CardBorder, RoundedCornerShape(8.dp))) {
        val d = density
        val graph = st?.graph
        val b = if (st == null || graph == null) null else RouteMap.bounds(graph, st.path, st.pose)
        if (st == null || graph == null || b == null) return@Canvas
        val proj = RouteMap.Projection(b, size.width, size.height, 36f * d)
        RouteMap.segments(graph, proj).forEach { (a, c) ->
            drawLine(EdgeSlate, Offset(a.x, a.y), Offset(c.x, c.y), strokeWidth = 4f * d)
        }
        val trail = st.path.filter { it.size >= 2 }
        if (trail.size > 1) {
            val line = Path()
            trail.forEachIndexed { i, p -> val q = proj.px(p[0], p[1]); if (i == 0) line.moveTo(q.x, q.y) else line.lineTo(q.x, q.y) }
            drawPath(line, TrailTeal, style = Stroke(width = 2.5f * d))
        }
        val dests = RouteMap.destinationIds(st)
        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(226, 232, 240); textSize = 12f * d; isAntiAlias = true; typeface = android.graphics.Typeface.MONOSPACE
        }
        graph.nodes.forEach { n ->
            val q = proj.px(n.x, n.y)
            val col = when (RouteMap.styleOf(n, dests)) {
                RouteMap.NodeStyle.DOCK -> DockGreen; RouteMap.NodeStyle.DESTINATION -> DestYellow; RouteMap.NodeStyle.WAYPOINT -> WaypointBlue
            }
            drawCircle(col, radius = 6f * d, center = Offset(q.x, q.y))
            // keep the label inside the canvas: flip it to the left of the dot near the right edge
            val text = RouteMap.label(n)
            val w = paint.measureText(text)
            val tx = if (q.x + 8f * d + w > size.width) (q.x - 8f * d - w).coerceAtLeast(2f) else q.x + 8f * d
            drawContext.canvas.nativeCanvas.drawText(text, tx, (q.y + 4f * d).coerceIn(12f * d, size.height - 2f * d), paint)
        }
        val pose = st.pose
        if (pose != null && pose.size >= 3) {
            val t = RouteMap.arrow(proj.px(pose[0], pose[1]), pose[2], d)
            drawPath(Path().apply { moveTo(t[0].x, t[0].y); lineTo(t[1].x, t[1].y); lineTo(t[2].x, t[2].y); close() }, ArrowRed)
        }
    }
}
