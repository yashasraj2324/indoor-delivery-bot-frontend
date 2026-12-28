package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.DriveRequest

/** Rules for the hold-to-drive pad (ROS 2 rover over /robot/drive). Pure, so it is unit tested. */
object ManualDrive {
    /** Resend while a key is held. The rover stops itself ~0.35 s after the last command. */
    const val REPEAT_MS = 150L
    const val MIN_SPEED_MPS = 0.10
    const val MAX_SPEED_MPS = 0.30
    const val DEFAULT_SPEED_MPS = 0.20

    private val DIRECTIONS = setOf("F", "B", "L", "R", "S")

    fun clampSpeed(v: Double): Double = if (v.isNaN()) DEFAULT_SPEED_MPS else v.coerceIn(MIN_SPEED_MPS, MAX_SPEED_MPS)

    /** A drive request; a stop never carries a speed. */
    fun request(direction: String, speedMps: Double): DriveRequest {
        require(direction in DIRECTIONS) { "unknown direction $direction" }
        return if (direction == "S") DriveRequest(direction = "S") else DriveRequest(direction, clampSpeed(speedMps))
    }
}
