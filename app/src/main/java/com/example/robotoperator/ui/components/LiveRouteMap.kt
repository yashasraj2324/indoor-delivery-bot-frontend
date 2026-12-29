package com.example.robotoperator.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.model.MappingStatusResponse
import com.example.robotoperator.data.robot.RouteMap
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Radius
import com.example.ui.theme.SmartMateType
import com.example.ui.theme.Spacing
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val MapBg = Color(0xFF0B1220)
private val EdgeSlate = Color(0xFF64748B)
private val DestGold = Color(0xFFFACC15)
private val WaypointBlue = Color(0xFF3B82F6)
private val TrailTeal = Color(0xFF2DD4BF)
private val ArrowCoral = Color(0xFFF87171)

/**
 * LIVE ROUTE & POSE: the active map's recorded route graph with the live pose trail and a heading arrow,
 * like the rover console's page. Polls the backend's mapping status (admin endpoint), so it shows the same
 * map idle, in Mode 1 and in Mode 2.
 */
@Composable
fun LiveRouteCard(
    apiClient: ApiClient,
    robotId: String?,
    mode: String?,
    safety: String?,
    modifier: Modifier = Modifier,
    height: Int = 260
) {
    var status by remember { mutableStateOf<MappingStatusResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(robotId) {
        while (true) {
            if (!robotId.isNullOrBlank()) {
                try { status = apiClient.getService().getMappingStatus(robotId); error = null }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { error = "Map unavailable" }
            }
            delay(1500)
        }
    }
    val st = status
    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.md))
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md)).background(PureWhite).testTag("live_route_card"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("LIVE ROUTE & POSE", style = SmartMateType.labelMono, color = TextSecondary)
            Text(st?.map_name ?: st?.mapping?.map_name ?: "", style = SmartMateType.monoSm, color = TextSecondary)
        }
        RouteCanvas(st, Modifier.fillMaxWidth().height(height.dp).testTag("live_route_canvas"))
        Text(
            RouteMap.poseLine(st?.pose, mode, safety),
            style = SmartMateType.monoSm, color = TextSecondary,
            modifier = Modifier.padding(horizontal = Spacing.md).testTag("live_route_pose_line")
        )
        val note = when {
            error != null -> error
            st != null && st.graph.nodes.isEmpty() -> "No recorded route on this map yet. Record one in Mode 1."
            st?.graph?.truncated == true -> "Large map: only part of the route is shown."
            else -> null
        }
        Text(note ?: " ", style = SmartMateType.bodySm, color = TextSecondary,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs))
    }
}

@Composable
private fun RouteCanvas(st: MappingStatusResponse?, modifier: Modifier) {
    Canvas(modifier.background(MapBg)) {
        val graph = st?.graph ?: return@Canvas
        val b = RouteMap.bounds(graph, st.path, st.pose) ?: return@Canvas
        val proj = RouteMap.Projection(b, size.width, size.height, 36.dp.toPx())
        RouteMap.segments(graph, proj).forEach { (a, c) ->
            drawLine(EdgeSlate, Offset(a.x, a.y), Offset(c.x, c.y), strokeWidth = 2.dp.toPx())
        }
        if (st.path.size >= 2) {
            val trail = Path()
            st.path.filter { it.size >= 2 }.forEachIndexed { i, p ->
                val q = proj.px(p[0], p[1]); if (i == 0) trail.moveTo(q.x, q.y) else trail.lineTo(q.x, q.y)
            }
            drawPath(trail, TrailTeal, style = Stroke(width = 2.5.dp.toPx()))
        }
        val label = android.graphics.Paint().apply { color = android.graphics.Color.rgb(226, 232, 240); textSize = 11.dp.toPx(); isAntiAlias = true }
        graph.nodes.forEach { n ->
            val q = proj.px(n.x, n.y)
            val dest = RouteMap.styleOf(n) == RouteMap.NodeStyle.DESTINATION
            drawCircle(if (dest) DestGold else WaypointBlue, radius = if (dest) 6.dp.toPx() else 4.dp.toPx(), center = Offset(q.x, q.y))
            if (dest) drawContext.canvas.nativeCanvas.drawText(n.id, q.x + 9.dp.toPx(), q.y - 6.dp.toPx(), label)
        }
        val pose = st.pose
        if (pose != null && pose.size >= 3) {
            val tri = RouteMap.arrow(proj.px(pose[0], pose[1]), pose[2], 11.dp.toPx())
            val path = Path().apply { moveTo(tri[0].x, tri[0].y); lineTo(tri[1].x, tri[1].y); lineTo(tri[2].x, tri[2].y); close() }
            drawPath(path, ArrowCoral)
        }
    }
}

