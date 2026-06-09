package com.deskflop.app.presentation.mirror

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deskflop.app.data.network.ConnectionManager
import com.deskflop.app.data.network.IScreenStreamTransport
import com.deskflop.app.data.network.StreamState
import com.deskflop.app.domain.model.ConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for the ScreenMirrorScreen.
 *
 * Manages performance tuning configurations (FPS, bitrate limits) and handles
 * secure session initiation targeting the dedicated video casting TCP port (:8767).
 */
@HiltViewModel
class ScreenMirrorViewModel @Inject constructor(
    private val screenStreamTransport: IScreenStreamTransport,
    private val connectionManager: ConnectionManager,
) : ViewModel() {

    companion object {
        private const val TAG = "ScreenMirrorVM"
        private const val DEFAULT_MIRROR_PORT = 8767
    }

    private val _targetFramerate = MutableStateFlow(60)
    val targetFramerate: StateFlow<Int> = _targetFramerate.asStateFlow()

    private val _bitrateLimitMbps = MutableStateFlow(15f)
    val bitrateLimitMbps: StateFlow<Float> = _bitrateLimitMbps.asStateFlow()

    private val _customError = MutableStateFlow<StreamState?>(null)

    val streamState: StateFlow<StreamState> = combine(
        screenStreamTransport.observeStreamState(),
        _customError
    ) { transportState, customErr ->
        customErr ?: transportState
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StreamState.Inactive
    )

    val activeHostIp: StateFlow<String?> = connectionManager.activeHostIp

    init {
        viewModelScope.launch {
            connectionManager.activeHostIp.collect { host ->
                if (host != null) {
                    _customError.value = null
                }
            }
        }
    }

    fun onFramerateChange(fps: Int) {
        _targetFramerate.value = fps
        Log.d(TAG, "onFramerateChange: Asynchronously set target video feed to $fps FPS")
    }

    fun onBitrateChange(mbps: Float) {
        _bitrateLimitMbps.value = mbps
        Log.d(TAG, "onBitrateChange: Asynchronously set capture allocation limit to $mbps Mbps")
    }

    fun toggleMirroring() {
        val currentState = streamState.value
        viewModelScope.launch {
            if (currentState is StreamState.Inactive || currentState is StreamState.Error) {
                // Retrieve the live remote IP string from the network anchor
                val host = connectionManager.activeHostIp.value
                if (host == null) {
                    Log.w(TAG, "toggleMirroring: No active host IP address found in network anchor")
                    _customError.value = StreamState.Error("Please scan Portal QR code first")
                    return@launch
                }

                // Clear any previous custom error state
                _customError.value = null
                Log.i(TAG, "toggleMirroring: Initiating capture session targeting $host:$DEFAULT_MIRROR_PORT")
                screenStreamTransport.startCaptureSession(host, DEFAULT_MIRROR_PORT)
            } else {
                Log.i(TAG, "toggleMirroring: Closing active capture session gracefully")
                screenStreamTransport.stopCaptureSession()
            }
        }
    }
}
