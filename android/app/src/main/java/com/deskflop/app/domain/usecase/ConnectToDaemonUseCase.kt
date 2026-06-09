package com.deskflop.app.domain.usecase

import com.deskflop.app.data.repository.RemoteControlRepository
import javax.inject.Inject

/**
 * Initiates a connection to the Deskflop daemon.
 *
 * This use case validates inputs and delegates to the repository.
 * It is the single entry point for connection logic from the presentation layer.
 */
class ConnectToDaemonUseCase @Inject constructor(
    private val repository: RemoteControlRepository,
) {

    /**
     * Connects to the daemon at the specified [host] and [port].
     *
     * @param host IPv4 address or hostname of the daemon.
     * @param port Port the daemon is listening on.
     * @throws IllegalArgumentException if [host] is blank or [port] is out of range.
     */
    suspend operator fun invoke(host: String, port: Int) {
        require(host.isNotBlank()) { "Host address must not be blank" }
        require(port in 1..65535) { "Port must be between 1 and 65535" }
        repository.connect(host, port)
    }
}
