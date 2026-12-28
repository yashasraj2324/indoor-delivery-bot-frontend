package com.example.robotoperator.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MappingRulesTest {
    @Test fun onlyAdministratorsGetMappingControls() {
        assertTrue(MappingRules.canMap("ADMIN"))
        assertFalse(MappingRules.canMap("USER"))
        assertFalse(MappingRules.canMap(null))
    }

    @Test fun picksTheRos2RobotNotTheEsp32() {
        assertTrue(MappingRules.isRos2("ROS2"))
        assertTrue(MappingRules.isRos2("ROS"))
        assertFalse(MappingRules.isRos2("ESP32"))
        assertFalse(MappingRules.isRos2(null))          // unknown platform is treated as the legacy ESP32
    }

    @Test fun recordBodiesAreCleanedAndTheDockHasADefaultName() {
        assertEquals(RecordMappingBody("Room 101", "destination"), MappingRules.recordBody("  Room 101 ", false))
        assertNull(MappingRules.recordBody("   ", false))
        assertNull(MappingRules.recordBody("x".repeat(65), false))
        assertEquals(RecordMappingBody("Dock", "dock"), MappingRules.recordBody("", true))
        assertNotNull(MappingRules.cleanName("Lab"))
        assertNull(MappingRules.cleanName("bad\nname"))
    }

    @Test fun recognisesLiveRecording() {
        assertTrue(MappingRules.isRecording(MappingLive(mode = "mode1 running")))
        assertFalse(MappingRules.isRecording(MappingLive(mode = "mode2 running")))
        assertFalse(MappingRules.isRecording(MappingLive(mode = "mode1 EXITED rc=1")))
        assertFalse(MappingRules.isRecording(null))
    }

    @Test fun summaryShowsTheRobotsOwnReply() {
        val r = MappingCommandResponse("SUCCEEDED", "recorded", MappedDestination("r1", "Room 1", 1.234, 2.0), listOf(MappedDestination(), MappedDestination()))
        assertEquals("Record destination: recorded (Room 1 at 1.23, 2.00) - 2 saved", MappingRules.summarize("Record destination", r))
        assertEquals("Clear map: SUCCEEDED", MappingRules.summarize("Clear map", MappingCommandResponse("SUCCEEDED")))
    }
}
