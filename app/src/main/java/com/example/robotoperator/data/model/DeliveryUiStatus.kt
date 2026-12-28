package com.example.robotoperator.data.model

/**
 * Coarse delivery states the operator reasons about. The backend's
 * DeliveryStatus enum has no FAILED value: EMERGENCY_STOP is the closest
 * "did not complete" state, and it is cancellable, not terminal.
 */
enum class DeliveryUiStatus { PENDING, IN_PROGRESS, DELIVERED, FAILED, CANCELLED }

/** Maps the raw backend status (IDLE, GO_TO_SOURCE, ... EMERGENCY_STOP) to a UI state. */
fun deliveryUiStatus(delivery: Delivery): DeliveryUiStatus = when (delivery.status.trim().uppercase()) {
    "CANCELLED" -> DeliveryUiStatus.CANCELLED
    "EMERGENCY_STOP" -> DeliveryUiStatus.FAILED
    "DELIVERED", "RETURN_HOME", "HOME" -> DeliveryUiStatus.DELIVERED
    "GO_TO_SOURCE", "AT_SOURCE", "GO_TO_DESTINATION", "ARRIVED" -> DeliveryUiStatus.IN_PROGRESS
    else -> if (isDeliveryLifecycleComplete(delivery)) DeliveryUiStatus.DELIVERED else DeliveryUiStatus.PENDING
}
