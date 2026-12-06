package com.example.robotoperator.data.robot

/**
 * Rules for the rover's route controls. They mirror what the firmware accepts, so the screen can grey
 * out buttons that would only be refused. The firmware stays authoritative: a refused command shows the
 * firmware's own message.
 *
 * Deliberately NOT here: `estop` / `reset` and manual drive (they go through the backend and its audit
 * log), `delivery` (the delivery lifecycle belongs to the backend) and `confirm` (it completes a
 * delivery and may only follow the recipient's verification).
 */
object RoverActions {
    const val MAX_SLOTS = 5
    const val MAX_NAME_LENGTH = 14

    /** The only commands the route controls may send to the rover. */
    val ALLOWED: Set<String> = setOf(
        "record", "save", "replay", "pause", "resume", "cancel", "return", "select", "delete"
    )

    /** Commands that make the rover move; they ask for a confirmation first. */
    val MOVES_THE_ROVER: Set<String> = setOf("replay", "return")

    /** Commands that destroy data on the rover; they ask for a confirmation first. */
    val DESTRUCTIVE: Set<String> = setOf("delete")

    private val NAME_RE = Regex("^[A-Za-z0-9 _-]{0,$MAX_NAME_LENGTH}$")      // the firmware's cleanName()
    private val AUTO_RUNNING = setOf("PLAYING", "DELIVERY", "RETURNING", "AUTO")

    fun isAllowed(name: String) = name in ALLOWED
    fun isValidRouteName(name: String) = NAME_RE.matches(name)

    /** Keeps only what the firmware keeps, so what is typed is what gets saved. */
    fun cleanRouteName(raw: String): String =
        raw.filter { (it.isLetterOrDigit() && it.code < 128) || it == ' ' || it == '-' || it == '_' }.take(MAX_NAME_LENGTH)

    private fun rawState(s: RoverFirmwareStatus) = s.raw.ifBlank { s.state }
    private fun idle(raw: String) = raw == "IDLE" || raw == "HOME"

    data class Controls(
        val record: Boolean,
        val save: Boolean,
        val replay: Boolean,
        val pause: Boolean,
        val resume: Boolean,
        val stop: Boolean,
        val returnHome: Boolean,
        val editRoutes: Boolean
    )

    fun controlsFor(s: RoverFirmwareStatus): Controls {
        val st = rawState(s)
        val estop = st == "ESTOP"
        val idle = idle(st)
        return Controls(
            record = !estop && idle,
            save = st == "RECORDING",
            replay = !estop && idle && s.n > 0,
            pause = st in AUTO_RUNNING,
            resume = st == "PAUSED",
            // the firmware refuses "cancel" while recording ("Finish recording with SAVE first")
            stop = !estop && !idle && st != "RECORDING",
            returnHome = !estop && (idle || st == "WAITING") && s.n > 0,
            editRoutes = !estop && idle
        )
    }

    /** A line explaining why the rover cannot take new route commands right now, or null. */
    fun blockedReason(s: RoverFirmwareStatus?): String? = when {
        s == null -> "The rover has not reported yet."
        rawState(s) == "ESTOP" -> "Emergency stop is active. Reset it from the console first."
        s.blk -> "The rover is waiting for an obstacle to clear."
        else -> null
    }

    /** What the user is asked before a command that moves the rover or deletes a route. */
    fun confirmation(name: String, routeName: String? = null): String? = when (name) {
        "replay" -> "The rover will drive the selected route${routeName?.let { " ($it)" } ?: ""} now. Make sure the path is clear."
        "return" -> "The rover will drive back to its starting point now. Make sure the path is clear."
        "delete" -> "${routeName?.let { "'$it'" } ?: "This route"} will be removed from the rover. This cannot be undone."
        else -> null
    }
}
