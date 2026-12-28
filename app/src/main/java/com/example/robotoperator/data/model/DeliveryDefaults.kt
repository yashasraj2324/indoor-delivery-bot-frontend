package com.example.robotoperator.data.model

/**
 * Booking rules for map-based (ROS 2) rovers: the rover always starts at its dock, delivers to the chosen
 * destination, and returns to the dock by itself after the QR scan. The user therefore picks only a destination.
 */
object DeliveryDefaults {
    fun isDock(d: Destination): Boolean = d.route_slot == null && (d.is_home || d.name.equals("dock", ignoreCase = true))

    /** The dock of the rover these locations belong to, or null (legacy ESP32 route slots, or no dock recorded yet). */
    fun dock(locations: List<Destination>): Destination? =
        locations.firstOrNull { isDock(it) && it.is_home } ?: locations.firstOrNull { isDock(it) }

    /** Where the delivery starts: the dock when there is one, otherwise nothing is forced. */
    fun defaultSource(locations: List<Destination>): Destination? = dock(locations)

    /** Destinations the user may pick: same rover and map as the dock, never the dock itself. */
    fun destinationChoices(locations: List<Destination>): List<Destination> {
        val dock = dock(locations) ?: return emptyList()
        return locations.filter {
            it.id != dock.id && !isDock(it) && it.route_slot == null &&
                it.robot_id == dock.robot_id && it.map_id == dock.map_id
        }
    }

    /** "From: Dock -> To: Room 101" */
    fun summary(dock: Destination?, destination: Destination?): String? =
        if (dock == null || destination == null) null else "From: Dock \u2192 To: ${destination.name}"
}
