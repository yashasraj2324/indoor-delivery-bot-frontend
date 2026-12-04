package com.example.robotoperator.data.robot

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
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
 * credentials. It is read only: every command still goes through the backend,
 * which keeps the audit trail.
 */
class RoverFirmwareClient(
    private val baseUrlProvider: () -> String
) {
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val statusAdapter = moshi.adapter(RoverFirmwareStatus::class.java)
    private val mapAdapter = moshi.adapter(RoverFirmwareMap::class.java)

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

    private fun get(path: String, vararg query: Pair<String, String>): String? = try {
        val url = baseUrlProvider().trimEnd('/') + path +
            if (query.isEmpty()) "" else query.joinToString("&", prefix = "?") { "${it.first}=${it.second}" }
        val request = Request.Builder().url(url).get().build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()
        }
    } catch (_: Exception) {
        // The rover may be off, out of range or restarting. Never crash the app.
        null
    }
}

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
    val d: RoverFirmwareDelivery = RoverFirmwareDelivery()
)

data class RoverFirmwareRoute(
    val i: Int = 0,
    val n: String = "",
    val c: Int = 0,
    val q: Int = 0,
    val r: Int = -1
)

data class RoverFirmwareDelivery(
    val active: Boolean = false,
    val verified: Boolean = false,
    val id: Int = 0,
    val otp: String = "",
    val tries: Int = 0,
    val max: Int = 3,
    val left: Int = -1
)

data class RoverFirmwareMap(
    val ok: Boolean = false,
    val i: Int = -1,
    val n: String = "",
    val steps: Int = 0,
    val path: List<List<Float>> = emptyList(),
    val end: List<Float> = emptyList()
)
