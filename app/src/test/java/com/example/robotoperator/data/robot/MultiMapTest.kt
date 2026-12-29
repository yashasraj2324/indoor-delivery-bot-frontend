package com.example.robotoperator.data.robot

import com.example.robotoperator.data.model.MapInfo
import com.example.robotoperator.data.model.MapsResponse
import com.example.robotoperator.data.model.MappingLive
import com.example.robotoperator.data.model.MappingRules
import com.example.robotoperator.data.model.MappingStatusResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiMapTest {
    private val saved = listOf(MapInfo("office_corridor", 12, 3, 3, active = true), MapInfo("Lab", 5, 1, 1))

    @Test fun newMapNamesAreCleanedAndCheckedAgainstTheSavedOnes() {
        assertEquals("Second_Floor", MappingRules.cleanMapName("  Second   Floor "))
        assertEquals("lab-2", MappingRules.cleanMapName("lab-2"))
        assertNull(MappingRules.cleanMapName("../etc"))
        assertNull(MappingRules.cleanMapName("a/b"))
        assertNull(MappingRules.cleanMapName("x".repeat(41)))
        assertNull(MappingRules.newMapError("Warehouse", saved))
        assertTrue(MappingRules.newMapError("lab", saved)!!.contains("already exists"))      // case-insensitive
        assertTrue(MappingRules.newMapError("   ", saved)!!.isNotBlank())
        assertTrue(MappingRules.newMapError("bad/name", saved)!!.contains("letters"))
    }

    @Test fun thePanelWorksOnThePickedMapElseTheRoversOwn() {
        val status = MappingStatusResponse(map_name = "Lab")
        val maps = MapsResponse(true, "office_corridor", saved)
        assertEquals("Warehouse", MappingRules.workingMap("Warehouse", status, maps))     // just created
        assertEquals("Lab", MappingRules.workingMap(null, status, maps))                  // what the rover reports
        assertEquals("Lab", MappingRules.workingMap(null, MappingStatusResponse(mapping = MappingLive(map_name = "Lab")), null))
        assertEquals("office_corridor", MappingRules.workingMap(null, null, maps))
        assertEquals(MappingRules.DEFAULT_MAP, MappingRules.workingMap(null, null, null))
    }

    @Test fun everyRecordCarriesTheMapItBelongsTo() {
        assertEquals("Warehouse", MappingRules.recordBody("Dock A", asDock = true, mapName = "Warehouse")!!.map_name)
        assertEquals("Warehouse", MappingRules.recordBody("Bay 1", asDock = false, mapName = "Warehouse")!!.map_name)
        assertNull(MappingRules.recordBody("Bay 1", asDock = false)!!.map_name)
    }

    @Test fun mapRowsShowPointsRoomsAndTheActiveOne() {
        assertEquals("office_corridor · 12 points · 3 rooms · ACTIVE", MappingRules.mapLine(saved[0]))
        assertEquals("Lab · 5 points · 1 rooms", MappingRules.mapLine(saved[1]))
    }
}
