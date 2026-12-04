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

/** Where the scene data comes from. */
enum class RoverLinkState {
    /** Straight from the rover's own endpoint. */
    DIRECT,

    /** Relayed by the backend, because the rover is not reachable from here. */
    VIA_BACKEND,

    /** Nothing is reporting. */
    UNREACHABLE
}

data class RoverTwinState(
    val scene: RoverScene? = null,
    val link: RoverLinkState = RoverLinkState.UNREACHABLE,
    val lastDirectAtMs: Long = 0L
)

/**
 * Polls the rover for the 3D twin.
 *
 * The rover is asked directly (`/api/status`) so the scene shows what the
 * rover reports right now. When the rover cannot be reached - the phone is not
 * on its network - the scene falls back to the report the backend relayed.
 */
class RoverTwinController(
    private val settingsStore: ServerSettingsStore,
    private val scope: CoroutineScope
) {
    private val client = RoverFirmwareClient { settingsStore.roverBaseUrl }

    private val _state = MutableStateFlow(RoverTwinState())
    val state: StateFlow<RoverTwinState> = _state.asStateFlow()

    private var relayScene: RoverScene? = null
    private var job: Job? = null

    /** The report the backend relayed, used when the rover is unreachable. */
    fun updateRelay(scene: RoverScene?) {
        relayScene = scene
        _state.update { current ->
            if (current.link == RoverLinkState.DIRECT) {
                current
            } else {
                current.copy(
                    scene = scene ?: current.scene,
                    link = if (scene != null) RoverLinkState.VIA_BACKEND else RoverLinkState.UNREACHABLE
                )
            }
        }
    }

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                pollOnce()
                delay(500)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private fun pollOnce() {
        val report = client.status()
        val now = System.currentTimeMillis()
        _state.update { current ->
            if (report != null) {
                current.copy(
                    scene = RoverScene.fromFirmware(report),
                    link = RoverLinkState.DIRECT,
                    lastDirectAtMs = now
                )
            } else {
                val relay = relayScene
                current.copy(
                    scene = relay ?: current.scene,
                    link = if (relay != null) RoverLinkState.VIA_BACKEND else RoverLinkState.UNREACHABLE
                )
            }
        }
    }
}
