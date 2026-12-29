package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.BookingMapInfo
import com.example.robotoperator.data.model.BookingMaps
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.StopPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookingMapsTest {
    private fun d(id: String, name: String, map: String?, home: Boolean = false, label: String? = null) =
        Destination(id = id, name = name, x = 0.0, y = 0.0, map_id = map, map_name = label, robot_id = "rover-01", is_home = home)

    private val all = listOf(
        d("d1", "dock", "m-office", true, "office_corridor"), d("d2", "Room 101", "m-office"), d("d3", "Room 102", "m-office"),
        d("l1", "dock", "m-lab", true, "lab"), d("l2", "Bench A", "m-lab"), d("l3", "Bench B", "m-lab")
    )
    private val backend = listOf(
        BookingMapInfo("m-office", "office_corridor", "rover-01", 2, true, false),
        BookingMapInfo("m-lab", "lab", "rover-01", 2, true, true)
    )

    @Test fun mapsAreGroupedFromTheDestinationsAndTheActiveOneComesFirst() {
        val maps = BookingMaps.maps(all, backend)
        assertEquals(listOf("lab", "office_corridor"), maps.map { it.name })
        assertTrue(maps[0].active && !maps[1].active)
        assertEquals(2, maps[0].stops); assertTrue(maps[0].hasDock)               // the dock is not a stop
        assertEquals(BookingMaps.defaultMap(maps)!!.id, "m-lab")                  // defaults to the rover's map
    }

    @Test fun worksAgainstAnOlderBackendWithoutTheMapsEndpoint() {
        val maps = BookingMaps.maps(all, emptyList())
        assertEquals(setOf("office_corridor", "lab"), maps.map { it.name }.toSet())     // labels come from the stops
        assertTrue(maps.none { it.active })
        assertEquals(2, BookingMaps.maps(all.map { it.copy(map_name = null) }).size)
        assertNull(BookingMaps.defaultMap(emptyList()))
    }

    @Test fun onlyTheChosenMapsStopsAreShownAndItsDockIsTheStart() {
        assertEquals(listOf("Bench A", "Bench B"), BookingMaps.stopsOf(all, "m-lab").map { it.name })
        assertEquals(listOf("Room 101", "Room 102"), BookingMaps.stopsOf(all, "m-office").map { it.name })
        assertEquals("l1", BookingMaps.dockOf(all, "m-lab")!!.id)
        assertEquals("d1", BookingMaps.dockOf(all, "m-office")!!.id)
        assertEquals(all.size, BookingMaps.forMap(all, null).size)                // ESP32 route slots: no map to filter by
    }

    @Test fun switchingMapDropsStopsFromTheOldMap() {
        val chosen = listOf("d2", "d3")                                           // Room 101 -> Room 102 on the office map
        assertEquals(emptyList<String>(), BookingMaps.stopsAfterSwitch(chosen, all, "m-lab"))
        assertEquals(chosen, BookingMaps.stopsAfterSwitch(chosen, all, "m-office"))     // same map keeps them
        assertEquals(listOf("l2"), BookingMaps.stopsAfterSwitch(listOf("d2", "l2"), all, "m-lab"))
    }

    @Test fun anUnknownChosenMapFallsBackToTheDefault() {
        val maps = BookingMaps.maps(all, backend)
        assertEquals("m-office", BookingMaps.resolve(maps, "m-office")!!.id)
        assertEquals("m-lab", BookingMaps.resolve(maps, "gone")!!.id)
        assertEquals("m-lab", BookingMaps.resolve(maps, null)!!.id)
    }

    @Test fun multiStopAndSingleStopStillWorkOnTheChosenMap() {
        val bench = BookingMaps.stopsOf(all, "m-lab").map { it.id }
        var stops = StopPlan.add(emptyList(), bench[0])
        assertEquals(1, StopPlan.toRequest(stops, "rover-01", "l1")!!.let { 1 + it.extra_stop_ids.size })        // Dock -> A -> Dock
        stops = StopPlan.add(stops, bench[1])
        val req = StopPlan.toRequest(stops, "rover-01", "l1")!!                                                   // Dock -> A -> B -> Dock
        assertEquals("l2", req.destination_id); assertEquals(listOf("l3"), req.extra_stop_ids)
        assertEquals("Dock \u2192 Bench A \u2192 Bench B \u2192 Dock", StopPlan.summary("Dock", stops.map { id -> all.first { it.id == id }.name }))
    }

    @Test fun theHintExplainsAnEmptyMap() {
        val maps = BookingMaps.maps(listOf(d("x1", "dock", "m-x", true), d("x2", "Room", "m-x")), emptyList())
        assertTrue(BookingMaps.describe(maps[0]).contains("1 stop"))
        assertTrue(BookingMaps.describe(BookingMaps.maps(listOf(d("y1", "dock", "m-y", true)), emptyList())[0]).contains("no stops"))
        assertTrue(BookingMaps.describe(null).contains("No maps"))
    }
}
