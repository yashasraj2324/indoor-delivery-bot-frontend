package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.MapEdge
import com.example.robotoperator.data.model.MapGraph
import com.example.robotoperator.data.model.MapNode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A point in canvas pixels. */
data class PxPoint(val x: Float, val y: Float)

/** World bounds (metres). */
data class WorldBounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double)

/**
 * Pure maths for the LIVE ROUTE & POSE card, kept out of Compose so it is unit tested: fit the recorded graph
 * and the live pose into the canvas with padding, flip y (world y points up, canvas y points down) and build
 * the heading triangle.
 */
object RouteMap {
    /** Smallest span drawn, so a single point (or a straight line) does not zoom to infinity. */
    const val MIN_SPAN_M = 2.0

    fun bounds(graph: MapGraph, path: List<List<Double>>, pose: List<Double>?): WorldBounds? {
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        graph.nodes.forEach { xs += it.x; ys += it.y }
        path.forEach { if (it.size >= 2) { xs += it[0]; ys += it[1] } }
        if (pose != null && pose.size >= 2) { xs += pose[0]; ys += pose[1] }
        if (xs.isEmpty()) return null
        return WorldBounds(xs.min(), ys.min(), xs.max(), ys.max())
    }

    /** World -> pixels for a canvas of [w] x [h] with [pad] on every side; the aspect ratio is kept and the map centred. */
    class Projection(b: WorldBounds, private val w: Float, private val h: Float, private val pad: Float) {
        private val spanX = max(b.maxX - b.minX, MIN_SPAN_M)
        private val spanY = max(b.maxY - b.minY, MIN_SPAN_M)
        val scale: Float = min(max(w - 2 * pad, 1f) / spanX.toFloat(), max(h - 2 * pad, 1f) / spanY.toFloat())
        private val cx = (b.minX + b.maxX) / 2.0
        private val cy = (b.minY + b.maxY) / 2.0

        fun px(x: Double, y: Double) = PxPoint(
            w / 2f + ((x - cx) * scale).toFloat(),
            h / 2f - ((y - cy) * scale).toFloat()      // world y up -> canvas y down
        )
    }

    /**
     * The heading arrow: tip [size] ahead of [centre] along [theta], two rear corners behind it.
     * theta is the world heading in radians (0 = +x, counter-clockwise), so on screen y is flipped.
     */
    fun arrow(centre: PxPoint, theta: Double, size: Float): List<PxPoint> {
        fun at(angle: Double, r: Float) = PxPoint(centre.x + (cos(angle) * r).toFloat(), centre.y - (sin(angle) * r).toFloat())
        return listOf(at(theta, size), at(theta + 2.45, size * 0.75f), at(theta - 2.45, size * 0.75f))
    }

    /** Edges whose two nodes exist, as pixel segments. Unknown ids are skipped, never drawn as lines to 0,0. */
    fun segments(graph: MapGraph, proj: Projection): List<Pair<PxPoint, PxPoint>> {
        val byId = graph.nodes.associateBy { it.id }
        return graph.edges.mapNotNull { e: MapEdge ->
            val a = byId[e.u] ?: return@mapNotNull null
            val b = byId[e.v] ?: return@mapNotNull null
            proj.px(a.x, a.y) to proj.px(b.x, b.y)
        }
    }

    enum class NodeStyle { DESTINATION, WAYPOINT }

    /** Dock and destinations are the yellow, labelled dots; everything else (wp_*) is a blue waypoint. */
    fun styleOf(n: MapNode): NodeStyle {
        val kind = n.kind.lowercase()
        return if (kind == "dock" || kind == "home" || kind == "destination" || kind == "dest") NodeStyle.DESTINATION
        else if (n.id.startsWith("wp_") || kind == "waypoint") NodeStyle.WAYPOINT
        else NodeStyle.DESTINATION
    }

    /** "Pose: (1.20, -0.40, 90.0°) | AUTONOMOUS | SAFE" */
    fun poseLine(pose: List<Double>?, mode: String?, safety: String?): String {
        val p = if (pose != null && pose.size >= 3)
            "(%.2f, %.2f, %.1f°)".format(pose[0], pose[1], pose[2] * 180.0 / PI) else "(no pose)"
        return "Pose: $p | ${mode?.ifBlank { null } ?: "--"} | ${safety?.ifBlank { null } ?: "--"}"
    }
}
