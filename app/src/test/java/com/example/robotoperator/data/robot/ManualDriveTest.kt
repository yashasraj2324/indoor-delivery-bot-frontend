package com.example.robotoperator.data.robot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualDriveTest {
    @Test fun repeatsWellInsideTheRoversDeadmanWindow() {
        assertTrue(ManualDrive.REPEAT_MS in 100L..200L)           // the rover stops ~350 ms after the last command
    }

    @Test fun aMovingCommandCarriesTheChosenSpeed() {
        val r = ManualDrive.request("F", 0.25)
        assertEquals("F", r.direction)
        assertEquals(0.25, r.speed!!, 1e-9)
    }

    @Test fun aStopNeverCarriesASpeed() {
        assertNull(ManualDrive.request("S", 0.25).speed)
    }

    @Test fun speedIsClampedToTheSafeRange() {
        assertEquals(ManualDrive.MAX_SPEED_MPS, ManualDrive.request("B", 5.0).speed!!, 1e-9)
        assertEquals(ManualDrive.MIN_SPEED_MPS, ManualDrive.request("L", 0.0).speed!!, 1e-9)
        assertEquals(ManualDrive.DEFAULT_SPEED_MPS, ManualDrive.clampSpeed(Double.NaN), 1e-9)
    }

    @Test fun onlyTheFiveDirectionsAreAccepted() {
        listOf("F", "B", "L", "R", "S").forEach { ManualDrive.request(it, 0.2) }
        assertThrows(IllegalArgumentException::class.java) { ManualDrive.request("X", 0.2) }
    }
}
