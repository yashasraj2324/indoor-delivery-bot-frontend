package com.example.robotoperator.data.api

import com.example.robotoperator.data.model.RoverTelemetry

private fun Any?.asFloat(): Float? = (this as? Number)?.toFloat()?.takeIf { it.isFinite() }
private fun Any?.asInt(): Int? = (this as? Number)?.toInt()
private fun Any?.asLong(): Long? = (this as? Number)?.toLong()

/**
 * Builds [RoverTelemetry] from a `robot.telemetry` payload. Handles both the legacy
 * ESP32 poll fields (`front_distance_cm`, ...) and the ROS 2 gateway fields
 * (`ultrasonic` in metres as [front, left, right], `localization_status`).
 */
internal fun roverTelemetryFromPayload(payload: Map<String, Any?>): RoverTelemetry {
    val ultrasonic = (payload["ultrasonic"] as? List<*>)
        ?.map { it.asFloat() }
        ?.takeIf { list -> list.isNotEmpty() && list.all { it != null && it >= 0f } }
        ?.map { it!! }
    val frontCm = payload["front_distance_cm"].asFloat() ?: ultrasonic?.firstOrNull()?.let { it * 100f }
    return RoverTelemetry(
        rover_state = (payload["rover_state"] as? String).orEmpty(),
        rover_mode = (payload["rover_mode"] as? String ?: payload["mode"] as? String).orEmpty(),
        front_distance_cm = frontCm,
        obstacle_threshold_cm = payload["obstacle_threshold_cm"].asFloat(),
        route_count = payload["route_count"].asInt() ?: 0,
        wifi_clients = payload["wifi_clients"].asInt(),
        uptime_s = payload["uptime_s"].asLong(),
        selected_route = payload["selected_route"].asInt(),
        ultrasonic_m = ultrasonic,
        localization_status = (payload["localization_status"] as? String)?.takeIf { it.isNotBlank() }
    )
}
