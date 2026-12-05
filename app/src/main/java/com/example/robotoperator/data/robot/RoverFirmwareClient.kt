package com.example.robotoperator.data.robot

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * The rover's own HTTP API, straight from the phone.
 *
 * The ESP32 runs an access point (`SMART-MATE`) and answers on
 * `192.168.4.1`. The 3D twin reads the rover's own report so the scene shows
 * what the rover is doing right now, not what the backend last relayed.
 *
 * The firmware does not require a login by default, so this client carries no
 * credentials. Android only allows plain HTTP to `192.168.4.1` (see
 * `network_security_config.xml`). Drive and emergency stop still go through the
 * backend; the route, receiver-code, camera and log screens use this client
 * because the backend has no endpoints for them.
 */
class RoverFirmwareClient(
    private val http: OkHttpClient = defaultHttpClient(),
    private val baseUrlProvider: () -> String      // last, so `RoverFirmwareClient { url }` still works
) {
    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val statusAdapter = moshi.adapter(RoverFirmwareStatus::class.java)
    private val mapAdapter = moshi.adapter(RoverFirmwareMap::class.java)
    private val replyAdapter = moshi.adapter(RoverReply::class.java)

    /** The rover's own status report, or null when the rover is unreachable. */
    fun status(): RoverFirmwareStatus? {
        val body = get("/api/status") ?: return null
        return runCatching { statusAdapter.fromJson(body) }.getOrNull()
    }

    /** The saved route of one slot, as a polyline in centimetres. */
    fun routeMap(slot: Int): RoverFirmwareMap? {
        val body = get("/api/map", "i" to slot.toString()) ?: return null
        return runCatching { mapAdapter.fromJson(body) }.getOrNull()
    }

    /**
     * Sends one of the rover's `/api/action` commands.
     *
     * The firmware answers every command with `{"ok":bool,"msg":text}`, also when it refuses
     * (HTTP 409 for example), so a refusal keeps its own message. Returns null when the rover
     * cannot be reached.
     */
    fun action(name: String, vararg params: Pair<String, String>): RoverReply? {
        val (code, body) = execute("/api/action", listOf("name" to name) + params) ?: return null
        val parsed = runCatching { replyAdapter.fromJson(body) }.getOrNull()
        return when {
            parsed != null && parsed.msg.isNotBlank() -> parsed.copy(http = code, ok = parsed.ok && code in 200..299)
            code in 200..299 -> RoverReply(ok = parsed?.ok ?: true, msg = "", http = code)
            else -> RoverReply(ok = false, msg = "The rover refused the request (HTTP $code).", http = code)
        }
    }

    /** The newest JPEG from the rover's phone camera, or null when none was sent yet. */
    fun phoneFrame(): ByteArray? = try {
        val url = urlFor("/phoneframe.jpg", emptyList())
        if (url == null) {
            null
        } else {
            http.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                val bytes = if (response.isSuccessful) response.body?.bytes() else null
                // a JPEG starts with FF D8; anything else (an error page) is not a frame
                if (bytes == null || bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) null else bytes
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun urlFor(path: String, query: List<Pair<String, String>>) =
        baseUrlProvider().trimEnd('/').toHttpUrlOrNull()?.newBuilder()
            ?.addPathSegments(path.trimStart('/'))
            ?.apply { query.forEach { addQueryParameter(it.first, it.second) } }   // values are URL-encoded here
            ?.build()

    private fun execute(path: String, query: List<Pair<String, String>>): Pair<Int, String>? = try {
        val url = urlFor(path, query)
        if (url == null) {
            null
        } else {
            http.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                response.code to (response.body?.string() ?: "")
            }
        }
    } catch (_: Exception) {
        // The rover may be off, out of range or restarting. Never crash the app.
        null
    }

    private fun get(path: String, vararg query: Pair<String, String>): String? =
        execute(path, query.toList())?.takeIf { it.first in 200..299 }?.second

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.SECONDS)
            .build()
    }
}

/** The firmware's answer to a command. */
data class RoverReply(
    val ok: Boolean = false,
    val msg: String = "",
    val http: Int = 0
)

/** The fields of the firmware's `/api/status` report the app uses. */
data class RoverFirmwareStatus(
    val state: String = "IDLE",
    val raw: String = "IDLE",
    val mode: String = "MANUAL",
    val dir: String = "S",
    val f: Float = 999f,
    val s: Float = 999f,
    val th: Float = 25f,
    val spd: Int = 170,
    val x: Float = 0f,
    val y: Float = 0f,
    val h: Float = 0f,
    val pe: Int = -1,
    val dest: Int = -1,
    val dests: List<RoverFirmwareRoute> = emptyList(),
    val d: RoverFirmwareDelivery = RoverFirmwareDelivery(),
    // added for the route, receiver-code, camera and log views
    val n: Int = 0,
    val ei: Int = 0,
    val en: Int = 0,
    val blk: Boolean = false,
    val cli: Int = 0,
    val pcam: Boolean = false,
    val managed: Boolean = false,
    val fw: String = "",
    val q: RoverFirmwareQr = RoverFirmwareQr(),
    val hist: List<String> = emptyList(),
    val log: List<String> = emptyList()
)

data class RoverFirmwareRoute(
    val i: Int = 0,
    val n: String = "",
    val c: Int = 0,
    val q: Int = 0,
    val r: Int = -1,
    val d: Int = 0
)

data class RoverFirmwareDelivery(
    val active: Boolean = false,
    val verified: Boolean = false,
    val id: Int = 0,
    val otp: String = "",
    val tries: Int = 0,
    val max: Int = 3,
    val left: Int = -1,
    val ref: String = "",
    val token: String = ""
)

data class RoverFirmwareQr(
    val cam: Boolean = false,
    val room: Int = -1,
    val age: Int = -1,
    val ok: Int = 0,
    val miss: Int = 0,
    val tot: Int = 0
)

data class RoverFirmwareMap(
    val ok: Boolean = false,
    val i: Int = -1,
    val n: String = "",
    val steps: Int = 0,
    val path: List<List<Float>> = emptyList(),
    val end: List<Float> = emptyList(),
    val cps: List<RoverFirmwareCheckpoint> = emptyList()
)

data class RoverFirmwareCheckpoint(
    val x: Float = 0f,
    val y: Float = 0f,
    val room: Int = 0,
    val step: Int = 0
)
