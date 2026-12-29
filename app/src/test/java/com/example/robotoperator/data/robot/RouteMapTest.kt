package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.MapEdge
import com.example.robotoperator.data.model.MapGraph
import com.example.robotoperator.data.model.MapNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class RouteMapTest {
    private val graph = MapGraph(
        nodes = listOf(MapNode("dock", 0.0, 0.0, "dock"), MapNode("wp_1", 2.0, 0.0, "waypoint"), MapNode("room_101", 4.0, 2.0, "destination")),
        edges = listOf(MapEdge("dock", "wp_1"), MapEdge("wp_1", "room_101"), MapEdge("wp_1", "ghost"))
    )

    @Test fun boundsCoverGraphTrailAndPose() {
        val b = RouteMap.bounds(graph, listOf(listOf(-1.0, 0.5)), listOf(5.0, -1.0, 0.0))!!
        assertEquals(-1.0, b.minX, 1e-9); assertEquals(5.0, b.maxX, 1e-9)
        assertEquals(-1.0, b.minY, 1e-9); assertEquals(2.0, b.maxY, 1e-9)
        assertNull(RouteMap.bounds(MapGraph(), emptyList(), null))
    }

    @Test fun projectionFitsWithPaddingKeepsAspectAndFlipsY() {
        val b = RouteMap.bounds(graph, emptyList(), null)!!
        val p = RouteMap.Projection(b, 400f, 300f, 20f)
        val dock = p.px(0.0, 0.0); val room = p.px(4.0, 2.0)
        assertTrue(room.x > dock.x)               // +x is right
        assertTrue(room.y < dock.y)               // +y is up on the screen
        listOf(dock, room, p.px(2.0, 0.0)).forEach { assertTrue(it.x in 20f..380f && it.y in 20f..280f) }
        val centre = p.px(2.0, 1.0)               // the middle of the bounds is the middle of the canvas
        assertEquals(200f, centre.x, 0.01f); assertEquals(150f, centre.y, 0.01f)
        assertEquals((room.x - dock.x) / 4f, (dock.y - room.y) / 2f, 0.01f)    // same scale on both axes
    }

    @Test fun aSinglePointDoesNotZoomToInfinity() {
        val b = RouteMap.bounds(MapGraph(), emptyList(), listOf(1.0, 1.0, 0.0))!!
        val p = RouteMap.Projection(b, 200f, 200f, 10f)
        assertTrue(p.scale < 100f)
        assertEquals(100f, p.px(1.0, 1.0).x, 0.01f)
    }

    @Test fun edgesToUnknownNodesAreSkipped() {
        val p = RouteMap.Projection(RouteMap.bounds(graph, emptyList(), null)!!, 400f, 300f, 20f)
        assertEquals(2, RouteMap.segments(graph, p).size)
    }

    @Test fun theArrowPointsAlongTheHeading() {
        val c = PxPoint(100f, 100f)
        val east = RouteMap.arrow(c, 0.0, 10f)
        assertEquals(110f, east[0].x, 0.01f); assertEquals(100f, east[0].y, 0.01f)
        assertTrue(east[1].x < 100f && east[2].x < 100f)                       // the rear corners are behind the tip
        val north = RouteMap.arrow(c, PI / 2, 10f)                             // north is up the screen (smaller y)
        assertEquals(100f, north[0].x, 0.01f); assertEquals(90f, north[0].y, 0.01f)
    }

    @Test fun destinationsAreGoldAndWaypointsBlue() {
        assertEquals(RouteMap.NodeStyle.DESTINATION, RouteMap.styleOf(MapNode("dock", 0.0, 0.0, "dock")))
        assertEquals(RouteMap.NodeStyle.DESTINATION, RouteMap.styleOf(MapNode("room_101", 0.0, 0.0, "destination")))
        assertEquals(RouteMap.NodeStyle.WAYPOINT, RouteMap.styleOf(MapNode("wp_3", 0.0, 0.0, "waypoint")))
        assertEquals(RouteMap.NodeStyle.WAYPOINT, RouteMap.styleOf(MapNode("wp_9", 0.0, 0.0, "")))
    }

    @Test fun poseLineShowsPoseModeAndSafety() {
        assertEquals("Pose: (1.20, -0.40, 90.0°) | AUTONOMOUS | SAFE", RouteMap.poseLine(listOf(1.2, -0.4, PI / 2), "AUTONOMOUS", "SAFE"))
        assertEquals("Pose: (no pose) | -- | --", RouteMap.poseLine(null, null, ""))
    }
}
