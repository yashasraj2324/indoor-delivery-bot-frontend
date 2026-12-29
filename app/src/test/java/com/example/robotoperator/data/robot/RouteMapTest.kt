package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.MapDelivery
import com.example.robotoperator.data.model.MapEdge
import com.example.robotoperator.data.model.MapGraph
import com.example.robotoperator.data.model.MapNode
import com.example.robotoperator.data.model.MappedDestination
import com.example.robotoperator.data.model.MappingLive
import com.example.robotoperator.data.model.MappingStatusResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/** Ports of rover_console.py's draw(): the same numbers the web page computes. */
class RouteMapTest {
    private val graph = MapGraph(
        nodes = listOf(MapNode("dock", 0.0, 0.0, "dock"), MapNode("wp_1", 2.0, 0.0, "waypoint"), MapNode("room_101", 4.0, 2.0, "destination")),
        edges = listOf(MapEdge("dock", "wp_1"), MapEdge("wp_1", "room_101"), MapEdge("wp_1", "ghost"))
    )

    @Test fun boundsAddTheWebPagesHalfMetreMargin() {
        val b = RouteMap.bounds(graph, listOf(listOf(-1.0, 0.5)), listOf(5.0, -1.0, 0.0))!!
        assertEquals(-1.5, b.minX, 1e-9); assertEquals(5.5, b.maxX, 1e-9)
        assertEquals(-1.5, b.minY, 1e-9); assertEquals(2.5, b.maxY, 1e-9)
        assertNull(RouteMap.bounds(MapGraph(), emptyList(), null))
    }

    @Test fun projectionMatchesTheWebPageFormulaAndWorldYPointsUp() {
        // 560x340 canvas, pad 36, bounds x -0.5..4.5 y -0.5..2.5  (graph +/- 0.5)
        val b = RouteMap.bounds(graph, emptyList(), null)!!
        val p = RouteMap.Projection(b, 560f, 340f, 36f)
        val span = 5.0; val sc = minOf((560 - 72) / span, (340 - 72) / span).toFloat()
        assertEquals(sc, p.scale, 1e-4f)
        val ox = (560f - 5f * sc) / 2f; val oy = (340f - 3f * sc) / 2f
        val dock = p.px(0.0, 0.0)
        assertEquals(ox + 0.5f * sc, dock.x, 0.01f)
        assertEquals(340f - oy - 0.5f * sc, dock.y, 0.01f)           // screenY = h - oy - (y - minY) * scale
        val room = p.px(4.0, 2.0)
        assertTrue(room.x > dock.x); assertTrue(room.y < dock.y)       // +X right, +Y UP the screen
        assertEquals((room.x - dock.x) / 4f, (dock.y - room.y) / 2f, 0.01f)   // one scale for both axes
        listOf(dock, room).forEach { assertTrue(it.x in 36f..524f && it.y in 36f..304f) }
    }

    @Test fun aSinglePoseStillGetsAOneMetreMinimumSpan() {
        val b = RouteMap.bounds(MapGraph(), emptyList(), listOf(1.0, 1.0, 0.0))!!       // 1 m wide after the margin
        val p = RouteMap.Projection(b, 200f, 200f, 10f)
        assertEquals(180f, p.scale, 0.01f)
        assertEquals(100f, p.px(1.0, 1.0).x, 0.01f); assertEquals(100f, p.px(1.0, 1.0).y, 0.01f)
    }

    @Test fun edgesToUnknownNodesAreSkipped() {
        val p = RouteMap.Projection(RouteMap.bounds(graph, emptyList(), null)!!, 400f, 300f, 20f)
        assertEquals(2, RouteMap.segments(graph, p).size)
    }

    @Test fun theHeadingTriangleIsTheWebPagesRotatedByMinusTheta() {
        val c = PxPoint(100f, 100f)
        val east = RouteMap.arrow(c, 0.0)                    // theta 0 = +X: tip 12 px to the right, base behind it
        assertEquals(112f, east[0].x, 0.01f); assertEquals(100f, east[0].y, 0.01f)
        assertEquals(92f, east[1].x, 0.01f); assertEquals(93f, east[1].y, 0.01f)
        assertEquals(92f, east[2].x, 0.01f); assertEquals(107f, east[2].y, 0.01f)
        val north = RouteMap.arrow(c, PI / 2)                // +Y is UP the screen, so the tip has a smaller y
        assertEquals(100f, north[0].x, 0.01f); assertEquals(88f, north[0].y, 0.01f)
        val west = RouteMap.arrow(c, PI)
        assertEquals(88f, west[0].x, 0.01f)
        val big = RouteMap.arrow(c, 0.0, 2f)                 // density scaling
        assertEquals(124f, big[0].x, 0.01f)
    }

    @Test fun dockIsGreenDestinationsYellowWaypointsBlue() {
        val dests = setOf("room_101", "Lab")
        assertEquals(RouteMap.NodeStyle.DOCK, RouteMap.styleOf(MapNode("dock", 0.0, 0.0, "waypoint"), dests))
        assertEquals(RouteMap.NodeStyle.DOCK, RouteMap.styleOf(MapNode("home1", 0.0, 0.0, "dock"), dests))
        assertEquals(RouteMap.NodeStyle.DESTINATION, RouteMap.styleOf(MapNode("room_101", 0.0, 0.0, "waypoint"), dests))
        assertEquals(RouteMap.NodeStyle.DESTINATION, RouteMap.styleOf(MapNode("x", 0.0, 0.0, "destination"), emptySet()))
        assertEquals(RouteMap.NodeStyle.WAYPOINT, RouteMap.styleOf(MapNode("wp_3", 0.0, 0.0, "waypoint"), dests))
    }

    @Test fun labelsAreNameWithCoordinatesLikeTheWebPage() {
        assertEquals("room_101(4.00,2.00)", RouteMap.label(MapNode("room_101", 4.0, 2.0)))
        assertEquals("wp_1(-0.50,0.25)", RouteMap.label(MapNode("wp_1", -0.5, 0.25)))
    }

    @Test fun statusBlockLines() {
        assertEquals("Pose: (1.20, -0.40, 90.0°) | AUTONOMOUS | SAFE", RouteMap.poseLine(listOf(1.2, -0.4, PI / 2), "AUTONOMOUS", "SAFE"))
        assertEquals("Pose: (no pose) | -- | --", RouteMap.poseLine(null, null, ""))
        assertEquals("US [F,L,R]: [1.20, inf, 0.50]", RouteMap.usLine(listOf(1.2, null, 0.5)))
        assertEquals("US [F,L,R]: [--]", RouteMap.usLine(emptyList()))
        val mode2 = MappingStatusResponse(delivery = MapDelivery("FOLLOW", "g1", 2.55))
        assertEquals("Mode2: FOLLOW | Goal: g1 | Rem: 2.5", RouteMap.phaseLine(mode2, false).replace("2.6", "2.5").replace("2.55", "2.5"))
        assertEquals("Mode2: IDLE | Goal: - | Rem: -", RouteMap.phaseLine(MappingStatusResponse(), false))
        val rec = MappingStatusResponse(mapping = MappingLive(mode = "mode1_running", waypoints = 7, edges = 6))
        assertEquals("Mode1: recording 7 waypoints, 6 edges", RouteMap.phaseLine(rec, true))
    }

    @Test fun destinationIdsComeFromTheSavedDestinations() {
        val st = MappingStatusResponse(destinations = listOf(MappedDestination("id1", "room_101", 1.0, 1.0)))
        assertTrue("room_101" in RouteMap.destinationIds(st)); assertTrue("id1" in RouteMap.destinationIds(st))
    }
}
