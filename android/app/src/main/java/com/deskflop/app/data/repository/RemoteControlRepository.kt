package com.deskflop.app.data.repository

import com.deskflop.app.data.model.clipboardSyncPacket
import com.deskflop.app.data.model.keystrokePacket
import com.deskflop.app.data.model.notificationMirrorPacket
import com.deskflop.app.data.model.systemMacroPacket
import com.deskflop.app.data.model.trackpadDeltaPacket
import com.deskflop.app.data.network.ConnectionManager
import com.deskflop.app.data.network.INetworkTransport
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository that encapsulates remote control operations.
 *
 * Translates high-level commands (trackpad drag, keystroke) into serialized
 * JSON strings and sends them through the active transport.
 * Also exposes a [Flow] of incoming daemon messages for observation.
 *
 * @param connectionManager Handles connection lifecycle.
 * @param networkTransport Active network transport for sending/receiving packets.
 */
@Singleton
class RemoteControlRepository @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val networkTransport: INetworkTransport
) {

    /**
     * Sends a trackpad delta packet to the daemon.
     *
     * @param dx Horizontal movement delta.
     * @param dy Vertical movement delta.
     * @param clickType Click type: "NONE", "LEFT", "RIGHT", or "DOUBLE".
     */
    suspend fun sendTrackpadDelta(
        dx: Float,
        dy: Float,
        clickType: String = "NONE",
    ) {
        // Routed directly through your clean, unified transport abstraction interface
        networkTransport.send(trackpadDeltaPacket(dx, dy, clickType))
    }

    /**
     * Sends a keystroke packet to the daemon.
     *
     * @param key Key identifier (e.g., "a", "Enter", "Escape").
     * @param modifiers Active modifier keys (e.g., "Ctrl", "Shift").
     */
    suspend fun sendKeystroke(
        key: String,
        modifiers: List<String> = emptyList(),
    ) {
        networkTransport.send(keystrokePacket(key, modifiers))
    }

    /**
     * Sends a clipboard synchronization packet to the daemon.
     *
     * @param text The clipboard text content.
     */
    suspend fun sendClipboardSync(text: String) {
        networkTransport.send(clipboardSyncPacket(text))
    }

    /**
     * Sends a notification mirror packet to the daemon.
     *
     * @param id The notification ID.
     * @param title The notification title.
     * @param body The notification message body.
     */
    suspend fun sendNotificationMirror(id: String, title: String, body: String) {
        networkTransport.send(notificationMirrorPacket(id, title, body))
    }

    /**
     * Sends a system macro trigger packet to the daemon.
     *
     * @param action The macro action name (e.g. "LAUNCH").
     * @param target The target argument (e.g. "vscode").
     */
    suspend fun sendSystemMacro(action: String, target: String) {
        networkTransport.send(systemMacroPacket(action, target))
    }

    /**
     * Observes incoming messages from the daemon.
     *
     * @return Hot [Flow] of raw JSON message strings.
     */
    fun observeIncoming(): Flow<String> = networkTransport.incomingMessages

    /**
     * Connects to the daemon.
     *
     * @param host IPv4 address or hostname.
     * @param port Daemon port.
     */
    suspend fun connect(host: String, port: Int) {
        connectionManager.connect(host, port)
    }

    /**
     * Disconnects from the daemon.
     */
    suspend fun disconnect() {
        connectionManager.disconnect()
    }
}