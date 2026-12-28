package com.example.robotoperator.data.model

/** The four steps of a delivery, as shown on the operator card. */
enum class DeliveryStepState { DONE, CURRENT, TODO }

data class DeliveryStep(val label: String, val state: DeliveryStepState)

private val deliveryStepLabels = listOf("PICKUP", "LOADED", "TRAVEL", "DELIVERED")
private val dockStepLabels = listOf("BOOKED", "TRAVEL", "VERIFY", "RETURN")

/** Only a delivery with a separate pickup point ever goes through GO_TO_SOURCE / AT_SOURCE. */
fun hasPickupLeg(delivery: Delivery): Boolean =
    delivery.status.uppercase() in setOf("GO_TO_SOURCE", "AT_SOURCE") ||
        delivery.history.any { it.to?.uppercase() in setOf("GO_TO_SOURCE", "AT_SOURCE") }

/** Dock to destination to QR to dock: BOOKED - TRAVEL - VERIFY - RETURN. No pickup or loading step. */
private fun dockDeliverySteps(delivery: Delivery): List<DeliveryStep> {
    if (delivery.stop_count > 1) return multiStopSteps(delivery)
    val current = when (delivery.status.uppercase()) {
        "IDLE" -> 0
        "GO_TO_DESTINATION" -> 1
        "ARRIVED" -> 2
        "DELIVERED", "RETURN_HOME" -> 3
        "HOME" -> -1
        else -> if (isDeliveryLifecycleComplete(delivery)) -1 else 0
    }
    return dockStepLabels.mapIndexed { index, label ->
        DeliveryStep(label, when {
            current < 0 || index < current -> DeliveryStepState.DONE
            index == current -> DeliveryStepState.CURRENT
            else -> DeliveryStepState.TODO
        })
    }
}

/**
 * Where a delivery currently sits in the four step rail.
 *
 * Blue marks a finished step, amber the step the delivery is waiting on, and
 * grey the steps that have not started. The rail is derived from the status
 * the backend reports, never from a local guess.
 */
fun deliverySteps(delivery: Delivery): List<DeliveryStep> {
    if (!hasPickupLeg(delivery)) return dockDeliverySteps(delivery)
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
    "IDLE" -> if (DeliveryWorkflow.awaitingApproval(delivery)) DeliveryWorkflow.AWAITING_APPROVAL_TEXT else "Booked · queued"
    "GO_TO_SOURCE" -> "Going to pickup"
    "AT_SOURCE" -> "At pickup / confirm loading"
    "GO_TO_DESTINATION" -> "Going to ${currentStopName(delivery) ?: "destination"}${stopOf(delivery)}"
    "ARRIVED" -> "Arrived at ${currentStopName(delivery) ?: "the destination"}${stopOf(delivery)} · scan the QR on the rover"
    "DELIVERED" -> "Receipt confirmed · Home"
    "RETURN_HOME" -> "Returning to the dock"
    "HOME" -> "Completed · back at the dock"
    "EMERGENCY_STOP" -> "Emergency stop - reset it, then cancel this delivery"
    "CANCELLED" -> deliveryFailureReason(delivery) ?: "Cancelled"
    else -> null
}

/**
 * Why the robot refused or could not start this delivery, in plain words, or null when it was not a rejection.
 * The backend records `navigation rejected: <CODE>` in the history when the rover declined the goal before moving
 * (that is a setup problem, not a hardware E-STOP, and the delivery is CANCELLED rather than EMERGENCY_STOP).
 */
fun deliveryFailureReason(delivery: Delivery): String? {
    val reason = delivery.history.lastOrNull { it.reason?.contains("navigation rejected:") == true }?.reason ?: return null
    val code = reason.substringAfter("navigation rejected:").trim()
    val where = if (reason.startsWith("return to dock")) "Return to dock" else "Delivery"
    val text = when {
        code.startsWith("NO_DESTINATION_NEAR_GOAL") -> "the rover's map has no stop for this destination. Sync the destinations from the rover (Admin > Record Route) or re-record it."
        code.startsWith("PLANNER_NOT_READY") -> "the rover's delivery mode (Mode 2) is not running."
        code.startsWith("Refused:") -> "the rover has no fresh position (check the IMU / micro-ROS link)."
        code.startsWith("pose (") -> "the rover's position estimate is off the map route. Put it on the dock and use Admin > Reset pose to dock."
        code.startsWith("unknown destination") -> "the rover has no route to this destination in its map."
        else -> code
    }
    return "$where not started: $text"
}

/** The single action the operator may take on this delivery right now. */
fun nextDeliveryAction(delivery: Delivery): DeliveryAction? = when {
    isDeliveryLifecycleComplete(delivery) -> null
    delivery.status.equals("IDLE", ignoreCase = true) -> DeliveryAction.DISPATCH   // the admin approves; a user only sees "waiting"
    delivery.status.uppercase() in setOf("GO_TO_SOURCE", "AT_SOURCE") -> DeliveryAction.CONFIRM_LOADING
    delivery.status.equals("ARRIVED", ignoreCase = true) -> DeliveryAction.CONFIRM_PICKUP
    else -> null
}

/** Button label for the action that is due. */
fun deliveryActionLabel(action: DeliveryAction): String = when (action) {
    DeliveryAction.DISPATCH -> "Approve & Dispatch"
    DeliveryAction.CONFIRM_LOADING -> "Confirm loading"
    DeliveryAction.CONFIRM_PICKUP -> "Confirm pickup"
    DeliveryAction.CANCEL -> "Cancel delivery"
}

/** BOOKED - STOP 1 - ... - STOP n - RETURN. The current stop is where the rover is heading or standing. */
private fun multiStopSteps(delivery: Delivery): List<DeliveryStep> {
    val n = delivery.stop_count
    val current = when (delivery.status.uppercase()) {
        "IDLE" -> 0
        "GO_TO_DESTINATION", "ARRIVED" -> 1 + delivery.current_stop_index.coerceIn(0, n - 1)
        "DELIVERED", "RETURN_HOME" -> n + 1
        "HOME" -> -1
        else -> if (isDeliveryLifecycleComplete(delivery)) -1 else 0
    }
    val labels = listOf("BOOKED") + (1..n).map { "STOP $it" } + "RETURN"
    return labels.mapIndexed { index, label ->
        DeliveryStep(label, when {
            current < 0 || index < current -> DeliveryStepState.DONE
            index == current -> DeliveryStepState.CURRENT
            else -> DeliveryStepState.TODO
        })
    }
}

private fun currentStopName(d: Delivery): String? =
    d.stop_names.getOrNull(d.current_stop_index)?.takeIf { it.isNotBlank() }
        ?: if (d.current_stop_index == 0) d.destination_name else null

private fun stopOf(d: Delivery): String = if (d.stop_count > 1) " (stop ${d.current_stop_index + 1} of ${d.stop_count})" else ""
