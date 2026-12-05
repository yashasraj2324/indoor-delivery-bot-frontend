package com.example.robotoperator.data.api

import com.example.robotoperator.data.model.RoverActionReply
import com.example.robotoperator.data.model.RoverFirmwareStatus
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.ResponseBody
import retrofit2.Response

/**
 * Pure rules for the rover console. They mirror what the firmware accepts so the UI can grey out buttons,
 * but the firmware (and backend) stay authoritative: a refused command is shown with the firmware's own message.
 */
object RoverConsoleSupport {

    /** Same character rules as the firmware's cleanName() / cleanRef(). */
    private val NAME_RE = Regex("^[A-Za-z0-9 _-]{0,14}$")
    private val REF_RE = Regex("^[A-Za-z0-9-]{0,36}$")
    const val MAX_SLOTS = 5
    const val MIN_SPEED = 100
    const val MAX_SPEED = 255

    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val replyAdapter = moshi.adapter(RoverActionReply::class.java)

    fun isValidRouteName(name: String) = NAME_RE.matches(name)
    fun isValidReference(ref: String) = REF_RE.matches(ref)

    /** Keeps only the characters the firmware keeps (so what you type is what gets saved). */
    fun cleanRouteName(raw: String) = raw.filter { it.isLetterOrDigit() && it.code < 128 || it == ' ' || it == '-' || it == '_' }.take(14)
    fun cleanReference(raw: String) = raw.filter { it.isLetterOrDigit() && it.code < 128 || it == '-' }.take(36)

    private val AUTO_RUNNING = setOf("PLAYING", "DELIVERY", "RETURNING", "AUTO")

    /** Firmware "idle" = IDLE or HOME. */
    private fun idle(raw: String) = raw == "IDLE" || raw == "HOME"
    private fun rawState(s: RoverFirmwareStatus) = s.raw.ifBlank { s.state }

    data class Controls(
        val drive: Boolean,
        val record: Boolean,
        val save: Boolean,
        val replay: Boolean,
        val deliver: Boolean,
        val pause: Boolean,
        val resume: Boolean,
        val stop: Boolean,
        val returnHome: Boolean,
        val auto: Boolean,
        val editRoutes: Boolean,
        val newCode: Boolean,
        val resetEstop: Boolean
    )

    fun controlsFor(s: RoverFirmwareStatus): Controls {
        val st = rawState(s)
        val estop = st == "ESTOP"
        val idle = idle(st)
        return Controls(
            drive = !estop && (st == "IDLE" || st == "MANUAL" || st == "RECORDING" || st == "PAUSED"),
            record = !estop && idle,
            save = st == "RECORDING",
            replay = !estop && idle && s.n > 0,
            deliver = !estop && idle && s.dest >= 0,
            pause = st in AUTO_RUNNING,
            resume = st == "PAUSED",
            stop = !estop && !idle && st != "RECORDING",
            returnHome = !estop && (idle || st == "WAITING") && s.n > 0,
            auto = !estop && idle,
            editRoutes = !estop && idle,
            newCode = s.d.active && !s.d.verified && !estop,
            resetEstop = estop
        )
    }

    /** UI colour class for a firmware state: ok / warn / danger / info / idle. */
    fun stateTone(state: String): String = when (state) {
        "ESTOP" -> "danger"
        "RECORDING" -> "danger"
        "PAUSED", "WAITING", "AVOIDING" -> "warn"
        "HOME", "VERIFIED" -> "ok"
        "MANUAL", "PLAYING", "DELIVERY", "RETURNING", "AUTO" -> "info"
        else -> "idle"
    }

    fun blockedBanner(s: RoverFirmwareStatus): String? = when {
        rawState(s) == "ESTOP" -> "Emergency stop is active. Reset it to continue."
        s.blk -> "Obstacle detected - the rover is waiting for the path to clear."
        s.state == "AVOIDING" -> "Detouring around an obstacle."
        else -> null
    }

    fun rangeWarning(distanceCm: Float, thresholdCm: Int) = distanceCm < thresholdCm

    /** Reads {"ok","msg"} from a retrofit response; refusals (409/423/403) carry the same JSON in errorBody. */
    fun parseReply(response: Response<RoverActionReply>): RoverActionReply {
        response.body()?.let { return it }
        return parseErrorBody(response.errorBody(), response.code())
    }

    fun parseErrorBody(body: ResponseBody?, code: Int): RoverActionReply {
        val text = runCatching { body?.string() }.getOrNull().orEmpty()
        val parsed = runCatching { replyAdapter.fromJson(text) }.getOrNull()
        if (parsed != null && parsed.msg.isNotBlank()) return parsed.copy(ok = false)
        return RoverActionReply(ok = false, msg = when (code) {
            503 -> "The rover cannot be reached from the backend."
            403 -> "You are not allowed to do that."
            404 -> "This robot has no rover link."
            else -> "Request failed (HTTP $code)."
        })
    }
}
