package com.example.robotoperator.data.model

enum class DeliveryAction {
    DISPATCH,
    CONFIRM_PICKUP,
    CONFIRM_LOADING,
    CANCEL
}

fun isAdministratorRole(role: String?): Boolean =
    role.equals("ADMIN", ignoreCase = true) ||
        role.equals("SUPER_ADMIN", ignoreCase = true)

/**
 * Main tabs backed by endpoints available to the current role.
 *
 * Both roles get Dashboard: the design's user dashboard reads only what a
 * standard user may read (their own deliveries plus the rover twin's direct
 * link). Administrator-only telemetry is still gated by
 * [canAccessRobotDashboard], which stays false for a USER.
 */
fun visibleMainTabNames(role: String?): Set<String> = if (isAdministratorRole(role)) {
    setOf("DASHBOARD", "DESTINATIONS", "DELIVERIES", "MORE")
} else {
    setOf("DASHBOARD", "DELIVERIES", "MORE")
}

fun initialMainTabName(role: String?): String =
    if (isAdministratorRole(role)) "DASHBOARD" else "DELIVERIES"

fun canAccessRobotDashboard(role: String?): Boolean = isAdministratorRole(role)

fun isDeliveryActionVisible(role: String?, action: DeliveryAction): Boolean {
    if (role.isNullOrBlank()) return false
    return when (action) {
        // A user's booking waits for an administrator to approve and dispatch it; dispatch is ADMIN-only.
        DeliveryAction.DISPATCH -> isAdministratorRole(role)
        // Users may still cancel (withdraw) what they can see and confirm receipt; the backend checks ownership.
        DeliveryAction.CANCEL, DeliveryAction.CONFIRM_PICKUP, DeliveryAction.CONFIRM_LOADING -> true
    }
}

data class RobotAccessRevocation(
    val userId: String,
    val robotId: String
)

fun RobotAccessGrant.toRevocationPath() = RobotAccessRevocation(
    userId = user_id,
    robotId = robot_id
)

/** Primary navigation; administrator tools remain available in More. */
fun primaryMainTabNames(role: String?): Set<String> =
    visibleMainTabNames(role).filter { it in setOf("DASHBOARD", "DELIVERIES", "MORE") }.toSet()
