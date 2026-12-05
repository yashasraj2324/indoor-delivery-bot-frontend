package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.RouteMap

/**
 * Rules for destinations that are stops on a recorded route. Kept free of Android types so they are
 * unit tested on the JVM and mirror the backend's booking checks (STOP_NOT_RECORDED, STOP_NEEDS_FIRMWARE).
 */
object StopRules {
    const val ROUTE_END = "route_end"
    const val INTERMEDIATE = "intermediate"
    const val UNRECORDED = "unrecorded"

    fun isStop(destination: Destination): Boolean = destination.stop_room != null

    /** Why this destination cannot be booked right now, or null when it can. */
    fun blockedReason(destination: Destination, multiStop: Boolean): String? = when (destination.stop_state) {
        UNRECORDED -> "Not recorded yet. Record a route that passes this marker."
        INTERMEDIATE ->
            if (multiStop) null else "Mid-route stop: needs the rover firmware update."
        else -> null
    }

    fun isDeliverable(destination: Destination, multiStop: Boolean): Boolean =
        blockedReason(destination, multiStop) == null

    /** Short line for a destination card, e.g. "STOP 2 - ROOM 102 - MARKER 102". */
    fun stopLine(destination: Destination): String? {
        val room = destination.stop_room ?: return null
        return buildString {
            destination.stop_order?.let { append("STOP ${it + 1} - ") }
            append("ROOM $room")
            destination.marker_id?.let { append(" - MARKER $it") }
        }
    }

    fun stateLabel(state: String?): String? = when (state) {
        ROUTE_END -> "ROUTE END"
        INTERMEDIATE -> "MID-ROUTE"
        UNRECORDED -> "NOT RECORDED"
        else -> null
    }

    /** Destinations grouped by route slot (stops in recorded order); non-route destinations come last. */
    fun grouped(destinations: List<Destination>): List<Pair<Int?, List<Destination>>> {
        val bySlot = destinations.groupBy { it.route_slot }
        val slots = bySlot.keys.filterNotNull().sorted()
        val out = slots.map { slot ->
            slot to bySlot.getValue(slot).sortedWith(compareBy({ it.stop_order ?: Int.MAX_VALUE }, { it.name }))
        }
        return if (bySlot.containsKey(null)) out + (null to bySlot.getValue(null)) else out
    }

    /**
     * Markers passed so far in this recording. The firmware keeps each marker once per route, so a
     * room seen again, the dock (0) and "nothing seen" (-1) add nothing.
     */
    fun notePassedRoom(passed: List<Int>, room: Int): List<Int> =
        if (room > 0 && room !in passed) passed + room else passed

    /** Text for the delivery detail line; null when there is nothing to say yet. */
    fun markerCheckText(check: String?): String? = when (check) {
        "VERIFIED" -> "Marker seen by the camera"
        "NOT_SEEN" -> "Marker not seen by the camera - check the rover is at the right place"
        "SKIPPED" -> "Marker check skipped (no camera frame or no marker)"
        else -> null
    }

    /** Polyline and stop positions scaled into a w x h box, y flipped so "forward" points up. */
    fun fitToBox(maps: List<RouteMap>, width: Float, height: Float, pad: Float = 16f): Fit {
        val points = maps.flatMap { m -> m.path.mapNotNull { p -> if (p.size >= 2) p[0] to p[1] else null } }
        if (points.isEmpty() || width <= 2 * pad || height <= 2 * pad) return Fit(1f, 0f, 0f, height)
        val minX = points.minOf { it.first }
        val maxX = points.maxOf { it.first }
        val minY = points.minOf { it.second }
        val maxY = points.maxOf { it.second }
        val spanX = (maxX - minX).coerceAtLeast(1.0)
        val spanY = (maxY - minY).coerceAtLeast(1.0)
        val scale = minOf((width - 2 * pad) / spanX, (height - 2 * pad) / spanY).toFloat()
        return Fit(scale, (pad - minX * scale).toFloat(), (pad - minY * scale).toFloat(), height)
    }

    /** Maps a point in centimetres to canvas pixels using [fit]. */
    class Fit(val scale: Float, val offsetX: Float, val offsetY: Float, val height: Float) {
        fun x(cm: Double): Float = (cm * scale).toFloat() + offsetX
        fun y(cm: Double): Float = height - ((cm * scale).toFloat() + offsetY)
    }
}
