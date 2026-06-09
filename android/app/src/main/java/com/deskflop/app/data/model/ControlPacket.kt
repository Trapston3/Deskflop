package com.deskflop.app.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Unified control packet sent over the WebSocket transport.
 *
 * Every interaction — trackpad deltas, keystrokes, macros — is serialized
 * into this envelope format before transmission. The [type] field is used
 * by the Go daemon to dispatch the packet to the correct handler, and
 * [payload] carries the type-specific data as a flexible [JsonElement].
 *
 * @property type Packet type identifier (e.g., "TRACKPAD_DELTA", "KEYSTROKE").
 * @property timestamp Unix epoch millis when the packet was created.
 * @property payload Type-specific data as a [JsonElement].
 */
@Serializable
data class ControlPacket(
    val type: String,
    val timestamp: Long = System.currentTimeMillis(),
    val payload: JsonElement,
)

/** Shared Json instance configured for the control protocol. */
private val packetJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

/**
 * Creates a JSON-encoded TRACKPAD_DELTA packet.
 *
 * @param dx Horizontal delta in device-independent pixels.
 * @param dy Vertical delta in device-independent pixels.
 * @param clickType One of "NONE", "LEFT", "RIGHT", "DOUBLE".
 * @return JSON string ready for WebSocket transmission.
 */
fun trackpadDeltaPacket(
    dx: Float,
    dy: Float,
    clickType: String = "NONE",
): String {
    val payload = buildJsonObject {
        put("dx", dx)
        put("dy", dy)
        put("clickType", clickType)
    }
    return packetJson.encodeToString(
        ControlPacket.serializer(),
        ControlPacket(type = "TRACKPAD_DELTA", payload = payload),
    )
}

/**
 * Creates a JSON-encoded KEYSTROKE packet.
 *
 * @param key The key identifier (e.g., "a", "Enter", "Escape").
 * @param modifiers Active modifier keys (e.g., "Ctrl", "Shift", "Alt").
 * @return JSON string ready for WebSocket transmission.
 */
fun keystrokePacket(
    key: String,
    modifiers: List<String> = emptyList(),
): String {
    val payload = buildJsonObject {
        put("key", key)
        putJsonArray("modifiers") {
            modifiers.forEach { add(JsonPrimitive(it)) }
        }
    }
    return packetJson.encodeToString(
        ControlPacket.serializer(),
        ControlPacket(type = "KEYSTROKE", payload = payload),
    )
}

/**
 * Creates a JSON-encoded SYSTEM_MACRO packet (Phase 4).
 *
 * @param action The macro action (e.g., "LAUNCH", "EXECUTE").
 * @param target The target application or command path.
 * @return JSON string ready for WebSocket transmission.
 */
fun systemMacroPacket(
    action: String,
    target: String,
): String {
    val payload = buildJsonObject {
        put("action", action)
        put("target", target)
    }
    return packetJson.encodeToString(
        ControlPacket.serializer(),
        ControlPacket(type = "SYSTEM_MACRO", payload = payload),
    )
}

/**
 * Creates a JSON-encoded CLIPBOARD_SYNC packet (Phase 3).
 *
 * @param text The clipboard text content to synchronize.
 * @return JSON string ready for WebSocket transmission.
 */
fun clipboardSyncPacket(text: String): String {
    val payload = buildJsonObject {
        put("text", text)
    }
    return packetJson.encodeToString(
        ControlPacket.serializer(),
        ControlPacket(type = "CLIPBOARD_SYNC", payload = payload),
    )
}

/**
 * Creates a JSON-encoded NOTIFICATION_MIRROR packet (Phase 4).
 *
 * @param id The unique notification ID.
 * @param title The notification title.
 * @param body The notification body content.
 * @return JSON string ready for WebSocket transmission.
 */
fun notificationMirrorPacket(id: String, title: String, body: String): String {
    val payload = buildJsonObject {
        put("id", id)
        put("title", title)
        put("body", body)
    }
    return packetJson.encodeToString(
        ControlPacket.serializer(),
        ControlPacket(type = "NOTIFICATION_MIRROR", payload = payload),
    )
}

/**
 * Creates a JSON-encoded WEBRTC_OFFER packet.
 */
fun webrtcOfferPacket(sdp: String): String {
    val payload = buildJsonObject {
        put("sdp", sdp)
    }
    return packetJson.encodeToString(
        ControlPacket.serializer(),
        ControlPacket(type = "WEBRTC_OFFER", payload = payload)
    )
}

/**
 * Creates a JSON-encoded WEBRTC_ICE_CANDIDATE packet.
 */
fun webrtcIceCandidatePacket(candidate: String, sdpMid: String, sdpMLineIndex: Int): String {
    val payload = buildJsonObject {
        put("candidate", candidate)
        put("sdpMid", sdpMid)
        put("sdpMLineIndex", sdpMLineIndex)
    }
    return packetJson.encodeToString(
        ControlPacket.serializer(),
        ControlPacket(type = "WEBRTC_ICE_CANDIDATE", payload = payload)
    )
}

