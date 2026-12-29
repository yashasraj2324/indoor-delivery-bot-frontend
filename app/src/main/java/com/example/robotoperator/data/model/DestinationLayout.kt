package com.example.robotoperator.data.model

/** One map's section on the Destinations tab. */
data class MapSection(
    val mapId: String,
    val name: String,
    val active: Boolean,
    val dock: Destination?,
    val stops: List<Destination>,
    /** True when the rover reports another map as active, so these stops cannot be booked right now. */
    val offline: Boolean
) {
    val title: String get() = name + if (active) " · ACTIVE" else ""
    val subtitle: String get() = when {
        dock == null -> "No dock saved on this map yet"
        active -> "${stops.size} stop${if (stops.size == 1) "" else "s"} · the rover is on this map"
        offline -> "${stops.size} stop${if (stops.size == 1) "" else "s"} · switch the rover to this map in the console to book them"
        else -> "${stops.size} stop${if (stops.size == 1) "" else "s"}"
    }
}

/** What the Destinations tab shows: the old ESP32 slot rows only when they mean something, else stops by map. */
object DestinationLayout {
    /** The five ESP32 route slots are shown only for route-slot rovers (or when nothing is synced yet at all). */
    fun showSlots(destinations: List<Destination>): Boolean =
        destinations.any { it.route_slot != null } || destinations.none { !it.map_id.isNullOrBlank() }

    /** Map-based stops grouped by map, the rover's active map first. Retired rows are never listed. */
    fun sections(destinations: List<Destination>, backend: List<BookingMapInfo> = emptyList()): List<MapSection> {
        val live = destinations.filter { it.route_slot == null && !it.name.startsWith("[retired]") }
        val maps = BookingMaps.maps(live, backend)
        val anyActive = maps.any { it.active }
        return maps.map { m ->
            val rows = live.filter { it.map_id == m.id }
            MapSection(
                mapId = m.id, name = m.name, active = m.active,
                dock = DeliveryDefaults.dock(rows),
                stops = rows.filter { !DeliveryDefaults.isDock(it) },
                offline = anyActive && !m.active
            )
        }
    }

    /** Map-less, slot-less rows (nothing says which map): shown in their own plain list. */
    fun unmapped(destinations: List<Destination>): List<Destination> =
        destinations.filter { it.route_slot == null && it.map_id.isNullOrBlank() }
}
