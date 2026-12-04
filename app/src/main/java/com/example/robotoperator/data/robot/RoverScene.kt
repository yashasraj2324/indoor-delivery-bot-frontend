package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.Pose
import com.example.robotoperator.data.model.RobotStatus
import com.example.robotoperator.data.model.RoverTelemetry
import kotlin.math.PI

/**
 * What the 3D twin needs to draw the rover.
 *
 * The same scene is fed either by the rover's own report (direct link) or by
 * the report the backend relayed, so the twin always shows the best data
 * available and the source stays visible to the operator.
 */
data class RoverScene(
    val state: String = "IDLE",
    val mode: String = "MANUAL",
    val direction: String = "S",
    val speed: Int = 170,
    val frontCm: Float = 999f,
    val sideCm: Float = 999f,
    val thresholdCm: Float = 25f,
    val xCm: Float = 0f,
    val yCm: Float = 0f,
    val headingDeg: Float = 0f,
    val poseEpoch: Int = -1,
    val carryingParcel: Boolean = false,
    val deliveryActive: Boolean = false,
    val destinationName: String? = null
) {
    /** The rover turns when it is not going straight. */
    val isMoving: Boolean get() = direction == "F" || direction == "B"

    companion object {
        fun fromFirmware(report: RoverFirmwareStatus): RoverScene {
            val destination = report.dests.firstOrNull { it.i == report.dest }
            return RoverScene(
                state = report.state.ifBlank { "IDLE" },
                mode = report.mode,
                direction = report.dir.ifBlank { "S" },
                speed = report.spd,
                frontCm = report.f,
                sideCm = report.s,
                thresholdCm = report.th,
                xCm = report.x,
                yCm = report.y,
                headingDeg = report.h,
                poseEpoch = report.pe,
                carryingParcel = report.d.active,
                deliveryActive = report.d.active,
                destinationName = destination?.n
            )
        }

        /**
         * The backend relays the same report. The pose is stored in metres and
         * radians, so it is converted back to the rover's centimetres and
         * degrees.
         */
        fun fromRelay(
            telemetry: RoverTelemetry,
            pose: Pose?,
            status: RobotStatus
        ): RoverScene {
            val headingDeg = pose?.theta?.let { (it * 180.0 / PI).toFloat() } ?: 0f
            return RoverScene(
                state = telemetry.rover_state.ifBlank { status.status },
                mode = telemetry.rover_mode.ifBlank { status.control_mode },
                direction = "S",
                speed = 170,
                frontCm = telemetry.front_distance_cm ?: 999f,
                sideCm = telemetry.front_distance_cm ?: 999f,
                thresholdCm = telemetry.obstacle_threshold_cm ?: 25f,
                xCm = (pose?.x ?: 0.0).toFloat() * 100f,
                yCm = (pose?.y ?: 0.0).toFloat() * 100f,
                headingDeg = headingDeg,
                poseEpoch = 1,
                carryingParcel = false,
                deliveryActive = false,
                destinationName = null
            )
        }
    }
}
