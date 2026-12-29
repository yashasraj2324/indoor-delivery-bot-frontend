package com.example.robotoperator.data.model

import com.squareup.moshi.JsonClass

/** Admin Mode 1 route recording through the backend (the robots mapping endpoints). */
@JsonClass(generateAdapter = true)
data class StartMappingBody(val map_name: String? = null, val clear: Boolean = false, val reset_pose: Boolean = false)

@JsonClass(generateAdapter = true)
data class RecordMappingBody(val name: String, val kind: String = "destination", val map_name: String? = null)

@JsonClass(generateAdapter = true)
data class SelectMapBody(val map_name: String)

/** One saved map on the rover: recorded route points, saved destinations, and how many are bookable. */
@JsonClass(generateAdapter = true)
data class MapInfo(
    val name: String = "",
    val nodes: Int = 0,
    val destinations: Int = 0,
    val booked: Int = 0,
    val active: Boolean = false
)

@JsonClass(generateAdapter = true)
data class MapsResponse(val connected: Boolean = false, val active: String? = null, val maps: List<MapInfo> = emptyList())

@JsonClass(generateAdapter = true)
data class StopMappingBody(val activate_navigation: Boolean = false, val map_name: String? = null)

@JsonClass(generateAdapter = true)
data class SyncMappingResponse(val status: String = "", val map_name: String? = null, val destinations: List<MappedDestination>? = null)

@JsonClass(generateAdapter = true)
data class ClearMappingBody(val map_name: String? = null)

@JsonClass(generateAdapter = true)
data class MappedDestination(
    val id: String = "",
    val name: String = "",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val theta: Double = 0.0,
    val is_home: Boolean = false
)

@JsonClass(generateAdapter = true)
data class MappingCommandResponse(
    val status: String = "",
    val detail: String? = null,
    val destination: MappedDestination? = null,
    val destinations: List<MappedDestination>? = null
)

/** Live Mode 1 progress the rover streams in telemetry diagnostics. */
@JsonClass(generateAdapter = true)
data class MappingLive(
    val mode: String? = null,
    val map_name: String? = null,
    val waypoints: Int? = null,
    val edges: Int? = null,
    val path: List<List<Double>>? = null,
    val destinations: List<MappedDestination>? = null,
    val pose: List<Double>? = null
)

@JsonClass(generateAdapter = true)
data class MapDelivery(val phase: String? = null, val goal_id: String? = null, val dist_remaining_m: Double? = null)

/** One recorded graph node: `kind` is dock / destination / waypoint. */
@JsonClass(generateAdapter = true)
data class MapNode(val id: String = "", val x: Double = 0.0, val y: Double = 0.0, val kind: String = "waypoint")

@JsonClass(generateAdapter = true)
data class MapEdge(val u: String = "", val v: String = "")

/** The active map's recorded route graph (graph.json), as the rover streams it. */
@JsonClass(generateAdapter = true)
data class MapGraph(
    val nodes: List<MapNode> = emptyList(),
    val edges: List<MapEdge> = emptyList(),
    val truncated: Boolean = false
)

@JsonClass(generateAdapter = true)
data class MappingStatusResponse(
    val connected: Boolean = false,
    val mapping: MappingLive? = null,
    // The LIVE ROUTE & POSE card: graph + live pose trail + live pose, in every mode (idle, Mode 1, Mode 2).
    val graph: MapGraph = MapGraph(),
    val path: List<List<Double>> = emptyList(),
    val pose: List<Double>? = null,
    val map_name: String? = null,
    // Ultrasonic [front, left, right] in metres (null = no echo) and the Mode 2 planner phase, for the status block.
    val us: List<Double?> = emptyList(),
    val delivery: MapDelivery = MapDelivery(),
    val destinations: List<MappedDestination> = emptyList()
)

/** Pure rules for the Admin mapping panel (kept out of Compose so they are unit tested). */
object MappingRules {
    const val DEFAULT_MAP = "office_corridor"

    fun isRos2(platform: String?): Boolean = !(platform ?: "ESP32").equals("ESP32", ignoreCase = true)

    /** Mapping controls exist only for administrators; regular users never see them. */
    fun canMap(role: String?): Boolean = isAdministratorRole(role)

    fun cleanName(raw: String): String? = raw.trim().takeIf { it.isNotEmpty() && it.length <= 64 && it.none { c -> c.isISOControl() } }

    fun recordBody(name: String, asDock: Boolean, mapName: String? = null): RecordMappingBody? {
        val clean = if (asDock) (cleanName(name) ?: "Dock") else cleanName(name)
        return clean?.let { RecordMappingBody(name = it, kind = if (asDock) "dock" else "destination", map_name = mapName) }
    }

    private val MAP_NAME = Regex("^[A-Za-z0-9_-]{1,40}$")

    /** "Second Floor" -> "Second_Floor": spaces become underscores; anything else unusual is refused (null). */
    fun cleanMapName(raw: String): String? = raw.trim().replace(Regex("\\s+"), "_").takeIf { MAP_NAME.matches(it) }

    /** Why a new map name cannot be used, or null when it can. */
    fun newMapError(raw: String, existing: List<MapInfo>): String? {
        if (raw.isBlank()) return "Enter a name for the new map."
        val clean = cleanMapName(raw) ?: return "Use letters, numbers, - and _ only (max 40)."
        return if (existing.any { it.name.equals(clean, ignoreCase = true) }) "A map called $clean already exists." else null
    }

    /** The map the panel's buttons act on: the one being created or picked, else the rover's active one. */
    fun workingMap(chosen: String?, status: MappingStatusResponse?, maps: MapsResponse?): String =
        chosen ?: status?.map_name ?: status?.mapping?.map_name ?: maps?.active ?: DEFAULT_MAP

    fun mapLine(m: MapInfo) = "${m.name} · ${m.nodes} points · ${m.destinations} rooms" + if (m.active) " · ACTIVE" else ""

    fun isRecording(live: MappingLive?): Boolean = live?.mode?.contains("mode1", ignoreCase = true) == true &&
        live.mode.contains("running", ignoreCase = true)

    /** One line that tells the Admin what the last mapping call did, from the backend's own reply. */
    fun summarize(action: String, r: MappingCommandResponse): String {
        val where = r.destination?.let { " (${it.name} at ${"%.2f".format(it.x)}, ${"%.2f".format(it.y)})" }.orEmpty()
        val count = r.destinations?.size?.let { " - $it saved" }.orEmpty()
        return "$action: ${r.detail?.takeIf { it.isNotBlank() } ?: r.status}$where$count"
    }
}
