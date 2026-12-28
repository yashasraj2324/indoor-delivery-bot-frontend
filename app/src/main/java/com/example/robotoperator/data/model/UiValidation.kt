package com.example.robotoperator.data.model

/** UI validation only. The server remains responsible for map and access checks. */
fun finiteCoordinate(value: String): Double? = value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }

fun isDeliveryActionAvailable(delivery: Delivery, action: DeliveryAction): Boolean {
    if (isDeliveryLifecycleComplete(delivery)) return false
    return when (action) {
        DeliveryAction.DISPATCH -> delivery.status.equals("IDLE", ignoreCase = true)   // = approve & dispatch (admin)
        // The backend accepts the loading confirmation while the rover waits at
        // the pickup point, which the backend may report as GO_TO_SOURCE or
        // AT_SOURCE depending on the last telemetry poll.
        DeliveryAction.CONFIRM_LOADING -> delivery.status.uppercase() in setOf("GO_TO_SOURCE", "AT_SOURCE")
        DeliveryAction.CONFIRM_PICKUP -> delivery.status.equals("ARRIVED", ignoreCase = true)
        // An E-stopped delivery can be cancelled too: the operator has to
        // release the robot before it can carry a new parcel.
        // A booking that is still waiting for approval can be rejected (admin) or withdrawn (requester).
        DeliveryAction.CANCEL -> delivery.status.uppercase() in setOf(
            "IDLE", "GO_TO_SOURCE", "AT_SOURCE", "GO_TO_DESTINATION", "ARRIVED", "EMERGENCY_STOP"
        )
    }
}

fun isValidDeliveryRoute(source: Destination?, destination: Destination?): Boolean {
    if (destination == null || destination.robot_id.isNullOrBlank()) return false
    val isRoverRoute = destination.route_slot != null
    // A saved rover route already contains its own pickup and drop-off timing,
    // so a separate source destination is optional.
    if (source == null) return isRoverRoute
    return source.id != destination.id &&
        !source.robot_id.isNullOrBlank() && source.robot_id == destination.robot_id &&
        (isRoverRoute || (!source.map_id.isNullOrBlank() && source.map_id == destination.map_id))
}
