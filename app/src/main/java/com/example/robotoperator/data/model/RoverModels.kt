package com.example.robotoperator.data.model

/**
 * Models for the backend's /rover console API (a SMART-MATE ESP32 reached over the LAN).
 * Field names follow the firmware's /api/status JSON; every field has a default so a partial or older
 * reply still parses. Units are the firmware's own: distances in cm, headings in degrees.
 */
data class RoverRobotSummary(
    val robot_id: String = "",
    val name: String = "",
    val link_state: String = "OFFLINE"
)

data class RoverLinkState(
    val state: String = "OFFLINE",
    val age_s: Float = 0f,
    val stale: Boolean = false
)

data class RoverRoute(
    val i: Int = 0,
    val n: String = "",
    val c: Int = 0,      // steps
    val d: Int = 0,      // completed deliveries
    val q: Int = 0,      // QR checkpoints
    val r: Int = -1      // last checkpoint room
)

data class RoverQr(
    val cam: Boolean = false,
    val room: Int = -1,
    val age: Int = -1,
    val w: Boolean = false,
    val t: Int = -1,
    val ok: Int = 0,
    val miss: Int = 0,
    val tot: Int = 0
)

data class RoverDelivery(
    val active: Boolean = false,
    val verified: Boolean = false,
    val id: Long = 0,
    val ref: String = "",
    val token: String = "",
    val otp: String = "",
    val tries: Int = 0,
    val max: Int = 0,
    val left: Int = -1
)

data class RoverCounters(
    val deliv: Int = 0,
    val cancel: Int = 0,
    val auto: Int = 0,
    val replay: Int = 0,
    val dstart: Int = 0,
    val avok: Int = 0,
    val avfail: Int = 0
)

data class RoverFirmwareStatus(
    val state: String = "UNKNOWN",
    val raw: String = "",
    val mode: String = "",
    val dir: String = "S",
    val f: Float = 999f,
    val s: Float = 999f,
    val th: Int = 22,
    val spd: Int = 170,
    val n: Int = 0,
    val ei: Int = 0,
    val en: Int = 0,
    val blk: Boolean = false,
    val cli: Int = 0,
    val pcam: Boolean = false,
    val up: Long = 0,
    val x: Float = 0f,
    val y: Float = 0f,
    val h: Float = 0f,
    val dest: Int = -1,
    val dests: List<RoverRoute> = emptyList(),
    val cnt: RoverCounters = RoverCounters(),
    val q: RoverQr = RoverQr(),
    val d: RoverDelivery = RoverDelivery(),
    val managed: Boolean = false,
    val hw: String = "",
    val fw: String = "",
    val hist: List<String> = emptyList(),
    val log: List<String> = emptyList()
)

/** Telemetry already translated by the backend (metres / radians, backend vocabulary). */
data class RoverNormalized(
    val mode: String = "",
    val safety_state: String = "",
    val pose_frame: String = ""
)

data class RoverStatusEnvelope(
    val link: RoverLinkState = RoverLinkState(),
    val firmware: RoverFirmwareStatus = RoverFirmwareStatus(),
    val normalized: RoverNormalized = RoverNormalized()
)

/** The firmware answers every command with {"ok":bool,"msg":text}. */
data class RoverActionReply(
    val ok: Boolean = false,
    val msg: String = ""
)

data class RoverRouteMap(
    val ok: Boolean = false,
    val i: Int = 0,
    val n: String = "",
    val steps: Int = 0,
    val path: List<List<Float>> = emptyList(),
    val cps: List<RoverCheckpoint> = emptyList(),
    val end: List<Float> = emptyList()
)

data class RoverCheckpoint(
    val x: Float = 0f,
    val y: Float = 0f,
    val room: Int = 0,
    val step: Int = 0
)

data class RoverDriveRequest(val d: String)
data class RoverSpeedRequest(val v: Int)
data class RoverActionRequest(val i: Int? = null, val dest: String? = null, val ref: String? = null)
data class RoverLinkRequest(val base_url: String)
data class RoverLinkResponse(val robot_id: String = "", val base_url: String = "")
