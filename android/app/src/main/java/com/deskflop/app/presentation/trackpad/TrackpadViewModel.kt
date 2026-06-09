package com.deskflop.app.presentation.trackpad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deskflop.app.data.network.ConnectionManager
import com.deskflop.app.domain.model.ConnectionState
import com.deskflop.app.domain.usecase.SendKeystrokeUseCase
import com.deskflop.app.domain.usecase.SendTrackpadInputUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Data class representing a trackpad drag delta at a point in time.
 */
data class TrackpadDelta(val dx: Float, val dy: Float)

/**
 * ViewModel for the [TrackpadScreen].
 *
 * Captures drag gestures, throttles them to ~60Hz via [Flow.sample],
 * and sends TRACKPAD_DELTA packets through the use case. Also handles
 * tap detection (left/right/double click) and keyboard input.
 */
@HiltViewModel
class TrackpadViewModel @Inject constructor(
    private val sendTrackpadInputUseCase: SendTrackpadInputUseCase,
    private val sendKeystrokeUseCase: SendKeystrokeUseCase,
    private val connectionManager: ConnectionManager,
) : ViewModel() {

    companion object {
        /** Sample interval in ms — ~60 Hz. */
        private const val TRACKPAD_SAMPLE_MS = 16L
    }

    /** Connection state for the status bar. */
    val connectionState: StateFlow<ConnectionState> = connectionManager.connectionState
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ConnectionState.Disconnected,
        )

    private val _isKeyboardVisible = MutableStateFlow(false)

    /** Whether the keyboard overlay is currently shown. */
    val isKeyboardVisible: StateFlow<Boolean> = _isKeyboardVisible.asStateFlow()

    /**
     * Internal channel for raw drag deltas.
     * Sampled at ~60Hz before sending to avoid flooding the WebSocket.
     */
    private val dragDeltaFlow = MutableSharedFlow<TrackpadDelta>(extraBufferCapacity = 128)

    init {
        collectThrottledDrags()
    }

    /**
     * Called on every drag gesture change from the pointer input.
     * Emits into the throttled flow for ~60Hz sampling.
     */
    fun onTrackpadDrag(dx: Float, dy: Float) {
        dragDeltaFlow.tryEmit(TrackpadDelta(dx, dy))
    }

    /** Sends a left click (single tap). */
    fun onTap() {
        viewModelScope.launch {
            sendTrackpadInputUseCase(dx = 0f, dy = 0f, clickType = "LEFT")
        }
    }

    /** Sends a right click (two-finger tap). */
    fun onTwoFingerTap() {
        viewModelScope.launch {
            sendTrackpadInputUseCase(dx = 0f, dy = 0f, clickType = "RIGHT")
        }
    }

    /** Sends a double click (double tap). */
    fun onDoubleTap() {
        viewModelScope.launch {
            sendTrackpadInputUseCase(dx = 0f, dy = 0f, clickType = "DOUBLE")
        }
    }

    /** Sends a keystroke packet. */
    fun onKeystroke(key: String, modifiers: List<String> = emptyList()) {
        viewModelScope.launch {
            sendKeystrokeUseCase(key, modifiers)
        }
    }

    /** Toggles the on-screen keyboard overlay. */
    fun toggleKeyboard() {
        _isKeyboardVisible.value = !_isKeyboardVisible.value
    }

    /** Disconnects from the daemon. */
    fun disconnect() {
        viewModelScope.launch {
            connectionManager.disconnect()
        }
    }

    // ── Private ──────────────────────────────────────────────────────────

    @OptIn(FlowPreview::class)
    private fun collectThrottledDrags() {
        viewModelScope.launch {
            dragDeltaFlow
                .sample(TRACKPAD_SAMPLE_MS)
                .collect { delta ->
                    sendTrackpadInputUseCase(delta.dx, delta.dy)
                }
        }
    }
}
