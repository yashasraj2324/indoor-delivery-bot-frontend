package com.example.robotoperator.data.robot

import com.example.robotoperator.data.prefs.ServerSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RoverPanelsState(
    /** The rover's latest own report, or null before the first answer. */
    val status: RoverFirmwareStatus? = null,
    /** False when the last request to the rover failed. */
    val reachable: Boolean = false,
    /** The newest camera JPEG, only while the camera view is switched on. */
    val frame: ByteArray? = null
)

/**
 * Feeds the route, receiver-code, camera and log views straight from the rover, and runs the route
 * commands. It polls only while [start] was called, and the camera only while it is switched on.
 */
class RoverPanelsController(
    private val client: RoverFirmwareClient,
    private val scope: CoroutineScope,
    private val statusEveryMs: Long = 1000L,
    private val frameEveryMs: Long = 500L
) {
    constructor(settingsStore: ServerSettingsStore, scope: CoroutineScope) :
        this(RoverFirmwareClient { settingsStore.roverBaseUrl }, scope)

    private val _state = MutableStateFlow(RoverPanelsState())
    val state: StateFlow<RoverPanelsState> = _state.asStateFlow()

    private var statusJob: Job? = null
    private var cameraJob: Job? = null

    fun start() {
        if (statusJob?.isActive == true) return
        statusJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                refreshStatus()
                delay(statusEveryMs)
            }
        }
    }

    fun stop() {
        statusJob?.cancel()
        statusJob = null
        setCameraEnabled(false)
    }

    fun setCameraEnabled(on: Boolean) {
        if (!on) {
            cameraJob?.cancel()
            cameraJob = null
            _state.update { RoverPanelsState(it.status, it.reachable, frame = null) }
            return
        }
        if (cameraJob?.isActive == true) return
        cameraJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val frame = client.phoneFrame()
                if (frame != null) _state.update { RoverPanelsState(it.status, it.reachable, frame) }
                delay(frameEveryMs)
            }
        }
    }

    private fun refreshStatus() {
        val report = client.status()
        _state.update { RoverPanelsState(report ?: it.status, report != null, it.frame) }
    }

    /**
     * Sends one route command to the rover and refreshes the status. Only [RoverActions.ALLOWED]
     * commands are sent. Always returns a reply, also when the rover cannot be reached.
     */
    suspend fun perform(name: String, vararg params: Pair<String, String>): RoverReply = withContext(Dispatchers.IO) {
        if (!RoverActions.isAllowed(name)) {
            return@withContext RoverReply(ok = false, msg = "'$name' is not a route command.", http = 0)
        }
        val reply = client.action(name, *params)
            ?: return@withContext RoverReply(
                ok = false,
                msg = "Cannot reach the rover. Put this phone on the SMART-MATE Wi-Fi.",
                http = 0
            )
        refreshStatus()
        reply
    }

    /** The saved route of one slot, or null when the rover is unreachable or the slot is empty. */
    suspend fun routeMap(slot: Int): RoverFirmwareMap? = withContext(Dispatchers.IO) {
        if (slot !in 0 until RoverActions.MAX_SLOTS) null else client.routeMap(slot)?.takeIf { it.ok }
    }
}
