package com.example.robotoperator.data.model

/** The four steps of a delivery, as shown on the operator card. */
enum class DeliveryStepState { DONE, CURRENT, TODO }

data class DeliveryStep(val label: String, val state: DeliveryStepState)

private val deliveryStepLabels = listOf("PICKUP", "LOADED", "TRAVEL", "DELIVERED")

/**
 * Where a delivery currently sits in the four step rail.
 *
 * Blue marks a finished step, amber the step the delivery is waiting on, and
 * grey the steps that have not started. The rail is derived from the status
 * the backend reports, never from a local guess.
 */
fun deliverySteps(delivery: Delivery): List<DeliveryStep> {
    val current = when (delivery.status.uppercase()) {
        "IDLE" -> 0
        "GO_TO_SOURCE" -> 0
        "AT_SOURCE" -> 1
        "GO_TO_DESTINATION" -> 2
        "ARRIVED" -> 3
        "DELIVERED", "RETURN_HOME", "HOME" -> -1
        else -> if (isDeliveryLifecycleComplete(delivery)) -1 else 0
    }
    return deliveryStepLabels.mapIndexed { index, label ->
        DeliveryStep(
            label = label,
            state = when {
                current < 0 -> DeliveryStepState.DONE
                index < current -> DeliveryStepState.DONE
                index == current -> DeliveryStepState.CURRENT
                else -> DeliveryStepState.TODO
            }
        )
    }
}

/** One line telling the operator what happens next on this delivery. */
fun nextStepHint(delivery: Delivery): String? = when (delivery.status.uppercase()) {
    "IDLE" -> "Next: send the rover to the pickup point"
    "GO_TO_SOURCE" -> "Next: load the package and confirm it"
    "AT_SOURCE" -> "Next: confirm the package is loaded"
    "GO_TO_DESTINATION" -> "Next: wait for the rover to arrive"
    "ARRIVED" -> "Next: the recipient verifies the code on the rover"
    "DELIVERED" -> "Delivered - the rover returns home on its own"
    "RETURN_HOME" -> "Next: the rover returns home"
    "HOME" -> "Next: the rover is back at the dock"
    "EMERGENCY_STOP" -> "Emergency stop - reset it, then cancel this delivery"
    "CANCELLED" -> "Cancelled"
    else -> null
}

/** The single action the operator may take on this delivery right now. */
fun nextDeliveryAction(delivery: Delivery): DeliveryAction? = when {
    isDeliveryLifecycleComplete(delivery) -> null
    delivery.status.equals("IDLE", ignoreCase = true) -> DeliveryAction.DISPATCH
    delivery.status.uppercase() in setOf("GO_TO_SOURCE", "AT_SOURCE") -> DeliveryAction.CONFIRM_LOADING
    delivery.status.equals("ARRIVED", ignoreCase = true) -> DeliveryAction.CONFIRM_PICKUP
    else -> null
}

/** Button label for the action that is due. */
fun deliveryActionLabel(action: DeliveryAction): String = when (action) {
    DeliveryAction.DISPATCH -> "SEND ROVER TO PICKUP"
    DeliveryAction.CONFIRM_LOADING -> "CONFIRM LOADED"
    DeliveryAction.CONFIRM_PICKUP -> "CONFIRM RECEIVED"
    DeliveryAction.CANCEL -> "REQUEST CANCELLATION"
}
