package com.example.robotoperator.data.robot

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/** A stand-in for the rover's firmware API, served by the JDK's built-in HTTP server. */
private class FakeRover : AutoCloseable {
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    val requests = CopyOnWriteArrayList<String>()       // path?rawQuery of everything received
    var frame: ByteArray? = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)
    var statusJson = STATUS

    init {
        server.createContext("/") { ex ->
            requests += ex.requestURI.rawPath + (ex.requestURI.rawQuery?.let { "?$it" } ?: "")
            when (ex.requestURI.path) {
                "/api/status" -> json(ex, 200, statusJson)
                "/api/map" -> json(ex, 200, MAP)
                "/api/action" -> {
                    val name = ex.requestURI.rawQuery.orEmpty().substringAfter("name=").substringBefore("&")
                    if (name == "record") json(ex, 409, """{"ok":false,"msg":"Stop current operation first"}""")
                    else json(ex, 200, """{"ok":true,"msg":"$name done"}""")
                }
                "/phoneframe.jpg" -> frame?.let { bytes(ex, 200, it, "image/jpeg") } ?: bytes(ex, 404, ByteArray(0), "text/plain")
                else -> bytes(ex, 404, ByteArray(0), "text/plain")
            }
        }
        server.start()
    }

    val baseUrl: String get() = "http://127.0.0.1:${server.address.port}"
    override fun close() = server.stop(0)

    private fun json(ex: HttpExchange, code: Int, body: String) = bytes(ex, code, body.toByteArray(), "application/json")
    private fun bytes(ex: HttpExchange, code: Int, body: ByteArray, type: String) {
        ex.responseHeaders.add("Content-Type", type)
        ex.sendResponseHeaders(code, if (body.isEmpty()) -1 else body.size.toLong())
        if (body.isNotEmpty()) ex.responseBody.use { it.write(body) }
        ex.close()
    }

    companion object {
        const val STATUS = """
            {"state":"WAITING","raw":"WAITING","mode":"DELIVERY","dir":"S","f":88.0,"s":120.5,"th":22,"spd":170,
             "n":6,"ei":6,"en":6,"blk":false,"cli":1,"pcam":true,"up":321,"x":150.0,"y":-50.0,"h":90.0,"pe":1,
             "dest":0,"dests":[{"i":0,"n":"Room 101","c":6,"d":2,"q":1,"r":101},{"i":1,"n":"Lab","c":9,"d":0,"q":0,"r":-1}],
             "q":{"cam":true,"room":101,"age":2,"ok":1,"miss":0,"tot":1},
             "d":{"active":true,"verified":false,"id":7,"ref":"ORD-77","token":"tok123","otp":"483920","tries":1,"max":5,"left":540},
             "managed":false,"fw":"2.1","hist":["#6 Room 101 DELIVERED"],"log":["boot","Delivery #7"]}"""
        const val MAP = """{"ok":true,"i":0,"n":"Room 101","steps":6,"path":[[0,0],[100.5,0],[100.5,50]],
             "cps":[{"x":100.5,"y":0,"room":101,"step":2}],"end":[100.5,50]}"""
    }
}

class RoverControlsTest {
    private val rovers = mutableListOf<FakeRover>()

    private fun rover(block: FakeRover.() -> Unit = {}) = FakeRover().also { rovers += it; it.block() }
    private fun clientFor(r: FakeRover) = RoverFirmwareClient { r.baseUrl }

    @After
    fun stopRovers() = rovers.forEach { it.close() }

    // ---------------------------------------------------------------------------------- rules
    private fun status(state: String, n: Int = 6, blk: Boolean = false) =
        RoverFirmwareStatus(state = state, raw = state, n = n, blk = blk)

    @Test
    fun controlsFollowTheFirmwareStateMachine() {
        val idle = RoverActions.controlsFor(status("IDLE"))
        assertTrue(idle.record && idle.replay && idle.returnHome && idle.editRoutes)
        assertFalse(idle.save || idle.pause || idle.resume || idle.stop)

        val recording = RoverActions.controlsFor(status("RECORDING"))
        assertTrue(recording.save)
        assertFalse(recording.record || recording.replay || recording.stop || recording.editRoutes)

        val playing = RoverActions.controlsFor(status("PLAYING"))
        assertTrue(playing.pause && playing.stop)
        assertFalse(playing.record || playing.editRoutes)

        val paused = RoverActions.controlsFor(status("PAUSED"))
        assertTrue(paused.resume && paused.stop)

        val waiting = RoverActions.controlsFor(status("WAITING"))
        assertTrue(waiting.returnHome && waiting.stop)
        assertFalse(waiting.replay || waiting.editRoutes)
    }

    @Test
    fun emergencyStopLocksEverything() {
        val c = RoverActions.controlsFor(status("ESTOP"))
        assertFalse(c.record || c.save || c.replay || c.pause || c.resume || c.stop || c.returnHome || c.editRoutes)
        assertTrue(RoverActions.blockedReason(status("ESTOP"))!!.contains("Emergency stop"))
    }

    @Test
    fun replayAndReturnNeedASavedRoute() {
        val none = RoverActions.controlsFor(status("IDLE", n = 0))
        assertFalse(none.replay || none.returnHome)
        assertTrue(none.record)
    }

    @Test
    fun avoidingUsesTheUnderlyingRawState() {
        val s = RoverFirmwareStatus(state = "AVOIDING", raw = "DELIVERY", n = 6)
        assertTrue(RoverActions.controlsFor(s).pause)
        assertNull(RoverActions.blockedReason(s))
        assertTrue(RoverActions.blockedReason(status("PLAYING", blk = true))!!.contains("obstacle"))
    }

    @Test
    fun onlyTheRouteCommandsAreAllowed() {
        listOf("record", "save", "replay", "pause", "resume", "cancel", "return", "select", "delete")
            .forEach { assertTrue(it, RoverActions.isAllowed(it)) }
        // E-stop/reset and drive go through the backend; delivery and confirm belong to the delivery flow.
        listOf("estop", "reset", "confirm", "delivery", "newcode", "auto", "zero", "format", "")
            .forEach { assertFalse(it, RoverActions.isAllowed(it)) }
    }

    @Test
    fun confirmationsAreAskedForMovementAndDeletion() {
        assertTrue(RoverActions.confirmation("replay", "Lab")!!.contains("Lab"))
        assertNotNull(RoverActions.confirmation("return"))
        assertTrue(RoverActions.confirmation("delete", "Lab")!!.contains("cannot be undone"))
        listOf("record", "save", "pause", "resume", "cancel", "select").forEach { assertNull(it, RoverActions.confirmation(it)) }
    }

    @Test
    fun routeNamesFollowTheFirmwareRules() {
        assertTrue(RoverActions.isValidRouteName("Room 101"))
        assertTrue(RoverActions.isValidRouteName(""))
        assertFalse(RoverActions.isValidRouteName("x".repeat(15)))
        assertFalse(RoverActions.isValidRouteName("bad\"name"))
        assertEquals("Room101", RoverActions.cleanRouteName("Room\"1<0>1"))
        assertEquals("Room 101", RoverActions.cleanRouteName("Room 101"))
        assertEquals(14, RoverActions.cleanRouteName("x".repeat(40)).length)
    }

    // ---------------------------------------------------------------------------------- client
    @Test
    fun statusIncludesTheFieldsTheNewViewsNeed() {
        val s = clientFor(rover()).status()!!
        assertEquals("WAITING", s.state)
        assertEquals("483920", s.d.otp)
        assertEquals("ORD-77", s.d.ref)
        assertEquals(listOf("boot", "Delivery #7"), s.log)
        assertEquals(listOf("#6 Room 101 DELIVERED"), s.hist)
        assertEquals("Room 101", s.dests[0].n)
        assertEquals(2, s.dests[0].d)
        assertTrue(s.pcam)
        assertEquals(101, s.q.room)
    }

    @Test
    fun routeMapKeepsCheckpoints() {
        val m = clientFor(rover()).routeMap(0)!!
        assertEquals(3, m.path.size)
        assertEquals(101, m.cps.single().room)
        assertEquals(50f, m.end[1], 0.001f)
    }

    @Test
    fun commandsAreSentWithEncodedParameters() {
        val r = rover()
        val reply = clientFor(r).action("save", "dest" to "Room 101")!!
        assertTrue(reply.ok)
        assertEquals("save done", reply.msg)
        assertTrue(r.requests.single().contains("name=save"))
        assertTrue(r.requests.single(), r.requests.single().contains("dest=Room%20101"))
        // characters that would break a URL or the firmware's JSON are encoded, not passed through
        val r2 = rover()
        clientFor(r2).action("save", "dest" to "a&name=estop\"")
        assertFalse(r2.requests.single(), r2.requests.single().contains("&name=estop"))
    }

    @Test
    fun aRefusalKeepsTheFirmwaresOwnMessage() {
        val reply = clientFor(rover()).action("record")!!
        assertFalse(reply.ok)
        assertEquals(409, reply.http)
        assertEquals("Stop current operation first", reply.msg)
    }

    @Test
    fun anUnreachableRoverGivesNullNotACrash() {
        val dead = FakeRover().also { it.close() }
        val c = clientFor(dead)
        assertNull(c.status())
        assertNull(c.action("pause"))
        assertNull(c.phoneFrame())
        assertNull(c.routeMap(0))
    }

    @Test
    fun cameraFramesMustBeJpegs() {
        val r = rover()
        assertTrue(clientFor(r).phoneFrame()!!.size >= 4)
        r.frame = "<html>not an image</html>".toByteArray()
        assertNull(clientFor(r).phoneFrame())
        r.frame = null                                     // 404 before the phone ever sent a frame
        assertNull(clientFor(r).phoneFrame())
    }

    // ---------------------------------------------------------------------------------- controller
    private fun controller(r: FakeRover) =
        RoverPanelsController(clientFor(r), CoroutineScope(Dispatchers.Unconfined), statusEveryMs = 50, frameEveryMs = 50)

    @Test
    fun theControllerOnlySendsAllowedCommands() = runBlocking {
        val r = rover()
        val c = controller(r)
        for (name in listOf("estop", "confirm", "delivery", "format_flash")) {
            val reply = c.perform(name)
            assertFalse(name, reply.ok)
            assertEquals(0, reply.http)
        }
        assertTrue("nothing may reach the rover", r.requests.none { it.startsWith("/api/action") })
        val ok = c.perform("pause")
        assertTrue(ok.ok)
        assertTrue(r.requests.any { it.startsWith("/api/action?name=pause") })
        assertTrue("status is refreshed after a command", r.requests.any { it.startsWith("/api/status") })
        Unit
    }

    @Test
    fun theControllerExplainsAnUnreachableRover() = runBlocking {
        val dead = FakeRover().also { it.close() }
        val reply = controller(dead).perform("pause")
        assertFalse(reply.ok)
        assertTrue(reply.msg.contains("SMART-MATE Wi-Fi"))
        Unit
    }

    @Test
    fun routeMapsAreOnlyReadForRealSlots() = runBlocking {
        val r = rover()
        val c = controller(r)
        assertNull(c.routeMap(-1))
        assertNull(c.routeMap(RoverActions.MAX_SLOTS))
        assertTrue(r.requests.none { it.startsWith("/api/map") })
        assertNotNull(c.routeMap(0))
        Unit
    }
}
