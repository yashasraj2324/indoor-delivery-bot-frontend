package com.example.robotoperator.data.api

import com.example.robotoperator.data.model.Delivery
import com.example.robotoperator.data.model.DeliveryWorkflow
import com.example.robotoperator.data.model.StopPlan
import com.example.robotoperator.data.model.deliverySteps
import com.example.robotoperator.data.model.isDeliveryLifecycleComplete
import com.example.robotoperator.data.model.nextStepHint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryWorkflowTest {
    private fun d(status: String, requester: String? = "u1", stops: Int = 1, idx: Int = 0, completedAt: String? = null) =
        Delivery("d1", status = status, requester_id = requester, stop_count = stops, current_stop_index = idx,
            completed_at = completedAt, stop_names = listOf("Room 101", "Room 102").take(stops), destination_name = "Room 101")

    @Test fun aUserBookingWaitsForAdminApproval() {
        val booking = d("IDLE")
        assertTrue(DeliveryWorkflow.awaitingApproval(booking))
        assertEquals("AWAITING APPROVAL", DeliveryWorkflow.statusLabel(booking))
        assertEquals(DeliveryWorkflow.AWAITING_APPROVAL_TEXT, nextStepHint(booking))
        assertTrue(DeliveryWorkflow.canApprove("ADMIN", booking))
        assertFalse(DeliveryWorkflow.canApprove("USER", booking))
    }

    @Test fun rejectIsForAdminsAndWithdrawForTheRequester() {
        val booking = d("IDLE")
        assertTrue(DeliveryWorkflow.canReject("ADMIN", "adm", booking))
        assertTrue(DeliveryWorkflow.canReject("USER", "u1", booking))
        assertFalse(DeliveryWorkflow.canReject("USER", "u2", booking))
        assertFalse(DeliveryWorkflow.canReject("ADMIN", "adm", d("GO_TO_DESTINATION")))
    }

    @Test fun homeAndDeliveredCountAsCompletedNotAsANewBooking() {
        listOf("HOME", "DELIVERED").forEach {
            assertTrue(isDeliveryLifecycleComplete(d(it)))
            assertEquals("COMPLETED", DeliveryWorkflow.statusLabel(d(it)))
            assertEquals("COMPLETED", DeliveryWorkflow.bucket(d(it)))
            assertFalse(DeliveryWorkflow.awaitingApproval(d(it)))
        }
        assertEquals("ACTIVE", DeliveryWorkflow.bucket(d("IDLE")))
        assertEquals("CANCELLED", DeliveryWorkflow.bucket(d("CANCELLED")))
        assertFalse(DeliveryWorkflow.awaitingApproval(d("CANCELLED", completedAt = "2026-01-01T00:00")))
    }

    @Test fun returnToDockIsAdminOnlyAndOnlyForStuckOrMovingDeliveries() {
        listOf("BLOCKED_NOT_A_STATUS", "IDLE", "HOME", "CANCELLED", "DELIVERED").forEach {
            assertFalse(it, DeliveryWorkflow.canReturnToDock("ADMIN", d(it)))
        }
        listOf("GO_TO_DESTINATION", "ARRIVED", "EMERGENCY_STOP", "RETURN_HOME").forEach {
            assertTrue(it, DeliveryWorkflow.canReturnToDock("ADMIN", d(it)))
            assertFalse(it, DeliveryWorkflow.canReturnToDock("USER", d(it)))
        }
    }

    @Test fun onlyCancelledAndStoppedCanBeDeletedAndUsersOnlyTheirOwn() {
        listOf("CANCELLED", "EMERGENCY_STOP").forEach {
            assertTrue(DeliveryWorkflow.canDelete("ADMIN", "adm", d(it)))
            assertTrue(DeliveryWorkflow.canDelete("USER", "u1", d(it)))
            assertFalse(DeliveryWorkflow.canDelete("USER", "u2", d(it)))
        }
        listOf("HOME", "DELIVERED", "IDLE", "GO_TO_DESTINATION", "ARRIVED", "RETURN_HOME").forEach {
            assertFalse(DeliveryWorkflow.canDelete("ADMIN", "adm", d(it)))
        }
        assertEquals(2, DeliveryWorkflow.clearableCount(listOf(d("CANCELLED"), d("EMERGENCY_STOP"), d("HOME"), d("IDLE"))))
    }

    @Test fun stopPlanBuildsAnOrderedRouteWithoutDuplicates() {
        var stops = StopPlan.add(emptyList(), "a")
        stops = StopPlan.add(stops, "b"); stops = StopPlan.add(stops, "b"); stops = StopPlan.add(stops, "c")
        assertEquals(listOf("a", "b", "c"), stops)
        assertEquals(listOf("b", "a", "c"), StopPlan.moveUp(stops, 1))
        assertEquals(listOf("a", "c", "b"), StopPlan.moveDown(stops, 1))
        assertEquals(stops, StopPlan.moveUp(stops, 0))
        assertEquals(listOf("a", "c"), StopPlan.remove(stops, "b"))
        assertEquals(StopPlan.MAX_STOPS, (1..20).fold(emptyList<String>()) { acc, i -> StopPlan.add(acc, "s$i") }.size)
    }

    @Test fun routeSummaryAndRequestUseTheFirstStopAsDestination() {
        assertEquals("Dock \u2192 Room 101 \u2192 Room 102 \u2192 Dock", StopPlan.summary("Dock", listOf("Room 101", "Room 102")))
        val req = StopPlan.toRequest(listOf("r101", "r102"), "rover-01", "dock")!!
        assertEquals("r101", req.destination_id); assertEquals(listOf("r102"), req.extra_stop_ids)
        assertNull(StopPlan.toRequest(emptyList(), "rover-01", null))
        assertTrue(StopPlan.toRequest(listOf("r101"), "rover-01", null)!!.extra_stop_ids.isEmpty())
    }

    @Test fun theProgressRailShowsEachStop() {
        val labels = deliverySteps(d("ARRIVED", stops = 2, idx = 1)).map { it.label }
        assertEquals(listOf("BOOKED", "STOP 1", "STOP 2", "RETURN"), labels)
        val current = deliverySteps(d("ARRIVED", stops = 2, idx = 1)).indexOfFirst { it.state.name == "CURRENT" }
        assertEquals(2, current)
        assertTrue(deliverySteps(d("HOME", stops = 2)).all { it.state.name == "DONE" })
        assertEquals("Arrived at Room 102 (stop 2 of 2) \u00b7 scan the QR on the rover", nextStepHint(d("ARRIVED", stops = 2, idx = 1)))
    }
}
