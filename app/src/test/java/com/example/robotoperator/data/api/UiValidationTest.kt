package com.example.robotoperator.data.api

import com.example.robotoperator.data.model.*
import org.junit.Assert.*
import org.junit.Test

class UiValidationTest {
    @Test fun coordinatesRejectInvalidAndNonFiniteValues() {
        listOf("", " ", "oops", "NaN", "Infinity", "-Infinity", "1e999").forEach {
            assertNull(it, finiteCoordinate(it))
        }
        assertEquals(-1.25, finiteCoordinate(" -1.25 ")!!, 0.0)
        assertEquals(0.0, finiteCoordinate("0")!!, 0.0)
    }

    @Test fun actionsFollowLifecycle() {
        assertTrue(isDeliveryActionAvailable(Delivery("d"), DeliveryAction.DISPATCH))
        assertTrue(isDeliveryActionAvailable(Delivery("d", status = "ARRIVED"), DeliveryAction.CONFIRM_PICKUP))
        assertFalse(isDeliveryActionAvailable(Delivery("d", status = "ARRIVED"), DeliveryAction.DISPATCH))
        assertFalse(isDeliveryActionAvailable(Delivery("d", status = "RETURN_HOME"), DeliveryAction.CANCEL))
        val completed = Delivery("d", history = listOf(DeliveryHistoryItem(from = "HOME", to = "IDLE")))
        DeliveryAction.values().forEach { assertFalse(isDeliveryActionAvailable(completed, it)) }
        DeliveryAction.values().forEach { assertFalse(isDeliveryActionAvailable(Delivery("d", status = "UNKNOWN"), it)) }
    }

    @Test fun primaryNavigationIsCompactAndToolsRemainRoleRestricted() {
        assertEquals(setOf("DASHBOARD", "DELIVERIES", "MORE"), primaryMainTabNames("ADMIN"))
        assertEquals(setOf("DASHBOARD", "DELIVERIES", "MORE"), primaryMainTabNames("USER"))
        // Destinations is a main tab for admins; mapping/live-console were removed.
        assertTrue(visibleMainTabNames("ADMIN").containsAll(setOf("DASHBOARD", "DESTINATIONS", "DELIVERIES", "MORE")))
        assertFalse(visibleMainTabNames("ADMIN").contains("MAPPING"))
        assertFalse(visibleMainTabNames("ADMIN").contains("LIVE_CONSOLE"))
        assertFalse(visibleMainTabNames("USER").contains("MAPPING"))
    }

    @Test fun pickupAndDestinationMustShareRobotAndMap() {
        val source = Destination("a", "Pickup", 0.0, 0.0, map_id = "floor1", robot_id = "r1")
        val destination = source.copy(id = "b", name = "Drop-off")
        assertTrue(isValidDeliveryRoute(source, destination))
        assertFalse(isValidDeliveryRoute(source, source))
        assertFalse(isValidDeliveryRoute(null, destination))
        assertFalse(isValidDeliveryRoute(source, destination.copy(map_id = "floor2")))
        assertFalse(isValidDeliveryRoute(source, destination.copy(robot_id = "r2")))
        assertFalse(isValidDeliveryRoute(source.copy(robot_id = null), destination))
    }

    @Test fun loadingOnlyAllowedAtSource() {
        // Two phase dispatch: the rover waits at the pickup point, the
        // operator loads the parcel and confirms it. The backend accepts the
        // confirmation in both source states, because the telemetry poll that
        // reports AT_SOURCE can lag one cycle behind GO_TO_SOURCE.
        assertTrue(isDeliveryActionAvailable(Delivery("d", status = "AT_SOURCE"), DeliveryAction.CONFIRM_LOADING))
        assertTrue(isDeliveryActionAvailable(Delivery("d", status = "GO_TO_SOURCE"), DeliveryAction.CONFIRM_LOADING))
        listOf("IDLE", "GO_TO_DESTINATION", "ARRIVED", "DELIVERED", "RETURN_HOME").forEach {
            assertFalse(isDeliveryActionAvailable(Delivery("d", status = it), DeliveryAction.CONFIRM_LOADING))
        }
        assertTrue(isDeliveryActionVisible("USER", DeliveryAction.CONFIRM_LOADING))
    }

    @Test fun roverRouteNeedsNoSeparatePickup() {
        // A saved rover route already carries its own pickup and drop off, so
        // a route destination can be booked without a source destination.
        val route = Destination("a", "Office", 0.0, 0.0, robot_id = "r1", route_slot = 2)
        assertTrue(isValidDeliveryRoute(null, route))
        assertFalse(isValidDeliveryRoute(null, route.copy(route_slot = null)))
    }

    @Test fun stepRailShowsTheCurrentStage() {
        val atSource = Delivery("d", status = "AT_SOURCE")
        assertEquals(
            listOf(DeliveryStepState.DONE, DeliveryStepState.CURRENT, DeliveryStepState.TODO, DeliveryStepState.TODO),
            deliverySteps(atSource).map { it.state }
        )
        assertEquals("Next: confirm the package is loaded", nextStepHint(atSource))
        assertEquals(DeliveryAction.CONFIRM_LOADING, nextDeliveryAction(atSource))
        assertNull(nextDeliveryAction(Delivery("d", status = "GO_TO_DESTINATION")))
    }
}
