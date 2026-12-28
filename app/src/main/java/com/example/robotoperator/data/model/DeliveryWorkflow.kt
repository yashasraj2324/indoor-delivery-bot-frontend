package com.example.robotoperator.data.model

/** Who may do what with a delivery, and what a booking looks like before an admin approves it. Pure, unit tested. */
object DeliveryWorkflow {
    const val AWAITING_APPROVAL_TEXT = "Waiting for admin approval & dispatch"

    private val DELETABLE = setOf("CANCELLED", "EMERGENCY_STOP")
    private val RETURNABLE = setOf(
        "GO_TO_SOURCE", "AT_SOURCE", "GO_TO_DESTINATION", "ARRIVED", "EMERGENCY_STOP", "RETURN_HOME"
    )

    /** Booked and not yet sent to the rover. */
    fun awaitingApproval(d: Delivery): Boolean =
        d.awaiting_approval ?: (d.status.equals("IDLE", true) && !isDeliveryLifecycleComplete(d) && d.completed_at == null)

    fun canApprove(role: String?, d: Delivery) = isAdministratorRole(role) && awaitingApproval(d)

    /** Reject (admin) or withdraw (the requester) a booking that has not been dispatched. */
    fun canReject(role: String?, userId: String?, d: Delivery) =
        awaitingApproval(d) && (isAdministratorRole(role) || (userId != null && d.requester_id == userId))

    /** Admin button when the road is blocked or the delivery is stuck. */
    fun canReturnToDock(role: String?, d: Delivery) = isAdministratorRole(role) && d.status.uppercase() in RETURNABLE

    fun canDelete(role: String?, userId: String?, d: Delivery) =
        d.status.uppercase() in DELETABLE && (isAdministratorRole(role) || (userId != null && d.requester_id == userId))

    /** Rows the admin's "Clear cancelled & stopped" would remove. */
    fun clearableCount(list: List<Delivery>) = list.count { it.status.uppercase() in DELETABLE }

    /** Shown on cards and badges: the backend's HOME/DELIVERED both read as COMPLETED. */
    fun statusLabel(d: Delivery): String = when {
        awaitingApproval(d) -> "AWAITING APPROVAL"
        isDeliveryLifecycleComplete(d) -> "COMPLETED"
        else -> d.status
    }

    /** Which list tab a delivery belongs to. */
    fun bucket(d: Delivery): String = when {
        isDeliveryLifecycleComplete(d) -> "COMPLETED"
        d.status.equals("CANCELLED", true) -> "CANCELLED"
        else -> "ACTIVE"
    }
}

/** The ordered stops a user is building: Dock -> Stop 1 -> Stop 2 -> ... -> Dock. */
object StopPlan {
    const val MAX_STOPS = 5

    fun add(stops: List<String>, id: String): List<String> =
        if (id in stops || stops.size >= MAX_STOPS) stops else stops + id

    fun remove(stops: List<String>, id: String): List<String> = stops.filterNot { it == id }

    fun moveUp(stops: List<String>, index: Int): List<String> = swap(stops, index, index - 1)
    fun moveDown(stops: List<String>, index: Int): List<String> = swap(stops, index, index + 1)

    private fun swap(stops: List<String>, a: Int, b: Int): List<String> {
        if (a !in stops.indices || b !in stops.indices) return stops
        return stops.toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t }
    }

    /** "Dock -> Room 101 -> Room 102 -> Dock"; just the dock when nothing is picked yet. */
    fun summary(dockName: String, stopNames: List<String>): String =
        if (stopNames.isEmpty()) "From: $dockName \u2192 To: choose a destination"
        else (listOf(dockName) + stopNames + dockName).joinToString(" \u2192 ")

    /** The first stop is the destination; the rest go in extra_stop_ids. Null when nothing is chosen. */
    fun toRequest(stops: List<String>, robotId: String, sourceId: String?): CreateDeliveryRequest? =
        stops.firstOrNull()?.let {
            CreateDeliveryRequest(destination_id = it, robot_id = robotId, source_id = sourceId, extra_stop_ids = stops.drop(1))
        }
}
