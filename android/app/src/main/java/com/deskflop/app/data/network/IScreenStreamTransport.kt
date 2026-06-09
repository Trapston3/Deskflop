package com.deskflop.app.data.network

import com.deskflop.app.data.model.ControlPacket
import kotlinx.coroutines.flow.StateFlow

/**
 * Sealed interface representing all possible states of the high-throughput screen streaming pipeline.
 */
sealed interface StreamState {
    /** Streaming is not active. Initial state. */
    data object Inactive : StreamState

    /** Connection or encoder initialization handshake in progress. */
    data object Initializing : StreamState

    /** Active real-time binary video streaming loop is running. */
    data object Streaming : StreamState

    /** An irrecoverable streaming pipeline error occurred. */
    data class Error(val message: String) : StreamState
}

/**
 * Abstract interface that decouples high-throughput video capture and stream decoding
 * from the Jetpack Compose user interface layer.
 */
interface IScreenStreamTransport {
    /**
     * Initiates a low-latency screen streaming session targeting the daemon on [targetHost]:[port].
     */
    suspend fun startCaptureSession(targetHost: String, port: Int)

    /**
     * Terminates the active screen capturing session and drains all video queues.
     */
    suspend fun stopCaptureSession()

    /**
     * Returns an observable [StateFlow] tracking active stream capturing states.
     */
    fun observeStreamState(): StateFlow<StreamState>

    /**
     * Sends programmatic touch coordinates or screen control events back to the daemon.
     */
    suspend fun sendReverseInput(packet: ControlPacket)
}
