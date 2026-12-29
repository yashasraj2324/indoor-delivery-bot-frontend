package com.example.robotoperator.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class HealthResponse(
    val status: String = "ok"
)

// Auth
@JsonClass(generateAdapter = true)
data class LoginRequest(
    val email: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class RegisterRequest(
    val email: String,
    val password: String,
    val name: String
)

@JsonClass(generateAdapter = true)
data class LoginResponse(
    val access_token: String,
    val token_type: String = "bearer",
    val refresh_token: String? = null
)

@JsonClass(generateAdapter = true)
data class RefreshResponse(
    val access_token: String
)

@JsonClass(generateAdapter = true)
data class DashboardWebSocketTicket(
    val ticket: String,
    val expires_in: Int
)

@JsonClass(generateAdapter = true)
data class User(
    val id: String,
    val email: String,
    val name: String,
    val role: String,
    val is_active: Boolean = true
)

@JsonClass(generateAdapter = true)
data class CreateUserRequest(
    val email: String,
    val password: String,
    val name: String,
    val role: String = "USER"
)

@JsonClass(generateAdapter = true)
data class UpdateUserRequest(
    val role: String? = null,
    val is_active: Boolean? = null
)

// Admin robot provisioning
@JsonClass(generateAdapter = true)
data class CreateRobotRequest(val name: String)

@JsonClass(generateAdapter = true)
data class ProvisionedRobot(
    val id: String,
    val name: String,
    val status: String,
    val created_at: String
)

// Robot Status & Mode
@JsonClass(generateAdapter = true)
data class RobotStatus(
    val id: String = "",
    val name: String = "",
    val status: String = "OFFLINE", // "ONLINE" | "OFFLINE"
    val control_mode: String = "MANUAL", // "MANUAL" | "AUTONOMOUS" | "STOPPED"
    val safety_state: String? = null, // Last reported telemetry; absence is unknown.
    val safety_state_reported_at: String? = null,
    val physical_execution_confirmed: Boolean? = null,
    val connection_state: String = "UNKNOWN", // ONLINE | STALE | OFFLINE | UNKNOWN
    val slam_state: String = "IDLE", // "TRACKING" | "LOST" | "RELOCATING" | "IDLE"
    val battery_level: Float? = null, // Null when the rover has no battery sensor.
    val last_seen: String? = null,
    val firmware_version: String? = null,
    val platform: String? = null, // "ESP32" | "ROS"
    val pose_x: Double? = null,
    val pose_y: Double? = null,
    val pose_theta: Double? = null
)

@JsonClass(generateAdapter = true)
data class RobotConnectionRequest(
    val robot_ip: String,
    val port: Int
)

@JsonClass(generateAdapter = true)
data class RobotConnectionResponse(
    val enabled: Boolean,
    val state: String,
    val robot_ip: String? = null,
    val port: Int? = null
)

@JsonClass(generateAdapter = true)
data class Pose(
    val x: Double = 0.0,
    val y: Double = 0.0,
    val theta: Double = 0.0,
    val timestamp: String? = null
)

/**
 * The part of the rover's own report the backend relays live.
 *
 * The ESP32 has no push channel: the backend polls it and forwards what it
 * reports. These numbers are observations of the rover, not verified
 * physical measurements.
 */
@JsonClass(generateAdapter = true)
data class RoverTelemetry(
    val rover_state: String = "",
    val rover_mode: String = "",
    val front_distance_cm: Float? = null,
    val obstacle_threshold_cm: Float? = null,
    val route_count: Int = 0,
    val wifi_clients: Int? = null,
    val uptime_s: Long? = null,
    val selected_route: Int? = null,
    // ROS 2 gateway telemetry: [front, left, right] in metres, null when not reported.
    val ultrasonic_m: List<Float>? = null,
    val localization_status: String? = null
)

@JsonClass(generateAdapter = true)
data class ModeResponse(
    val mode: String,
    val safety_state: String
)

/** Manual drive, forwarded by the backend to the rover. */
@JsonClass(generateAdapter = true)
data class DriveRequest(
    val direction: String, // F forward, B backward, L left, R right, S stop
    val speed: Double? = null // m/s, ROS 2 rovers (0.05-0.30); ignored for stop
)

@JsonClass(generateAdapter = true)
data class SpeedRequest(
    val value: Int // 100 - 255
)

@JsonClass(generateAdapter = true)
data class DriveResponse(
    val ok: Boolean = false,
    val direction: String? = null,
    val result: Map<String, Any?>? = null
)

/**
 * The addresses the backend can be reached on.
 *
 * The operator picks the right one after switching networks, so the app never
 * asks anybody to type an address blind.
 */
@JsonClass(generateAdapter = true)
data class NetworkInfo(
    val urls: List<String> = emptyList(),
    val console: String? = null,
    val rover_hint: String? = null
)

@JsonClass(generateAdapter = true)
data class EmergencyStopRequest(
    val reason: String = "Operator initiated emergency stop"
)

@JsonClass(generateAdapter = true)
data class SafetyStateResponse(
    val control_mode: String = "MANUAL",
    val safety_state: String? = null,
    val needs_mode_reselection: Boolean = false,
    val physical_execution_confirmed: Boolean? = null
)

/**
 * The rover's own report, exactly as the firmware sent it.
 *
 * The backend relays this payload unchanged, so the raw keys are kept: `f` is
 * the front distance, `s` the side distance and `up` the uptime in seconds.
 * The relayed dashboard feed does not carry the side distance, so this is the
 * only place the app can read it.
 */
@JsonClass(generateAdapter = true)
data class RawRoverStatus(
    val state: String = "",
    val raw: String = "",
    val mode: String = "",
    val dir: String = "S",
    val f: Float = 999f,
    val s: Float = 999f,
    val th: Float = 25f,
    val spd: Int = 170,
    val n: Int = 0,
    val blk: Boolean = false,
    val cli: Int = 0,
    val pcam: Boolean = false,
    val up: Long = 0,
    val dest: Int = -1,
    val managed: Boolean = false,
    val fw: String = ""
)

@JsonClass(generateAdapter = true)
data class RawRoverTelemetry(
    val robot_id: String = "",
    val name: String = "",
    val connection_state: String = "UNKNOWN",
    val reported_at: String? = null,
    val status: RawRoverStatus = RawRoverStatus()
)

/** The marker ids the rover's camera sees in the newest frame. */
@JsonClass(generateAdapter = true)
data class CameraMarkersResponse(
    val frame: Boolean = false,
    val ids: List<Int> = emptyList()
)

/** A group of operators that shares access to the same rovers. */
@JsonClass(generateAdapter = true)
data class GroupResponse(
    val id: String,
    val name: String,
    val description: String? = null,
    val member_count: Int = 0,
    val robot_count: Int = 0,
    val created_at: String? = null
)

@JsonClass(generateAdapter = true)
data class GroupCreateRequest(
    val name: String,
    val description: String? = null
)

// Destinations
@JsonClass(generateAdapter = true)
data class Destination(
    val id: String,
    val name: String,
    val x: Double,
    val y: Double,
    val theta: Double = 0.0,
    val map_id: String? = null,
    val map_name: String? = null,
    val robot_id: String? = null,
    val route_slot: Int? = null,
    val route_steps: Int? = null,
    val route_checkpoints: Int? = null,
    val route_room: Int? = null,
    val is_home: Boolean = false,
    val created_at: String? = null,
    val updated_at: String? = null,
    // Multi-stop routes: a stop is one marker room on a recorded route.
    val route_map_id: String? = null,
    val stop_room: Int? = null,
    val stop_order: Int? = null,
    val marker_id: Int? = null,
    // route_end | intermediate | unrecorded | null (not a stop)
    val stop_state: String? = null
)

@JsonClass(generateAdapter = true)
data class CreateStopRequest(
    val robot_id: String,
    val name: String,
    val room: Int? = null
)

@JsonClass(generateAdapter = true)
data class RouteMapStop(
    val destination_id: String,
    val name: String,
    val room: Int,
    val order: Int? = null,
    val marker_id: Int? = null,
    // metres from the route's start (dead reckoned, not a map-frame position)
    val x: Double = 0.0,
    val y: Double = 0.0,
    val state: String? = null,
    val is_route_end: Boolean = false
)

@JsonClass(generateAdapter = true)
data class RouteMap(
    val id: String,
    val robot_id: String,
    val route_slot: Int,
    val name: String,
    val steps: Int = 0,
    // centimetres from the route's start
    val path: List<List<Double>> = emptyList(),
    val stops: List<RouteMapStop> = emptyList(),
    val synced_at: String? = null
)

@JsonClass(generateAdapter = true)
data class RoverCapabilities(
    val reachable: Boolean = false,
    val firmware: String? = null,
    val multi_stop: Boolean = false,
    val caps: List<String> = emptyList(),
    val max_routes: Int = 5,
    val max_steps: Int = 80,
    val qr: String? = null,
    val aruco: String? = null
)

@JsonClass(generateAdapter = true)
data class CreateDestinationRequest(
    val name: String,
    val map_id: String? = null,
    val robot_id: String? = null,
    val route_slot: Int? = null,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val theta: Double = 0.0,
    val is_home: Boolean = false
)

@JsonClass(generateAdapter = true)
data class UpdateDestinationRequest(
    val name: String? = null,
    val x: Double? = null,
    val y: Double? = null,
    val theta: Double? = null
)

@JsonClass(generateAdapter = true)
data class NavigateRequest(
    val destination_id: String? = null,
    val x: Double? = null,
    val y: Double? = null,
    val theta: Double? = null
)

// Deliveries
@JsonClass(generateAdapter = true)
data class DeliveryHistoryItem(
    val from: String? = null,
    val to: String? = null,
    val timestamp: String? = null,
    val actor_id: String? = null,
    val reason: String? = null
)

@JsonClass(generateAdapter = true)
data class Delivery(
    val id: String,
    val status: String = "IDLE", // IDLE | GO_TO_SOURCE | AT_SOURCE | GO_TO_DESTINATION | ARRIVED | DELIVERED | RETURN_HOME | HOME | CANCELLED | EMERGENCY_STOP
    val history: List<DeliveryHistoryItem> = emptyList(),
    val robot_id: String? = null,
    val source_id: String? = null,
    val source_name: String? = null,
    val destination_id: String? = null,
    val destination_name: String? = null,
    val created_at: String? = null,
    val started_at: String? = null,
    val completed_at: String? = null,
    val delivered_at: String? = null,
    val loading_confirmed_at: String? = null,
    val priority: String? = null,
    val physical_execution_confirmed: Boolean? = null,
    val cancellation_requested: Boolean? = null,
    // "rover_otp" = the recipient verified on the rover, "app_confirmation" =
    // an operator confirmed the hand-over in this app.
    val verification_method: String? = null,
    // Who the parcel is for, when the backend records it. Null on older rows;
    // the detail screen shows "Not recorded" rather than inventing a person.
    val recipient_name: String? = null,
    val recipient_email: String? = null,
    // Advisory camera check of the destination's ArUco marker at arrival:
    // VERIFIED | NOT_SEEN | SKIPPED, null while it has not run.
    val marker_check: String? = null,
    val marker_checked_at: String? = null,
    // Who booked it (a user's booking waits for an admin to approve and dispatch it).
    val requester_id: String? = null,
    // Every stop in order (stop 0 is the destination); the rover returns to the dock after the last one.
    val stop_ids: List<String> = emptyList(),
    val stop_names: List<String?> = emptyList(),
    val stop_count: Int = 1,
    val current_stop_index: Int = 0,
    // Server-side flags: finished (HOME / DELIVERED) and "booked, waiting for an admin".
    val completed: Boolean? = null,
    val awaiting_approval: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class CreateDeliveryRequest(
    val destination_id: String,
    val robot_id: String,
    val source_id: String? = null,
    // Further stops after destination_id, in order (A -> B -> C -> A).
    val extra_stop_ids: List<String> = emptyList()
)

// Events (Audit log)
@JsonClass(generateAdapter = true)
data class SystemEvent(
    val id: String,
    val type: String = "",
    val severity: String = "INFO",
    val payload_json: Map<String, Any?> = emptyMap(),
    val robot_id: String? = null,
    val user_id: String? = null,
    val created_at: String? = null
)

@JsonClass(generateAdapter = true)
data class EventsResponse(
    val items: List<SystemEvent> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val page_size: Int = 50
)

@JsonClass(generateAdapter = true)
data class RobotAccessGrant(
    val user_id: String,
    val robot_id: String,
    val granted_by: String,
    val granted_at: String
)

/** Reply of the delivery delete endpoints: the deleted id, or how many rows a bulk clear removed. */
@JsonClass(generateAdapter = true)
data class DeletedResponse(val deleted: Any? = null)
