package com.deskflop.app.data.network

import com.deskflop.app.domain.model.ConnectionState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Transport-agnostic network interface for the Deskflop control protocol.
 *
 * This abstraction decouples the upper layers (repository, use cases, UI) from
 * any specific transport mechanism. Phase 1 uses OkHttp WebSocket over LAN;
 * future phases will add BLE GATT and WebRTC implementations without modifying
 * any consumer code.
 *
 * ## Contract
 * - [connectionState] must always reflect the current transport status.
 * - [incomingMessages] replays zero messages; consumers must collect before
 *   messages arrive or use a buffered collector.
 * - [connect] is suspending and may throw on irrecoverable failures.
 * - [send] silently drops messages when disconnected (logged at WARN).
 */
interface INetworkTransport {

    /** Observable connection state, updated on every transport lifecycle event. */
    val connectionState: StateFlow<ConnectionState>

    /** Hot stream of raw JSON messages received from the daemon. */
    val incomingMessages: SharedFlow<String>

    /**
     * Initiates a connection to the daemon at the given [host] and [port].
     *
     * @param host IPv4 address or hostname of the daemon.
     * @param port Port the daemon is listening on (default 8765).
     */
    suspend fun connect(host: String, port: Int)

    /**
     * Gracefully disconnects from the daemon.
     * No-op if already disconnected.
     */
    suspend fun disconnect()

    /**
     * Sends a raw JSON message to the daemon.
     *
     * @param message JSON-encoded control packet.
     */
    suspend fun send(message: String)

    /**
     * Submits a 4-digit pairing PIN entered by the user.
     *
     * @param pin The 4-digit PIN string.
     */
    suspend fun submitPairingPIN(pin: String)
}
