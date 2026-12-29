package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.MapEdge
import com.example.robotoperator.data.model.MapGraph
import com.example.robotoperator.data.model.MapNode
import com.example.robotoperator.data.model.MappedDestination
import com.example.robotoperator.data.model.MappingLive
import com.example.robotoperator.data.model.MappingStatusResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Mode 1 buttons change the map at once, not at the next poll. */
class RouteMapStateTest {
    private val full = MappingStatusResponse(
        connected = true,
        mapping = MappingLive(mode = "mode1_running", waypoints = 2, edges = 1, path = listOf(listOf(0.0, 0.0))),
        graph = MapGraph(listOf(MapNode("dock", 0.0, 0.0, "dock"), MapNode("wp_1", 1.0, 0.0)), listOf(MapEdge("dock", "wp_1"))),
        path = listOf(listOf(0.0, 0.0), listOf(1.0, 0.0)),
        pose = listOf(1.0, 0.0, 0.0),
        destinations = listOf(MappedDestination("d1", "dock", 0.0, 0.0, is_home = true))
    )

    @Test fun clearMapEmptiesTheCanvasButKeepsPoseAndConnection() {
        val c = RouteMapState.cleared(full)!!
        assertTrue(c.graph.nodes.isEmpty() && c.graph.edges.isEmpty() && c.path.isEmpty() && c.destinations.isEmpty())
        assertEquals(0, c.mapping!!.waypoints); assertEquals(listOf(1.0, 0.0, 0.0), c.pose); assertTrue(c.connected)
    }

    @Test fun aPollThatWasInFlightCannotBringTheClearedRouteBack() {
        val held = RouteMapState.merge(full, holdClear = true, pending = emptyList())
        assertTrue(held.graph.nodes.isEmpty() && held.path.isEmpty())
        assertEquals(2, RouteMapState.merge(full, holdClear = false, pending = emptyList()).graph.nodes.size)   // later polls win
    }

    @Test fun recordDockAndDestinationAppearAtOnce() {
        val empty = RouteMapState.cleared(full)
        val withDock = RouteMapState.withRecorded(empty, MappedDestination("d1", "dock", 0.0, 0.0, is_home = true))!!
        assertEquals(listOf("dock"), withDock.graph.nodes.map { it.id }); assertEquals("dock", withDock.graph.nodes[0].kind)
        val both = RouteMapState.withRecorded(withDock, MappedDestination("d2", "room_101", 3.0, 1.0))!!
        assertEquals(listOf("dock", "room_101"), both.graph.nodes.map { it.id })
        assertEquals("destination", both.graph.nodes[1].kind)
        assertTrue("room_101" in RouteMap.destinationIds(both))          // so it is drawn yellow
        assertEquals(2, RouteMapState.withRecorded(both, MappedDestination("d2", "room_101", 3.0, 1.0))!!.graph.nodes.size)  // no duplicate
    }

    @Test fun aRecordedMarkerSurvivesAPollThatDoesNotHaveItYet() {
        val stale = full.copy(graph = MapGraph(listOf(MapNode("dock", 0.0, 0.0, "dock"))))
        val merged = RouteMapState.merge(stale, false, listOf(MappedDestination("d2", "room_101", 3.0, 1.0)))
        assertEquals(listOf("dock", "room_101"), merged.graph.nodes.map { it.id })
    }

    @Test fun stopKeepsTheSavedRouteVisible() {
        val stopped = full.copy(mapping = full.mapping!!.copy(mode = "mode2_idle"))
        val merged = RouteMapState.merge(stopped, holdClear = false, pending = emptyList())
        assertEquals(2, merged.graph.nodes.size); assertEquals(2, merged.path.size)
    }
}
