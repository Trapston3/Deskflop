package com.deskflop.app.data.network

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.deskflop.app.data.model.ControlPacket
import com.deskflop.app.domain.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * OkHttp WebSocket implementation of [INetworkTransport] upgraded with secure session token authentication.
 *
 * @param okHttpClient Injected OkHttpClient with ping/timeout configuration.
 * @param dataStore Secure DataStore preferences mapping session tokens.
 */
@Singleton
class WebSocketClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val dataStore: DataStore<Preferences>,
) : INetworkTransport {

    companion object {
        private const val TAG = "WebSocketClient"
        private const val WS_PATH = "/ws/control"
        private const val INITIAL_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val DEFAULT_MAX_RETRIES = 10
        private const val NORMAL_CLOSURE_CODE = 1000
        private const val NORMAL_CLOSURE_REASON = "Client disconnect"
        private val AUTH_TOKEN_KEY = stringPreferencesKey("auth_token")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override val incomingMessages: SharedFlow<String> = _incomingMessages.asSharedFlow()

    private var webSocket: WebSocket? = null
    private var currentHost: String = ""
    private var currentPort: Int = 0
    private var reconnectAttempt = 0
    private var maxRetries = DEFAULT_MAX_RETRIES
    private var shouldReconnect = false

    @Volatile
    private var pendingPin: String? = null

    fun setPendingPin(pin: String?) {
        this.pendingPin = pin
    }

    private val packetJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    override suspend fun connect(host: String, port: Int) {
        disconnectInternal()

        currentHost = host
        currentPort = port
        reconnectAttempt = 0
        shouldReconnect = true

        _connectionState.value = ConnectionState.Connecting
        openWebSocket(host, port)
    }

    override suspend fun disconnect() {
        shouldReconnect = false
        disconnectInternal()
        _connectionState.value = ConnectionState.Disconnected
    }

    override suspend fun send(message: String) {
        val ws = webSocket
        if (ws == null || _connectionState.value !is ConnectionState.Connected) {
            Log.w(TAG, "send() called while disconnected — dropping message")
            return
        }

        val sent = ws.send(message)
        if (!sent) {
            Log.e(TAG, "WebSocket.send() returned false — message may have been dropped")
        }
    }

    override suspend fun submitPairingPIN(pin: String) {
        val ws = webSocket
        if (ws == null) {
            Log.w(TAG, "submitPairingPIN called while disconnected")
            return
        }

        val pinHash = pin.sha256()
        Log.i(TAG, "Submitting pairing PIN hash: $pinHash")

        scope.launch {
            try {
                val authPacket = AuthPacket(type = "AUTH", pin = pinHash)
                val pkt = packetJson.encodeToString(AuthPacket.serializer(), authPacket)
                ws.send(pkt)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to submit pairing PIN", e)
            }
        }
    }

    private fun openWebSocket(host: String, port: Int) {
        val url = "ws://$host:$port$WS_PATH"
        Log.d(TAG, "Opening WebSocket → $url")

        val request = Request.Builder()
            .url(url)
            .build()

        webSocket = okHttpClient.newWebSocket(request, DeskflopWebSocketListener())
    }

    private fun disconnectInternal() {
        webSocket?.close(NORMAL_CLOSURE_CODE, NORMAL_CLOSURE_REASON)
        webSocket = null
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect) return
        if (reconnectAttempt >= maxRetries) {
            Log.e(TAG, "Max reconnect attempts ($maxRetries) reached")
            _connectionState.value = ConnectionState.Error("Connection lost after $maxRetries attempts")
            return
        }

        reconnectAttempt++
        _connectionState.value = ConnectionState.Reconnecting(
            attempt = reconnectAttempt,
            maxAttempts = maxRetries,
        )

        val backoffMs = min(
            INITIAL_BACKOFF_MS * (1L shl (reconnectAttempt - 1).coerceAtMost(5)),
            MAX_BACKOFF_MS,
        )

        Log.d(TAG, "Reconnecting in ${backoffMs}ms (attempt $reconnectAttempt/$maxRetries)")

        scope.launch {
            delay(backoffMs)
            if (shouldReconnect) {
                openWebSocket(currentHost, currentPort)
            }
        }
    }

    private fun String.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(this.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    private inner class DeskflopWebSocketListener : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            Log.i(TAG, "WebSocket connected to $currentHost:$currentPort — negotiating authentication")
            reconnectAttempt = 0

            scope.launch {
                val pin = pendingPin
                if (!pin.isNullOrEmpty()) {
                    Log.i(TAG, "Authenticating with scanned pairing PIN...")
                    val pinHash = pin.sha256()
                    val authPacket = AuthPacket(type = "AUTH", pin = pinHash)
                    val pkt = packetJson.encodeToString(AuthPacket.serializer(), authPacket)
                    webSocket.send(pkt)
                    pendingPin = null
                } else {
                    val token = dataStore.data.map { it[AUTH_TOKEN_KEY] }.firstOrNull()
                    if (!token.isNullOrEmpty()) {
                        Log.i(TAG, "Authenticating with saved secure session token...")
                        val payload = buildJsonObject {
                            put("token", token)
                        }
                        val pkt = packetJson.encodeToString(
                            ControlPacket.serializer(),
                            ControlPacket(type = "AUTH_HANDSHAKE", payload = payload)
                        )
                        webSocket.send(pkt)
                    } else {
                        Log.i(TAG, "No session token exists — prompting PIN entry")
                        _connectionState.value = ConnectionState.NeedsPairing
                    }
                }
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            try {
                val packet = packetJson.decodeFromString<ControlPacket>(text)
                if (packet.type == "AUTH_HANDSHAKE") {
                    val payloadObj = packet.payload as? JsonObject ?: return
                    val success = payloadObj["success"]?.jsonPrimitive?.boolean ?: false
                    val token = payloadObj["token"]?.jsonPrimitive?.content ?: ""
                    val message = payloadObj["message"]?.jsonPrimitive?.content ?: ""

                    if (success) {
                        Log.i(TAG, "Authentication successful: $message")
                        if (token.isNotEmpty()) {
                            scope.launch {
                                dataStore.edit { prefs ->
                                    prefs[AUTH_TOKEN_KEY] = token
                                }
                            }
                        }
                        _connectionState.value = ConnectionState.Connected(
                            host = currentHost,
                            port = currentPort,
                        )
                    } else {
                        Log.w(TAG, "Authentication failed: $message")
                        _connectionState.value = ConnectionState.Error("Authentication failed: $message")
                        if (message.contains("session token", ignoreCase = true)) {
                            scope.launch {
                                dataStore.edit { prefs ->
                                    prefs.remove(AUTH_TOKEN_KEY)
                                }
                                _connectionState.value = ConnectionState.NeedsPairing
                            }
                        }
                    }
                    return
                }
            } catch (e: Exception) {
                // Not an auth packet, proceed
            }

            scope.launch {
                _incomingMessages.emit(text)
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.e(TAG, "WebSocket failure: ${t.message}", t)
            this@WebSocketClient.webSocket = null

            if (shouldReconnect) {
                scheduleReconnect()
            } else {
                _connectionState.value = ConnectionState.Error(t.message ?: "Unknown WebSocket error")
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE_CODE, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            this@WebSocketClient.webSocket = null

            if (shouldReconnect && code != NORMAL_CLOSURE_CODE) {
                scheduleReconnect()
            } else {
                _connectionState.value = ConnectionState.Disconnected
            }
        }
    }
}

@Serializable
data class AuthPacket(
    val type: String = "AUTH",
    val pin: String
)

