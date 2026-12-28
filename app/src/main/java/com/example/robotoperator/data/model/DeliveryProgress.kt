package com.example.robotoperator.data.model

val deliveryProgressSteps = listOf(
    "GO_TO_SOURCE",
    "AT_SOURCE",
    "GO_TO_DESTINATION",
    "ARRIVED"
)

fun isDeliveryLifecycleComplete(delivery: Delivery): Boolean =
    delivery.completed == true ||
        delivery.status.equals("DELIVERED", ignoreCase = true) ||
        // HOME is the terminal "completed" state: handed over, and the rover is back at the dock.
        delivery.status.equals("HOME", ignoreCase = true) ||
        (delivery.status.equals("IDLE", ignoreCase = true) &&
            delivery.history.lastOrNull()?.let {
                it.from.equals("HOME", ignoreCase = true) &&
                    it.to.equals("IDLE", ignoreCase = true)
            } == true)

fun deliveryProgressIndex(delivery: Delivery): Int = when {
    isDeliveryLifecycleComplete(delivery) -> deliveryProgressSteps.lastIndex
    delivery.status.equals("IDLE", ignoreCase = true) -> -1
    delivery.status.equals("HOME", ignoreCase = true) ||
        delivery.status.equals("ARRIVED", ignoreCase = true) -> deliveryProgressSteps.lastIndex
    else -> deliveryProgressSteps.indexOf(delivery.status.uppercase())
}

/**
 * The eight lifecycle steps the detail screen numbers, and the backend status
 * that marks each one reached. Display only: the index is derived from the
 * status the backend reports, never from a local guess.
 */
val deliveryLifecycleSteps = listOf(
    "Booked" to "IDLE",
    "Going to pickup" to "GO_TO_SOURCE",
    "At pickup / confirm loading" to "AT_SOURCE",
    "Going to destination" to "GO_TO_DESTINATION",
    "Arrived" to "ARRIVED",
    "Delivered" to "DELIVERED",
    "Returning home" to "RETURN_HOME",
    "Home" to "HOME"
)

/** Index of the step the delivery is on, or the last one when it is finished. */
fun deliveryLifecycleIndex(delivery: Delivery): Int {
    if (delivery.status.equals("EMERGENCY_STOP", ignoreCase = true) ||
        delivery.status.equals("CANCELLED", ignoreCase = true)
    ) {
        return deliveryLifecycleSteps.indexOfFirst { it.second == delivery.status.uppercase() }
            .takeIf { it >= 0 } ?: 0
    }
    val matched = deliveryLifecycleSteps.indexOfFirst {
        it.second.equals(delivery.status, ignoreCase = true)
    }
    if (matched >= 0) return matched
    return if (isDeliveryLifecycleComplete(delivery)) deliveryLifecycleSteps.lastIndex else 0
}
