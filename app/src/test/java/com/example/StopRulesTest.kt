package com.example

import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.RouteMap
import com.example.robotoperator.data.model.RouteMapStop
import com.example.robotoperator.data.model.RoverCapabilities
import com.example.robotoperator.data.robot.StopRules
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StopRulesTest {
    private fun stop(id: String, room: Int?, order: Int?, state: String?, slot: Int? = 2, name: String = id) =
        Destination(
            id = id, name = name, x = 0.0, y = 0.0, route_slot = slot,
            stop_room = room, stop_order = order, marker_id = room, stop_state = state
        )

    @Test
    fun routeEndIsAlwaysDeliverable() {
        val end = stop("end", 23, 2, StopRules.ROUTE_END)
        assertNull(StopRules.blockedReason(end, multiStop = false))
        assertTrue(StopRules.isDeliverable(end, multiStop = false))
    }

    @Test
    fun midRouteStopNeedsTheFirmwareCapability() {
        val mid = stop("mid", 21, 0, StopRules.INTERMEDIATE)
        assertFalse(StopRules.isDeliverable(mid, multiStop = false))
        assertTrue(StopRules.blockedReason(mid, multiStop = false)!!.contains("firmware"))
        assertTrue(StopRules.isDeliverable(mid, multiStop = true))
    }

    @Test
    fun unrecordedStopIsNeverDeliverable() {
        val planned = stop("planned", 500, null, StopRules.UNRECORDED, slot = null)
        assertFalse(StopRules.isDeliverable(planned, multiStop = true))
        assertTrue(StopRules.blockedReason(planned, multiStop = true)!!.contains("Not recorded"))
    }

    @Test
    fun plainRouteDestinationIsUnaffected() {
        val plain = stop("plain", null, null, null)
        assertNull(StopRules.stopLine(plain))
        assertFalse(StopRules.isStop(plain))
        assertTrue(StopRules.isDeliverable(plain, multiStop = false))
    }

    @Test
    fun stopLineAndLabels() {
        assertEquals("STOP 2 - ROOM 22 - MARKER 22", StopRules.stopLine(stop("b", 22, 1, StopRules.INTERMEDIATE)))
        assertEquals("ROOM 500 - MARKER 500", StopRules.stopLine(stop("p", 500, null, StopRules.UNRECORDED)))
        assertEquals("ROUTE END", StopRules.stateLabel(StopRules.ROUTE_END))
        assertEquals("MID-ROUTE", StopRules.stateLabel(StopRules.INTERMEDIATE))
        assertNull(StopRules.stateLabel(null))
    }

    @Test
    fun groupsByRouteInRecordedOrderWithNonRouteLast() {
        val list = listOf(
            stop("c", 23, 2, StopRules.ROUTE_END, slot = 2),
            Destination(id = "map", name = "Map point", x = 1.0, y = 1.0),
            stop("a", 21, 0, StopRules.INTERMEDIATE, slot = 2),
            stop("z", 1, 0, StopRules.ROUTE_END, slot = 0),
            stop("b", 22, 1, StopRules.INTERMEDIATE, slot = 2)
        )
        val grouped = StopRules.grouped(list)
        assertEquals(listOf(0, 2, null), grouped.map { it.first })
        assertEquals(listOf("a", "b", "c"), grouped[1].second.map { it.id })
        assertEquals(listOf("map"), grouped[2].second.map { it.id })
    }

    @Test
    fun recordingCollectsEachMarkerOnceInOrder() {
        var passed = emptyList<Int>()
        for (room in listOf(-1, 0, 101, 101, -1, 102, 101, 103)) passed = StopRules.notePassedRoom(passed, room)
        assertEquals(listOf(101, 102, 103), passed)
    }

    @Test
    fun markerCheckText() {
        assertNull(StopRules.markerCheckText(null))
        assertTrue(StopRules.markerCheckText("VERIFIED")!!.contains("seen"))
        assertTrue(StopRules.markerCheckText("NOT_SEEN")!!.contains("not seen"))
        assertNotNull(StopRules.markerCheckText("SKIPPED"))
        assertNull(StopRules.markerCheckText("whatever"))
    }

    @Test
    fun fitKeepsEveryPointInsideTheBoxAndFlipsY() {
        val map = RouteMap(
            id = "m", robot_id = "r", route_slot = 0, name = "R",
            path = listOf(listOf(0.0, 0.0), listOf(100.0, 0.0), listOf(100.0, 50.0), listOf(300.0, 50.0))
        )
        val w = 400f
        val h = 200f
        val fit = StopRules.fitToBox(listOf(map), w, h, pad = 16f)
        map.path.forEach { p ->
            assertTrue(fit.x(p[0]) in 15.9f..(w - 15.9f))
            assertTrue(fit.y(p[1]) in 15.9f..(h - 15.9f))
        }
        // a larger y (further forward) is drawn higher up, i.e. a smaller pixel y
        assertTrue(fit.y(50.0) < fit.y(0.0))
    }

    @Test
    fun fitHandlesEmptyOrTinyBoxes() {
        assertEquals(1f, StopRules.fitToBox(emptyList(), 100f, 100f).scale, 0f)
        val flat = RouteMap(id = "m", robot_id = "r", route_slot = 0, name = "R", path = listOf(listOf(0.0, 0.0), listOf(0.0, 0.0)))
        assertTrue(StopRules.fitToBox(listOf(flat), 100f, 100f).scale.isFinite())
        assertEquals(1f, StopRules.fitToBox(listOf(flat), 10f, 10f).scale, 0f)
    }

    @Test
    fun backendJsonParsesIntoTheNewModels() {
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val dest = moshi.adapter(Destination::class.java).fromJson(
            """{"id":"d1","name":"Room 102","x":0.8,"y":0.0,"theta":0.0,"route_slot":2,"route_map_id":"m1",
               "stop_room":102,"stop_order":1,"marker_id":102,"stop_state":"intermediate","unknown_future_field":true}"""
        )!!
        assertEquals(102, dest.stop_room)
        assertEquals(StopRules.INTERMEDIATE, dest.stop_state)

        val old = moshi.adapter(Destination::class.java).fromJson("""{"id":"d2","name":"Old","x":1.0,"y":2.0}""")!!
        assertNull(old.stop_room)

        val plan = moshi.adapter(RouteMap::class.java).fromJson(
            """{"id":"m1","robot_id":"r1","route_slot":2,"name":"Office","steps":17,"path":[[0,0],[100,0]],
               "stops":[{"destination_id":"d1","name":"Room 102","room":102,"order":1,"marker_id":102,"x":0.8,"y":0.0,
                         "state":"intermediate","is_route_end":false}],"synced_at":"2026-12-05T14:00:00"}"""
        )!!
        assertEquals(1, plan.stops.size)
        assertEquals(listOf(100.0, 0.0), plan.path[1])
        assertTrue(plan.stops[0] is RouteMapStop)

        val caps = moshi.adapter(RoverCapabilities::class.java).fromJson("""{"reachable":true,"multi_stop":false}""")!!
        assertFalse(caps.multi_stop)
        assertEquals(80, caps.max_steps)
    }
}
