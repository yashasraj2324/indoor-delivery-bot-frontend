package com.example.robotoperator.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryDefaultsTest {
    private val dock = Destination("dock", "dock", 0.0, 0.0, map_id = "m", robot_id = "r", is_home = true)
    private val room = Destination("r101", "room_101", 1.0, 0.0, map_id = "m", robot_id = "r")
    private val lab = Destination("lab", "Lab", 2.0, 0.0, map_id = "m", robot_id = "r")
    private val other = Destination("x", "Other floor", 3.0, 0.0, map_id = "m2", robot_id = "r")
    private val slot = Destination("s", "Route 1", 0.0, 0.0, robot_id = "e", route_slot = 1)

    @Test fun theDockIsTheAutomaticSource() {
        assertEquals("dock", DeliveryDefaults.defaultSource(listOf(room, dock, lab))!!.id)
        assertEquals("d2", DeliveryDefaults.dock(listOf(room, Destination("d2", "Dock", 0.0, 0.0, map_id = "m", robot_id = "r")))!!.id)  // by name
        assertNull(DeliveryDefaults.defaultSource(listOf(room, lab)))                                   // no dock recorded yet
    }

    @Test fun theDockIsNeverADestinationAndOtherMapsAreHidden() {
        assertEquals(listOf("r101", "lab"), DeliveryDefaults.destinationChoices(listOf(dock, room, lab, other)).map { it.id })
        assertTrue(DeliveryDefaults.destinationChoices(listOf(dock)).isEmpty())                          // dock -> dock impossible
        assertTrue(DeliveryDefaults.destinationChoices(listOf(room, lab)).isEmpty())                      // room -> room impossible
    }

    @Test fun legacyRouteSlotsAreNotTreatedAsDocks() {
        assertFalse(DeliveryDefaults.isDock(slot))
        assertNull(DeliveryDefaults.dock(listOf(slot)))
    }

    @Test fun summaryReadsFromDockToDestination() {
        assertEquals("From: Dock \u2192 To: room_101", DeliveryDefaults.summary(dock, room))
        assertNull(DeliveryDefaults.summary(dock, null))
    }

    @Test fun theBookingIsValidWithDockAsSourceAndInvalidBackwards() {
        assertTrue(isValidDeliveryRoute(dock, room))
        assertFalse(isValidDeliveryRoute(dock, dock))
        assertFalse(isValidDeliveryRoute(room, null))
    }
}
