package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.BookingMapInfo
import com.example.robotoperator.data.model.Destination
import com.example.robotoperator.data.model.DestinationLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationLayoutTest {
    private fun d(id: String, name: String, map: String?, home: Boolean = false, slot: Int? = null) =
        Destination(id = id, name = name, x = 0.0, y = 0.0, map_id = map, robot_id = "rover-01", is_home = home, route_slot = slot)

    private val ros2 = listOf(
        d("a1", "dock", "m-old", true), d("a2", "Room 101", "m-old"), d("a3", "[retired] Room 9", "m-old"),
        d("b1", "Dock", "m-new", true), d("b2", "dest 1", "m-new")
    )
    private val backend = listOf(BookingMapInfo("m-old", "office_corridor", "rover-01", 1, true, false),
        BookingMapInfo("m-new", "corridor", "rover-01", 1, true, true))

    @Test fun slotRowsAreHiddenForMapRoversAndKeptForEsp32() {
        assertFalse(DestinationLayout.showSlots(ros2))
        assertTrue(DestinationLayout.showSlots(listOf(d("s0", "Room A", null, slot = 0))))
        assertTrue(DestinationLayout.showSlots(emptyList()))                      // nothing synced yet: the old empty state
    }

    @Test fun stopsAreGroupedByMapWithTheActiveMapFirst() {
        val s = DestinationLayout.sections(ros2, backend)
        assertEquals(listOf("corridor", "office_corridor"), s.map { it.name })
        assertEquals("corridor · ACTIVE", s[0].title)
        assertEquals("Dock", s[0].dock!!.name); assertEquals(listOf("dest 1"), s[0].stops.map { it.name })
        assertEquals(listOf("Room 101"), s[1].stops.map { it.name })                // the retired row is not listed
        assertFalse(s[0].offline); assertTrue(s[1].offline)
        assertTrue(s[1].subtitle.contains("switch the rover to this map"))
        assertTrue(s[0].subtitle.contains("rover is on this map"))
    }

    @Test fun withoutAnActiveMapNothingIsMarkedOffline() {
        val s = DestinationLayout.sections(ros2, emptyList())
        assertTrue(s.none { it.offline || it.active })
        assertEquals(2, s.size)
    }

    @Test fun aMapWithoutADockSaysSo() {
        val s = DestinationLayout.sections(listOf(d("x", "Room", "m-x")), emptyList())
        assertEquals("No dock saved on this map yet", s[0].subtitle)
    }

    @Test fun rowsWithNoMapAreListedSeparately() {
        assertEquals(listOf("loose"), DestinationLayout.unmapped(ros2 + d("z", "loose", null)).map { it.name })
    }
}
