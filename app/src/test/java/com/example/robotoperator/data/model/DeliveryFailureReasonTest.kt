package com.example.robotoperator.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryFailureReasonTest {
    private fun d(status: String, reason: String?) = Delivery(
        id = "d1", status = status,
        history = listOf(DeliveryHistoryItem(from = "IDLE", to = "GO_TO_SOURCE", reason = "dispatch requested"),
            DeliveryHistoryItem(from = "GO_TO_SOURCE", to = status, reason = reason))
    )

    @Test fun rejectedGoalShowsTheRealReasonNotEmergencyStop() {
        val cancelled = d("CANCELLED", "navigation rejected: NO_DESTINATION_NEAR_GOAL: dock not in map office_corridor [known: wp_1]")
        assertTrue(deliveryFailureReason(cancelled)!!.contains("no stop for this destination"))
        assertTrue(nextStepHint(cancelled)!!.startsWith("Delivery not started:"))
    }

    @Test fun otherRejectionCodesAreExplained() {
        assertTrue(deliveryFailureReason(d("CANCELLED", "navigation rejected: PLANNER_NOT_READY"))!!.contains("Mode 2"))
        assertTrue(deliveryFailureReason(d("CANCELLED", "navigation rejected: Refused: pose is missing"))!!.contains("position"))
        assertTrue(deliveryFailureReason(d("IDLE", "return to dock navigation rejected: PLANNER_NOT_READY"))!!.startsWith("Return to dock"))
    }

    @Test fun aPlainCancelAndARealEmergencyStopAreUnchanged() {
        assertNull(deliveryFailureReason(d("CANCELLED", "operator cancel")))
        assertEquals("Cancelled", nextStepHint(d("CANCELLED", "operator cancel")))
        val estop = d("EMERGENCY_STOP", "navigation failed; physical execution unconfirmed: ESTOP")
        assertNull(deliveryFailureReason(estop))
        assertTrue(nextStepHint(estop)!!.startsWith("Emergency stop"))
    }
}
