package com.example.robotoperator.data.model

import com.example.robotoperator.data.api.ApiErrorParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DockDeliveryFlowTest {
    private fun delivery(status: String, vararg visited: String) = Delivery(
        id = "d1", status = status, history = visited.map { DeliveryHistoryItem(to = it) }
    )

    private fun labels(d: Delivery) = deliverySteps(d).map { it.label }
    private fun states(d: Delivery) = deliverySteps(d).map { it.state }

    @Test fun aDockDeliveryHasNoPickupOrLoadingStep() {
        val d = delivery("GO_TO_DESTINATION", "GO_TO_DESTINATION")
        assertFalse(hasPickupLeg(d))
        assertEquals(listOf("BOOKED", "TRAVEL", "VERIFY", "RETURN"), labels(d))
        assertEquals(
            listOf(DeliveryStepState.DONE, DeliveryStepState.CURRENT, DeliveryStepState.TODO, DeliveryStepState.TODO), states(d)
        )
    }

    @Test fun theRailFollowsDockToDestinationToQrToDock() {
        assertEquals(DeliveryStepState.CURRENT, states(delivery("IDLE"))[0])
        assertEquals(DeliveryStepState.CURRENT, states(delivery("ARRIVED", "GO_TO_DESTINATION", "ARRIVED"))[2])
        assertEquals(DeliveryStepState.CURRENT, states(delivery("RETURN_HOME", "GO_TO_DESTINATION", "ARRIVED", "DELIVERED"))[3])
        assertTrue(states(delivery("HOME", "GO_TO_DESTINATION")).all { it == DeliveryStepState.DONE })
    }

    @Test fun aDeliveryWithAnExplicitPickupKeepsThePickupRail() {
        val d = delivery("GO_TO_DESTINATION", "GO_TO_SOURCE", "AT_SOURCE", "GO_TO_DESTINATION")
        assertTrue(hasPickupLeg(d))
        assertEquals(listOf("PICKUP", "LOADED", "TRAVEL", "DELIVERED"), labels(d))
    }

    @Test fun aNewDockDeliveryOnlyOffersDispatchNeverConfirmLoading() {
        assertEquals(DeliveryAction.DISPATCH, nextDeliveryAction(delivery("IDLE")))
        assertNull(nextDeliveryAction(delivery("GO_TO_DESTINATION", "GO_TO_DESTINATION")))
    }

    // ---- readable 409s (the JVM test environment stubs org.json, so the code mapping is tested directly)
    @Test fun aConflictWithOnlyACodeIsStillReadable() {
        val safety = ApiErrorParser.conflictMessage("ROBOT_SAFETY_STATE_BLOCKS_DISPATCH")!!
        assertTrue(safety, safety.contains("safety state") && !safety.contains("Resource conflict"))
        assertTrue(ApiErrorParser.conflictMessage("ROBOT_NOT_AUTONOMOUS")!!.contains("AUTONOMOUS"))
        assertTrue(ApiErrorParser.conflictMessage("DELIVERY_ACTIVE")!!.contains("delivery"))
        assertEquals("Some new code", ApiErrorParser.conflictMessage("SOME_NEW_CODE"))
        assertNull(ApiErrorParser.conflictMessage(null))
        assertNull(ApiErrorParser.conflictMessage(" "))
    }
}
