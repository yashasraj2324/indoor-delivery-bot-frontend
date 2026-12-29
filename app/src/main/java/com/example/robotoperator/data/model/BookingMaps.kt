package com.example.robotoperator.data.model

import com.squareup.moshi.JsonClass

/** One bookable map as the backend lists it for regular users (`GET /destinations/maps`). */
@JsonClass(generateAdapter = true)
data class BookingMapInfo(
    val map_id: String = "",
    val map_name: String? = null,
    val robot_id: String? = null,
    val stops: Int = 0,
    val has_dock: Boolean = false,
    val active: Boolean = false
)

/** A map choice in the booking dialog. */
data class BookingMap(val id: String, val name: String, val stops: Int, val hasDock: Boolean, val active: Boolean)

/**
 * Map-first booking, kept out of Compose so it is unit tested: the user picks a map, only that map's stops are
 * offered, its dock is the start, and changing the map throws away stops chosen on the previous one.
 */
object BookingMaps {
    private fun isStop(d: Destination) = !DeliveryDefaults.isDock(d) && d.route_slot == null

    /**
     * The maps to choose from: grouped from the destinations (so it works against an older backend), enriched with
     * the backend's list for labels and the rover's active map. The active map comes first.
     */
    fun maps(destinations: List<Destination>, backend: List<BookingMapInfo> = emptyList()): List<BookingMap> {
        val byId = backend.associateBy { it.map_id }
        return destinations.filter { !it.map_id.isNullOrBlank() }.groupBy { it.map_id!! }.map { (id, rows) ->
            val info = byId[id]
            BookingMap(
                id = id,
                name = info?.map_name ?: rows.firstNotNullOfOrNull { it.map_name } ?: id.take(8),
                stops = rows.count { isStop(it) },
                hasDock = rows.any { DeliveryDefaults.isDock(it) },
                active = info?.active ?: false
            )
        }.sortedWith(compareByDescending<BookingMap> { it.active }.thenBy { it.name.lowercase() })
    }

    /** The map to start on: the rover's active one, else the first that has a dock and stops. */
    fun defaultMap(maps: List<BookingMap>): BookingMap? =
        maps.firstOrNull { it.active } ?: maps.firstOrNull { it.hasDock && it.stops > 0 } ?: maps.firstOrNull()

    /** The chosen map if it still exists, else the default. */
    fun resolve(maps: List<BookingMap>, chosenId: String?): BookingMap? =
        maps.firstOrNull { it.id == chosenId } ?: defaultMap(maps)

    /** Only this map's destinations (its dock and its stops). With no map (old ESP32 route slots) nothing is filtered. */
    fun forMap(destinations: List<Destination>, mapId: String?): List<Destination> =
        if (mapId == null) destinations else destinations.filter { it.map_id == mapId }

    /** Bookable stops of the map: never the dock. */
    fun stopsOf(destinations: List<Destination>, mapId: String?): List<Destination> =
        forMap(destinations, mapId).filter { isStop(it) }

    fun dockOf(destinations: List<Destination>, mapId: String?): Destination? =
        DeliveryDefaults.dock(forMap(destinations, mapId))

    /** Switching map: keep only the selected stops that belong to the new map (none, when it is a different map). */
    fun stopsAfterSwitch(selected: List<String>, destinations: List<Destination>, newMapId: String?): List<String> {
        val ok = stopsOf(destinations, newMapId).map { it.id }.toSet()
        return selected.filter { it in ok }
    }

    /** Short line under the chips. */
    fun describe(m: BookingMap?): String = when {
        m == null -> "No maps are available yet. Ask an admin to record one."
        !m.hasDock -> "${m.name}: no dock is saved on this map yet."
        m.stops == 0 -> "${m.name}: no stops saved on this map yet."
        else -> "${m.name}: ${m.stops} stop${if (m.stops == 1) "" else "s"}" + if (m.active) " · the rover is on this map" else ""
    }
}
