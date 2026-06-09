package com.deskflop.app.domain.model

/**
 * Sealed interface representing all possible states of the network transport.
 *
 * This is a domain-level model consumed by ViewModels and the UI layer.
 * Each state carries only the data needed for display and decision-making.
 */
sealed interface ConnectionState {

    /** No active connection. Initial state. */
    data object Disconnected : ConnectionState

    /** Connection attempt is in progress. */
    data object Connecting : ConnectionState

    /**
     * Successfully connected to the daemon.
     *
     * @property host The daemon's IP address or hostname.
     * @property port The daemon's listening port.
     */
    data class Connected(
        val host: String,
        val port: Int,
    ) : ConnectionState

    /**
     * Automatic reconnection is in progress after a connection failure.
     *
     * @property attempt Current reconnection attempt (1-indexed).
     * @property maxAttempts Maximum number of attempts before giving up.
     */
    data class Reconnecting(
        val attempt: Int,
        val maxAttempts: Int,
    ) : ConnectionState

    /** Connection is open but requires 4-digit PIN pairing. */
    data object NeedsPairing : ConnectionState

    /**
     * An irrecoverable error occurred.
     *
     * @property message Human-readable error description.
     */
    data class Error(
        val message: String,
    ) : ConnectionState
}
