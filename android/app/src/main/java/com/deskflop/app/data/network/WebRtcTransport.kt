package com.deskflop.app.data.network

import android.content.Context
import android.util.Log
import com.deskflop.app.data.model.ControlPacket
import com.deskflop.app.data.model.webrtcOfferPacket
import com.deskflop.app.data.model.webrtcIceCandidatePacket
import com.deskflop.app.domain.model.ConnectionState
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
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
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Concrete WebRTC implementation of [INetworkTransport] establishing direct, encrypted P2P
 * connection over WAN with high-performance unbuffered Data Channels.
 */
@Singleton
class WebRtcTransport @Inject constructor(
    @ApplicationContext private val context: Context,
    private val webSocketClient: Lazy<WebSocketClient>,
) : INetworkTransport, PeerConnection.Observer, DataChannel.Observer {

    companion object {
        private const val TAG = "WebRtcTransport"
        private const val CONTROL_CHANNEL_LABEL = "deskflop-control"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override val incomingMessages: SharedFlow<String> = _incomingMessages.asSharedFlow()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var dataChannel: DataChannel? = null

    init {
        // Initialize the Native Google WebRTC stack cleanly
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(true)
                .createInitializationOptions()
        )
        val options = PeerConnectionFactory.Options()
        factory = PeerConnectionFactory.builder()
            .setOptions(options)
            .createPeerConnectionFactory()
    }

    override suspend fun connect(host: String, port: Int) {
        disconnect()

        Log.i(TAG, "connect: Initiating WebRTC peer connection to signaling broker $host:$port...")
        _connectionState.value = ConnectionState.Connecting

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        )

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }

        peerConnection = factory?.createPeerConnection(rtcConfig, this) ?: run {
            Log.e(TAG, "connect: Failed to create PeerConnection")
            _connectionState.value = ConnectionState.Error("Failed to initialize PeerConnection factory")
            return
        }

        // Establish the unbuffered control DataChannel optimized for speed (unordered, maxRetransmits = 0)
        val dcInit = DataChannel.Init().apply {
            ordered = false
            maxRetransmits = 0
        }
        dataChannel = peerConnection?.createDataChannel(CONTROL_CHANNEL_LABEL, dcInit)?.apply {
            registerObserver(this@WebRtcTransport)
        }

        // Generate the SDP offer
        val sdpConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }

        peerConnection?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                Log.d(TAG, "onCreateSuccess: Local SDP offer generated successfully")
                peerConnection?.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) {}
                    override fun onSetSuccess() {
                        Log.d(TAG, "onSetSuccess: Local description committed — pushing to signaling broker")
                        scope.launch {
                            val offerPacket = webrtcOfferPacket(desc.description)
                            webSocketClient.get().send(offerPacket)
                        }
                    }
                    override fun onCreateFailure(error: String?) {
                        Log.e(TAG, "onCreateFailure: Failed to set local description: $error")
                    }
                    override fun onSetFailure(error: String?) {
                        Log.e(TAG, "onSetFailure: Failed to set local description: $error")
                    }
                }, desc)
            }

            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) {
                Log.e(TAG, "onCreateFailure: Failed to create WebRTC offer: $error")
                _connectionState.value = ConnectionState.Error("SDP creation failed: $error")
            }
            override fun onSetFailure(error: String?) {}
        }, sdpConstraints)
    }

    override suspend fun disconnect() {
        Log.i(TAG, "disconnect: Cleaning up active WebRTC transport connection states")
        dataChannel?.unregisterObserver()
        dataChannel?.close()
        dataChannel = null

        peerConnection?.close()
        peerConnection = null
        _connectionState.value = ConnectionState.Disconnected
    }

    override suspend fun send(message: String) {
        val dc = dataChannel
        if (dc == null || dc.state() != DataChannel.State.OPEN) {
            Log.w(TAG, "send: Ignored sending payload — DataChannel is inactive or closed")
            return
        }
        val buffer = ByteBuffer.wrap(message.toByteArray(StandardCharsets.UTF_8))
        dc.send(DataChannel.Buffer(buffer, false))
    }

    override suspend fun submitPairingPIN(pin: String) {
        Log.w(TAG, "submitPairingPIN: Pairing cannot be established directly on WebRTC lane — negotiate via WebSocket broker")
    }

    /**
     * Commits the remote SDP answer received from the Go daemon.
     */
    fun setRemoteAnswer(sdpAnswer: String) {
        Log.d(TAG, "setRemoteAnswer: Committing remote SDP answer...")
        val desc = SessionDescription(SessionDescription.Type.ANSWER, sdpAnswer)
        peerConnection?.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {}
            override fun onSetSuccess() {
                Log.i(TAG, "onSetSuccess: Remote description answer successfully committed")
            }
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(error: String?) {
                Log.e(TAG, "onSetFailure: Failed to commit remote description: $error")
            }
        }, desc)
    }

    /**
     * Injects a negotiated ICE candidate from the Go daemon.
     */
    fun addRemoteIceCandidate(candidate: String, sdpMid: String, sdpMLineIndex: Int) {
        Log.d(TAG, "addRemoteIceCandidate: Adding remote ICE candidate: sdpMid=$sdpMid")
        val iceCandidate = IceCandidate(sdpMid, sdpMLineIndex, candidate)
        peerConnection?.addIceCandidate(iceCandidate)
    }

    // ── PeerConnection.Observer Implementation ──────────────────────────────────

    override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
        Log.i(TAG, "onIceConnectionChange: IceConnectionState changed to $state")
        scope.launch {
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED -> {
                    // Handshake completed successfully — state updated when data channel opens
                }
                PeerConnection.IceConnectionState.DISCONNECTED,
                PeerConnection.IceConnectionState.FAILED -> {
                    _connectionState.value = ConnectionState.Error("WebRTC connection failed")
                }
                PeerConnection.IceConnectionState.CLOSED -> {
                    _connectionState.value = ConnectionState.Disconnected
                }
                else -> {}
            }
        }
    }

    override fun onIceConnectionReceivingChange(p0: Boolean) {}

    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
        Log.d(TAG, "onIceGatheringChange: IceGatheringState changed to $state")
    }

    override fun onIceCandidate(candidate: IceCandidate?) {
        if (candidate == null) return
        Log.d(TAG, "onIceCandidate: Local ICE candidate gathered — sending to daemon")
        scope.launch {
            val candidatePacket = webrtcIceCandidatePacket(
                candidate = candidate.sdp,
                sdpMid = candidate.sdpMid,
                sdpMLineIndex = candidate.sdpMLineIndex
            )
            webSocketClient.get().send(candidatePacket)
        }
    }

    override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}

    override fun onAddStream(p0: org.webrtc.MediaStream?) {}

    override fun onRemoveStream(p0: org.webrtc.MediaStream?) {}

    override fun onDataChannel(dc: DataChannel?) {
        Log.i(TAG, "onDataChannel: Remote data channel received")
        dc?.registerObserver(this)
    }

    override fun onRenegotiationNeeded() {}

    // ── DataChannel.Observer Implementation ──────────────────────────────────────

    override fun onBufferedAmountChange(p0: Long) {}

    override fun onStateChange() {
        val state = dataChannel?.state()
        Log.i(TAG, "onStateChange: DataChannel state changed to $state")
        scope.launch {
            if (state == DataChannel.State.OPEN) {
                // Instantly upgrade connection state to active connected!
                val activeSocket = webSocketClient.get()
                _connectionState.value = ConnectionState.Connected(
                    host = "webrtc-peer",
                    port = 8765
                )
            } else if (state == DataChannel.State.CLOSED) {
                _connectionState.value = ConnectionState.Disconnected
            }
        }
    }

    override fun onMessage(buffer: DataChannel.Buffer?) {
        if (buffer == null) return
        val data = ByteArray(buffer.data.remaining())
        buffer.data.get(data)
        val text = String(data, StandardCharsets.UTF_8)
        scope.launch {
            _incomingMessages.emit(text)
        }
    }
}
