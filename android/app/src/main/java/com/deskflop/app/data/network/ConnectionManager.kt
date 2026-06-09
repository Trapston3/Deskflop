package com.deskflop.app.data.network

import android.util.Log
import com.deskflop.app.data.clipboard.ClipboardSyncService
import com.deskflop.app.data.discovery.MdnsDiscoveryBrowser
import com.deskflop.app.data.model.ControlPacket
import com.deskflop.app.domain.model.ConnectionState
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-level connection manager that orchestrates transport selection and smart link auto-handoff.
 *
 * Implements [INetworkTransport] to act as the primary, seamless delegator of control interactions.
 * Monitors direct local Wi-Fi WebSocket health; upon unhandled closure, performs zero-touch mDNS
 * local scans, and seamlessly escalates to direct encrypted WebRTC WAN fallback when out-of-range.
 */
@Singleton
class ConnectionManager @Inject constructor(
    private val webSocketClient: WebSocketClient,
    private val webRtcTransport: WebRtcTransport,
    private val bleTransport: BleTransport,
    private val clipboardSyncService: Lazy<ClipboardSyncService>,
    private val mdnsBrowser: MdnsDiscoveryBrowser,
) : INetworkTransport {

    companion object {
        private const val TAG = "ConnectionManager"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override val incomingMessages: SharedFlow<String> = _incomingMessages.asSharedFlow()

    private val _activeHostIp = MutableStateFlow<String?>(null)
    val activeHostIp: StateFlow<String?> = _activeHostIp.asStateFlow()

    // Holds the currently active transport for sending control events (WebSocket or WebRTC)
    private val activeTransport = MutableStateFlow<INetworkTransport>(webSocketClient)

    private var currentHost: String = ""
    private var currentPort: Int = 8765

    private val packetJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    init {
        // Automatically sync activeHostIp based on unified connectionState updates
        scope.launch {
            _connectionState.collect { state ->
                when (state) {
                    is ConnectionState.Connected -> {
                        _activeHostIp.value = state.host
                        Log.d(TAG, "activeHostIp synced: ${state.host}")
                    }
                    is ConnectionState.Disconnected,
                    is ConnectionState.Error -> {
                        _activeHostIp.value = null
                        Log.d(TAG, "activeHostIp cleared")
                    }
                    else -> {}
                }
            }
        }

        // Collect incoming messages from both transports and route them to downstream consumers
        scope.launch {
            launch {
                webSocketClient.incomingMessages.collect { msg ->
                    // Intercept and digest WebRTC signaling messages directly in the manager
                    if (!handleSignalingPacket(msg)) {
                        _incomingMessages.emit(msg)
                    }
                }
            }
            launch {
                webRtcTransport.incomingMessages.collect { msg ->
                    _incomingMessages.emit(msg)
                }
            }
        }

        // Monitor transport connection states to update the unified state flow
        scope.launch {
            launch {
                var wasConnected = false
                webSocketClient.connectionState.collect { state ->
                    if (activeTransport.value == webSocketClient) {
                        _connectionState.value = state
                    }
                    when (state) {
                        is ConnectionState.Connected -> {
                            wasConnected = true
                        }
                        is ConnectionState.Error,
                        is ConnectionState.Disconnected -> {
                            if (wasConnected && activeTransport.value == webSocketClient) {
                                wasConnected = false
                                Log.w(TAG, "WebSocket connection dropped unexpectedly! Launching auto-handoff pipeline...")
                                triggerAutoHandoff()
                            }
                        }
                        else -> {}
                    }
                }
            }

            launch {
                webRtcTransport.connectionState.collect { state ->
                    if (activeTransport.value == webRtcTransport) {
                        _connectionState.value = state
                    }
                }
            }
        }
    }

    override suspend fun connect(host: String, port: Int) {
        connect(host, port, null)
    }

    /**
     * Connects to the daemon, starting with the direct WebSocket pipeline, and initializes fallbacks.
     */
    suspend fun connect(host: String, port: Int, macAddress: String? = null) {
        Log.i(TAG, "connect: Initiating connection flow to $host:$port")
        currentHost = host
        currentPort = port
        activeTransport.value = webSocketClient
        _connectionState.value = ConnectionState.Connecting

        webSocketClient.connect(host, port)
        if (macAddress != null) {
            bleTransport.connect(macAddress)
        }
        clipboardSyncService.get().start()
    }

    override suspend fun disconnect() {
        Log.i(TAG, "disconnect: Cleaning up active transports and synchronizers")
        webSocketClient.disconnect()
        webRtcTransport.disconnect()
        bleTransport.disconnect()
        clipboardSyncService.get().stop()
        activeTransport.value = webSocketClient
        _connectionState.value = ConnectionState.Disconnected
    }

    override suspend fun send(message: String) {
        activeTransport.value.send(message)
    }

    override suspend fun submitPairingPIN(pin: String) {
        // Pairing pin negotiation must happen securely via the authenticated WebSocket broker
        webSocketClient.submitPairingPIN(pin)
    }

    fun setPendingPin(pin: String?) {
        webSocketClient.setPendingPin(pin)
    }

    /**
     * Attempts a zero-touch mDNS local discovery check before escalating to direct WebRTC WAN.
     */
    private fun triggerAutoHandoff() {
        scope.launch {
            _connectionState.value = ConnectionState.Error("Direct link lost. Re-scanning network...")
            Log.i(TAG, "Starting mDNS local discovery check for 2 seconds...")

            var localDaemonFound = false
            try {
                // Collect from local mDNS browser with a 2-second timeout threshold
                kotlinx.coroutines.withTimeout(2000L) {
                    mdnsBrowser.discoverDaemons().collect { daemons ->
                        if (daemons.isNotEmpty()) {
                            val target = daemons.first()
                            Log.i(TAG, "mDNS found local daemon at ${target.host}:${target.port}. Reconnecting WebSocket...")
                            localDaemonFound = true
                            currentHost = target.host
                            currentPort = target.port
                            webSocketClient.connect(target.host, target.port)
                            // Throw exception to break out of collect block once successfully resolved
                            throw kotlinx.coroutines.CancellationException("Daemon found locally")
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                Log.d(TAG, "mDNS discovery check timed out without finding any local daemon")
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Graceful cancellation on successful resolution
            }

            if (!localDaemonFound) {
                Log.i(TAG, "mDNS local discovery failed to locate daemon. Escalating to WebRTC WAN Link...")
                _connectionState.value = ConnectionState.Connecting

                // Swap active transport to WebRTC and trigger direct peer negotiations
                activeTransport.value = webRtcTransport
                webRtcTransport.connect(currentHost, currentPort)
            }
        }
    }

    /**
     * Intercepts, parses, and processes WebRTC SDP and ICE signaling events.
     */
    private fun handleSignalingPacket(text: String): Boolean {
        return try {
            val packet = packetJson.decodeFromString<ControlPacket>(text)
            when (packet.type) {
                "WEBRTC_ANSWER" -> {
                    val payloadObj = packet.payload as? JsonObject
                    val sdp = payloadObj?.get("sdp")?.jsonPrimitive?.content ?: ""
                    if (sdp.isNotEmpty()) {
                        Log.i(TAG, "Signaling: received remote SDP answer — committing to WebRTC transport")
                        webRtcTransport.setRemoteAnswer(sdp)
                    }
                    true
                }
                "WEBRTC_ICE_CANDIDATE" -> {
                    val payloadObj = packet.payload as? JsonObject
                    val candidate = payloadObj?.get("candidate")?.jsonPrimitive?.content ?: ""
                    val sdpMid = payloadObj?.get("sdpMid")?.jsonPrimitive?.content ?: ""
                    val sdpMLineIndex = payloadObj?.get("sdpMLineIndex")?.jsonPrimitive?.int ?: 0
                    if (candidate.isNotEmpty() && sdpMid.isNotEmpty()) {
                        Log.d(TAG, "Signaling: received remote ICE candidate — adding to peer connection")
                        webRtcTransport.addRemoteIceCandidate(candidate, sdpMid, sdpMLineIndex)
                    }
                    true
                }
                else -> false
            }
        } catch (e: Exception) {
            false
        }
    }
}

