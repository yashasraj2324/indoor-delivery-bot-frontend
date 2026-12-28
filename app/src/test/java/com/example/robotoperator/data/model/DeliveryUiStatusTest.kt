package com.example.robotoperator.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryUiStatusTest {
    private fun d(status: String) = Delivery(id = "1", status = status)

    @Test
    fun mapsEveryBackendStatus() {
        val expected = mapOf(
            "IDLE" to DeliveryUiStatus.PENDING,
            "GO_TO_SOURCE" to DeliveryUiStatus.IN_PROGRESS,
            "AT_SOURCE" to DeliveryUiStatus.IN_PROGRESS,
            "GO_TO_DESTINATION" to DeliveryUiStatus.IN_PROGRESS,
            "ARRIVED" to DeliveryUiStatus.IN_PROGRESS,
            "DELIVERED" to DeliveryUiStatus.DELIVERED,
            "RETURN_HOME" to DeliveryUiStatus.DELIVERED,
            "HOME" to DeliveryUiStatus.DELIVERED,
            "CANCELLED" to DeliveryUiStatus.CANCELLED,
            "EMERGENCY_STOP" to DeliveryUiStatus.FAILED,
            "go_to_source" to DeliveryUiStatus.IN_PROGRESS
        )
        expected.forEach { (status, ui) -> assertEquals(status, ui, deliveryUiStatus(d(status))) }
    }

    @Test
    fun cancelIsOfferedWhileEmergencyStoppedButNeverResetsEstop() {
        // Cancel is a delivery action only; clearing the E-STOP is a separate
        // API call (resetEmergencyStop) made by the operator banner button.
        assertTrue(isDeliveryActionAvailable(d("EMERGENCY_STOP"), DeliveryAction.CANCEL))
        assertFalse(isDeliveryActionAvailable(d("CANCELLED"), DeliveryAction.CANCEL))
        assertFalse(isDeliveryActionAvailable(d("DELIVERED"), DeliveryAction.CANCEL))
    }
}
