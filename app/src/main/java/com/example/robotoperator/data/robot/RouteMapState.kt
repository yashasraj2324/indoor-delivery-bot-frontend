package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.MapEdge
import com.example.robotoperator.data.model.MapGraph
import com.example.robotoperator.data.model.MapNode
import com.example.robotoperator.data.model.MappedDestination
import com.example.robotoperator.data.model.MappingStatusResponse

/**
 * What the map shows between polls. Pure, so the Mode 1 buttons can be tested: Clear Map empties the canvas at
 * once (a poll that was already in flight cannot bring the old route back), Record Dock / Destination drop a
 * marker at once, and Stop keeps whatever the rover reports.
 */
object RouteMapState {
    /** How long a locally applied change outranks the backend's last (up to ~1 s old) telemetry. */
    const val HOLD_MS = 2500L

    fun cleared(st: MappingStatusResponse?): MappingStatusResponse? = st?.copy(
        graph = MapGraph(), path = emptyList(), destinations = emptyList(),
        mapping = st.mapping?.copy(path = emptyList(), waypoints = 0, edges = 0, destinations = emptyList())
    )

    /** A recorded dock/destination appears as a node (at the rover's pose) before the next telemetry has it. */
    fun withRecorded(st: MappingStatusResponse?, d: MappedDestination?): MappingStatusResponse? {
        if (st == null || d == null) return st
        val id = if (d.is_home) "dock" else d.name
        val node = MapNode(id, d.x, d.y, if (d.is_home) "dock" else "destination")
        val nodes = st.graph.nodes.filterNot { it.id == id } + node
        val dests = st.destinations.filterNot { it.id == d.id || it.name == d.name } + d
        return st.copy(graph = st.graph.copy(nodes = nodes), destinations = dests)
    }

    /**
     * Merge a fresh poll with what the operator just did. While [holdClear] is true an old route in the reply is
     * ignored (the rover has not applied the clear to telemetry yet); [pending] markers stay until the reply has them.
     */
    fun merge(fresh: MappingStatusResponse, holdClear: Boolean, pending: List<MappedDestination>): MappingStatusResponse {
        var out = if (holdClear && fresh.graph.nodes.isNotEmpty()) cleared(fresh)!! else fresh
        pending.forEach { d ->
            val id = if (d.is_home) "dock" else d.name
            if (out.graph.nodes.none { it.id == id }) out = withRecorded(out, d)!!
        }
        return out
    }
}
