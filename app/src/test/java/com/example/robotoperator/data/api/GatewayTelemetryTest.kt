package com.example.robotoperator.data.api

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GatewayTelemetryTest {
    private val adapter = Moshi.Builder().build().adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private fun parse(json: String) = roverTelemetryFromPayload(adapter.fromJson(json)!!)

    @Test
    fun gatewayPayloadYieldsUltrasonicAndFrontCm() {
        val t = parse(
            """{"robot_id":"r1","mode":"AUTONOMOUS","safety_state":"SAFE","localization_status":"TRACKING",
               "ultrasonic":[1.24,1.07,0.82],"pose":{"x":1.0,"y":2.0,"theta":0.5},"diagnostics":{"nav":{}}}"""
        )
        assertEquals(listOf(1.24f, 1.07f, 0.82f), t.ultrasonic_m)
        assertEquals(124f, t.front_distance_cm!!, 0.01f)
        assertEquals("TRACKING", t.localization_status)
        assertEquals("AUTONOMOUS", t.rover_mode)
    }

    @Test
    fun legacyFieldsStillParseAndWinOverUltrasonic() {
        val t = parse("""{"rover_state":"IDLE","front_distance_cm":42.5,"route_count":3,"uptime_s":99,"ultrasonic":[2.0]}""")
        assertEquals(42.5f, t.front_distance_cm!!, 0.001f)
        assertEquals(3, t.route_count)
        assertEquals(99L, t.uptime_s)
    }

    @Test
    fun invalidUltrasonicIsIgnored() {
        assertNull(parse("""{"ultrasonic":[1.0,-2.0]}""").ultrasonic_m)
        assertNull(parse("""{"ultrasonic":[]}""").front_distance_cm)
        assertNull(parse("""{"ultrasonic":["a"]}""").ultrasonic_m)
    }

    @Test
    fun emptyPayloadGivesDefaults() {
        val t = parse("{}")
        assertEquals("", t.rover_state)
        assertNull(t.localization_status)
    }
}
