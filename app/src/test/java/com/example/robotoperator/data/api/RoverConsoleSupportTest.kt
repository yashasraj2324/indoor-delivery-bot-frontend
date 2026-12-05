package com.example.robotoperator.data.api

import com.example.robotoperator.data.model.RoverActionReply
import com.example.robotoperator.data.model.RoverFirmwareStatus
import com.example.robotoperator.data.model.RoverStatusEnvelope
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class RoverConsoleSupportTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    // Shape of the backend's GET /rover/{id}/status wrapping the firmware's /api/status JSON.
    private val envelopeJson = """
        {"link":{"state":"ONLINE","age_s":0.4,"stale":false},
         "firmware":{"state":"WAITING","raw":"WAITING","mode":"DELIVERY","dir":"S","f":88.0,"s":120.5,"th":22,"spd":170,
           "n":6,"ei":6,"en":6,"oe":0,"blk":false,"cli":1,"pcam":true,"up":321,"heap":150000,
           "x":150.0,"y":-50.0,"h":90.0,"pe":1,"obs":[[10,20]],"dest":0,
           "dests":[{"i":0,"n":"Room 101","c":6,"d":2,"q":1,"r":101}],
           "cnt":{"deliv":2,"cancel":0,"auto":1,"replay":0,"dstart":3,"avok":1,"avfail":0},
           "q":{"cam":true,"room":101,"age":2,"w":false,"t":-1,"ok":1,"miss":0,"tot":1},
           "d":{"active":true,"verified":false,"id":7,"ref":"ORD-77","token":"tok","otp":"483920","tries":0,"max":5,"left":540},
           "managed":false,"hw":"ABC123","fw":"2.1","hist":["#6 Room 101 DELIVERED"],"log":["boot","Delivery #7"]},
         "normalized":{"mode":"STOPPED","safety_state":"SAFE","pose":{"x":1.5,"y":-0.5,"theta":1.57},"source":"esp32-lan","pose_frame":"run_relative_dead_reckoning"}}
    """.trimIndent()

    private fun status(state: String, n: Int = 6, dest: Int = 0, blk: Boolean = false) =
        RoverFirmwareStatus(state = state, raw = state, n = n, dest = dest, blk = blk)

    @Test
    fun parsesTheBackendStatusEnvelopeAndIgnoresUnknownFields() {
        val env = moshi.adapter(RoverStatusEnvelope::class.java).fromJson(envelopeJson)
        assertNotNull(env)
        val s = env!!.firmware
        assertEquals("WAITING", s.state)
        assertEquals(120.5f, s.s, 0.001f)
        assertEquals("Room 101", s.dests.single().n)
        assertEquals(101, s.q.room)
        assertEquals("483920", s.d.otp)
        assertEquals(7L, s.d.id)
        assertEquals(listOf("boot", "Delivery #7"), s.log)
        assertEquals("SAFE", env.normalized.safety_state)
        assertEquals("ONLINE", env.link.state)
    }

    @Test
    fun anEmptyOrPartialReplyStillParsesWithDefaults() {
        val env = moshi.adapter(RoverStatusEnvelope::class.java).fromJson("""{"firmware":{"state":"IDLE"}}""")!!
        assertEquals("IDLE", env.firmware.state)
        assertEquals(999f, env.firmware.f, 0.001f)
        assertTrue(env.firmware.dests.isEmpty())
        assertEquals("OFFLINE", env.link.state)
    }

    @Test
    fun controlsFollowTheFirmwareStateMachine() {
        val idle = RoverConsoleSupport.controlsFor(status("IDLE"))
        assertTrue(idle.drive && idle.record && idle.replay && idle.deliver && idle.auto && idle.editRoutes)
        assertFalse(idle.save || idle.pause || idle.resume || idle.stop || idle.resetEstop)

        val recording = RoverConsoleSupport.controlsFor(status("RECORDING"))
        assertTrue(recording.drive && recording.save)
        assertFalse(recording.record || recording.replay || recording.stop)       // firmware: "Finish recording with SAVE first"

        val playing = RoverConsoleSupport.controlsFor(status("PLAYING"))
        assertTrue(playing.pause && playing.stop)
        assertFalse(playing.drive || playing.record)

        val paused = RoverConsoleSupport.controlsFor(status("PAUSED"))
        assertTrue(paused.resume && paused.drive && paused.stop)

        val waiting = RoverConsoleSupport.controlsFor(status("WAITING"))
        assertTrue(waiting.returnHome && waiting.stop)
        assertFalse(waiting.deliver)
    }

    @Test
    fun emergencyStopLocksEverythingExceptReset() {
        val c = RoverConsoleSupport.controlsFor(status("ESTOP"))
        assertTrue(c.resetEstop)
        assertFalse(c.drive || c.record || c.replay || c.deliver || c.auto || c.pause || c.stop || c.returnHome || c.editRoutes)
    }

    @Test
    fun replayAndDeliverNeedARouteAndASelection() {
        assertFalse(RoverConsoleSupport.controlsFor(status("IDLE", n = 0)).replay)
        assertFalse(RoverConsoleSupport.controlsFor(status("IDLE", dest = -1)).deliver)
    }

    @Test
    fun avoidingUsesTheUnderlyingRawState() {
        // the firmware reports state=AVOIDING while raw=DELIVERY; pause must still be offered
        val s = RoverFirmwareStatus(state = "AVOIDING", raw = "DELIVERY", n = 6, dest = 0)
        assertTrue(RoverConsoleSupport.controlsFor(s).pause)
        assertEquals("Detouring around an obstacle.", RoverConsoleSupport.blockedBanner(s))
    }

    @Test
    fun newCodeOnlyWhileADeliveryAwaitsVerification() {
        val waiting = RoverFirmwareStatus(state = "WAITING", raw = "WAITING",
            d = com.example.robotoperator.data.model.RoverDelivery(active = true, verified = false))
        assertTrue(RoverConsoleSupport.controlsFor(waiting).newCode)
        assertFalse(RoverConsoleSupport.controlsFor(status("IDLE")).newCode)
    }

    @Test
    fun tonesAndBanners() {
        assertEquals("danger", RoverConsoleSupport.stateTone("ESTOP"))
        assertEquals("danger", RoverConsoleSupport.stateTone("RECORDING"))
        assertEquals("warn", RoverConsoleSupport.stateTone("PAUSED"))
        assertEquals("ok", RoverConsoleSupport.stateTone("HOME"))
        assertEquals("idle", RoverConsoleSupport.stateTone("IDLE"))
        assertNull(RoverConsoleSupport.blockedBanner(status("IDLE")))
        assertTrue(RoverConsoleSupport.blockedBanner(status("ESTOP"))!!.contains("Reset"))
        assertTrue(RoverConsoleSupport.blockedBanner(status("PLAYING", blk = true))!!.contains("Obstacle"))
        assertTrue(RoverConsoleSupport.rangeWarning(10f, 22))
        assertFalse(RoverConsoleSupport.rangeWarning(40f, 22))
    }

    @Test
    fun inputRulesMirrorTheFirmware() {
        assertTrue(RoverConsoleSupport.isValidRouteName("Room 101"))
        assertTrue(RoverConsoleSupport.isValidRouteName(""))
        assertFalse(RoverConsoleSupport.isValidRouteName("x".repeat(15)))
        assertFalse(RoverConsoleSupport.isValidRouteName("bad\"name"))
        assertTrue(RoverConsoleSupport.isValidReference("ORD-77"))
        assertFalse(RoverConsoleSupport.isValidReference("a b"))
        assertEquals("Room 101", RoverConsoleSupport.cleanRouteName("Room 101"))
        assertEquals("Room101", RoverConsoleSupport.cleanRouteName("Room\"1<0>1"))
        assertEquals(14, RoverConsoleSupport.cleanRouteName("x".repeat(40)).length)
        assertEquals("ORD-77", RoverConsoleSupport.cleanReference("ORD-77 !?"))
        assertEquals(36, RoverConsoleSupport.cleanReference("a".repeat(80)).length)
    }

    @Test
    fun firmwareRefusalsKeepTheirOwnMessage() {
        val body = """{"ok":false,"msg":"Stop current operation first"}""".toResponseBody("application/json".toMediaType())
        val reply = RoverConsoleSupport.parseReply(Response.error<RoverActionReply>(409, body))
        assertFalse(reply.ok)
        assertEquals("Stop current operation first", reply.msg)
    }

    @Test
    fun backendErrorsGetPlainMessages() {
        val json = """{"detail":{"error":"ROVER_UNREACHABLE"}}""".toResponseBody("application/json".toMediaType())
        assertEquals("The rover cannot be reached from the backend.",
            RoverConsoleSupport.parseReply(Response.error<RoverActionReply>(503, json)).msg)
        val empty = "".toResponseBody(null)
        assertTrue(RoverConsoleSupport.parseReply(Response.error<RoverActionReply>(403, empty)).msg.contains("not allowed"))
        assertEquals(true, RoverConsoleSupport.parseReply(Response.success(RoverActionReply(ok = true, msg = "ok"))).ok)
    }
}
