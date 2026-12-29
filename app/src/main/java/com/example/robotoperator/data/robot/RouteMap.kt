package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.MapEdge
import com.example.robotoperator.data.model.MapGraph
import com.example.robotoperator.data.model.MapNode
import com.example.robotoperator.data.model.MappingStatusResponse
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A point in canvas pixels. */
data class PxPoint(val x: Float, val y: Float)

/** World bounds (metres), already widened by the same 0.5 m margin the web console uses. */
data class WorldBounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double)

/**
 * The LIVE ROUTE & POSE drawing maths, ported 1:1 from `draw()` in rover_console.py (:8090) so the app and the
 * web page show the same picture. Pure (no Compose) so it is unit tested.
 *
 * World +Y points UP on screen: `screenY = h - oy - (y - minY) * scale`. The heading triangle is the web page's
 * (12,0) (-8,-7) (-8,7) rotated by -theta.
 */
object RouteMap {
    const val BOUNDS_MARGIN_M = 0.5
    const val MIN_SPAN_M = 1.0

    /** All graph nodes, the live trail and the pose, +/- 0.5 m. Null when there is nothing to draw. */
    fun bounds(graph: MapGraph, path: List<List<Double>>, pose: List<Double>?): WorldBounds? {
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        graph.nodes.forEach { xs += it.x; ys += it.y }
        path.forEach { if (it.size >= 2) { xs += it[0]; ys += it[1] } }
        if (pose != null && pose.size >= 2) { xs += pose[0]; ys += pose[1] }
        if (xs.isEmpty()) return null
        return WorldBounds(xs.min() - BOUNDS_MARGIN_M, ys.min() - BOUNDS_MARGIN_M, xs.max() + BOUNDS_MARGIN_M, ys.max() + BOUNDS_MARGIN_M)
    }

    /** World -> pixels for a canvas of [w] x [h] with [pad] on every side; one scale for both axes, map centred. */
    class Projection(private val b: WorldBounds, private val w: Float, private val h: Float, pad: Float) {
        private val dx = b.maxX - b.minX
        private val dy = b.maxY - b.minY
        private val span = max(max(dx, dy), MIN_SPAN_M)
        val scale: Float = min((w - 2 * pad) / span.toFloat(), (h - 2 * pad) / span.toFloat())
        private val ox = (w - (dx * scale).toFloat()) / 2f
        private val oy = (h - (dy * scale).toFloat()) / 2f

        fun px(x: Double, y: Double) = PxPoint(
            ox + ((x - b.minX) * scale).toFloat(),
            h - oy - ((y - b.minY) * scale).toFloat()          // world +Y is UP on the screen
        )
    }

    /** The heading triangle: tip 12, rear corners (-8, -/+7), rotated by -theta (y down), times [k] pixels per unit. */
    fun arrow(centre: PxPoint, theta: Double, k: Float = 1f): List<PxPoint> {
        val c = cos(theta); val s = sin(theta)
        fun v(x: Float, y: Float) = PxPoint(
            centre.x + (x * c + y * s).toFloat() * k,
            centre.y + (-x * s + y * c).toFloat() * k
        )
        return listOf(v(12f, 0f), v(-8f, -7f), v(-8f, 7f))
    }

    /** Edges whose two nodes exist, as pixel segments. Unknown ids are skipped, never drawn to (0,0). */
    fun segments(graph: MapGraph, proj: Projection): List<Pair<PxPoint, PxPoint>> {
        val byId = graph.nodes.associateBy { it.id }
        return graph.edges.mapNotNull { e: MapEdge ->
            val a = byId[e.u] ?: return@mapNotNull null
            val b = byId[e.v] ?: return@mapNotNull null
            proj.px(a.x, a.y) to proj.px(b.x, b.y)
        }
    }

    enum class NodeStyle { DOCK, DESTINATION, WAYPOINT }

    /** Dock green, a recorded destination yellow, everything else (wp_*) blue. */
    fun styleOf(n: MapNode, destinationIds: Set<String> = emptySet()): NodeStyle {
        val kind = n.kind.lowercase()
        return when {
            n.id == "dock" || kind == "dock" || kind == "home" -> NodeStyle.DOCK
            n.id in destinationIds || kind == "destination" || kind == "dest" -> NodeStyle.DESTINATION
            else -> NodeStyle.WAYPOINT
        }
    }

    /** The web page's marker label: `room_101(1.20,-0.40)`. */
    fun label(n: MapNode) = "%s(%.2f,%.2f)".format(n.id, n.x, n.y)

    /** Ids the web page colours yellow: the saved destinations. */
    fun destinationIds(st: MappingStatusResponse?): Set<String> =
        (st?.destinations.orEmpty().map { it.name } + st?.mapping?.destinations.orEmpty().map { it.name } +
            st?.destinations.orEmpty().map { it.id }).toSet()

    /** "Pose: (1.20, -0.40, 90.0°) | AUTONOMOUS | SAFE" */
    fun poseLine(pose: List<Double>?, mode: String?, safety: String?): String {
        val p = if (pose != null && pose.size >= 3)
            "(%.2f, %.2f, %.1f°)".format(pose[0], pose[1], pose[2] * 180.0 / PI) else "(no pose)"
        return "Pose: $p | ${mode?.ifBlank { null } ?: "--"} | ${safety?.ifBlank { null } ?: "--"}"
    }

    /** "US [F,L,R]: [1.20, inf, 0.50]" - the web page prints a missing echo as inf. */
    fun usLine(us: List<Double?>): String =
        "US [F,L,R]: [" + (if (us.isEmpty()) "--" else us.joinToString(", ") { if (it == null) "inf" else "%.2f".format(it) }) + "]"

    /** Mode 1 progress while recording, otherwise "Mode2: PHASE | Goal: id | Rem: m" like the web page. */
    fun phaseLine(st: MappingStatusResponse?, recording: Boolean): String {
        if (recording) return "Mode1: recording ${st?.mapping?.waypoints ?: 0} waypoints, ${st?.mapping?.edges ?: 0} edges"
        val d = st?.delivery
        return "Mode2: ${d?.phase?.ifBlank { null } ?: "IDLE"} | Goal: ${d?.goal_id?.ifBlank { null } ?: "-"} | " +
            "Rem: ${d?.dist_remaining_m?.let { "%.1f".format(it) } ?: "-"}"
    }
}
