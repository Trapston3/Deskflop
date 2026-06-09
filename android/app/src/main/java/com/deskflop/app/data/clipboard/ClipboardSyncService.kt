package com.deskflop.app.data.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.deskflop.app.data.model.ControlPacket
import com.deskflop.app.data.repository.RemoteControlRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Service that handles bi-directional clipboard synchronization between Android and Go.
 *
 * Implements a thread-safe local MD5 cache lookup to discard self-writes on both sides,
 * fully preventing infinite echoes.
 */
@Singleton
class ClipboardSyncService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: RemoteControlRepository,
) {
    private val tag = "ClipboardSyncService"
    private val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastHash = AtomicReference<String?>(null)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        processLocalClipboardChange()
    }

    private var isListening = false

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /**
     * Registers the primary clip listener and starts observing WebSocket events.
     */
    fun start() {
        if (isListening) return
        isListening = true
        mainHandler.post {
            clipboardManager.addPrimaryClipChangedListener(clipListener)
        }
        observeIncomingClipboardPackets()
        Log.i(tag, "ClipboardSyncService active")
    }

    /**
     * Removes the clipboard listener.
     */
    fun stop() {
        if (!isListening) return
        isListening = false
        mainHandler.post {
            clipboardManager.removePrimaryClipChangedListener(clipListener)
        }
        Log.i(tag, "ClipboardSyncService inactive")
    }

    /**
     * Intercepts OS-level clipboard events, updates cache, and broadcasts to daemon.
     */
    private fun processLocalClipboardChange() {
        val clip = clipboardManager.primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).text?.toString() ?: return
        if (text.isEmpty()) return

        val md5 = text.md5()
        val previous = lastHash.get()
        if (md5 == previous) {
            // Already processed this text (e.g., received from daemon)
            return
        }

        lastHash.set(md5)
        Log.d(tag, "Local clipboard copied: '$text' (hash: $md5). Syncing...")

        serviceScope.launch {
            try {
                repository.sendClipboardSync(text)
            } catch (e: Exception) {
                Log.e(tag, "Failed to broadcast local clipboard", e)
            }
        }
    }

    /**
     * Listens for incoming `CLIPBOARD_SYNC` messages from WebSocket.
     */
    private fun observeIncomingClipboardPackets() {
        repository.observeIncoming()
            .onEach { rawJson ->
                try {
                    val packet = json.decodeFromString<ControlPacket>(rawJson)
                    if (packet.type == "CLIPBOARD_SYNC") {
                        val payloadObj = packet.payload as? JsonObject ?: return@onEach
                        val text = payloadObj["text"]?.jsonPrimitive?.content ?: return@onEach
                        if (text.isEmpty()) return@onEach

                        val md5 = text.md5()
                        val previous = lastHash.get()
                        if (md5 != previous) {
                            lastHash.set(md5)
                            Log.d(tag, "Incoming clipboard text: '$text' (hash: $md5). Applying...")
                            mainHandler.post {
                                clipboardManager.setPrimaryClip(ClipData.newPlainText("remote", text))
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(tag, "Error processing incoming clipboard packet", e)
                }
            }
            .launchIn(serviceScope)
    }

    /**
     * MD5 checksum helper.
     */
    private fun String.md5(): String {
        return try {
            val digest = MessageDigest.getInstance("MD5")
            val bytes = digest.digest(this.toByteArray(Charsets.UTF_8))
            bytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            this.hashCode().toString()
        }
    }
}
