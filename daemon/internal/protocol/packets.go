// Package protocol defines the unified control packet schema used for
// communication between the Android client and the Go daemon over WebSocket.
//
// Every message on the wire is a JSON-encoded [ControlPacket] whose Type field
// selects one of the typed payload structs (TrackpadDelta, Keystroke, etc.).
// The [ParsePacket] function deserialises the envelope and returns both the
// raw packet and the concrete, type-switched payload for immediate dispatch.
package protocol

import (
	"encoding/json"
	"fmt"
)

// ─── Packet Type Constants ───────────────────────────────────────────────────
// These string constants are the canonical wire names shared between the
// Android client and the Go daemon.  They MUST match the sealed-class
// discriminators on the Kotlin side exactly.

const (
	// TypeTrackpadDelta carries relative pointer movement and optional click info.
	TypeTrackpadDelta = "TRACKPAD_DELTA"

	// TypeKeystroke carries a single key tap with optional modifier keys.
	TypeKeystroke = "KEYSTROKE"

	// TypeSystemMacro triggers a predefined OS-level action (Phase 4).
	TypeSystemMacro = "SYSTEM_MACRO"

	// TypeClipboardSync synchronises clipboard text bi-directionally (Phase 3).
	TypeClipboardSync = "CLIPBOARD_SYNC"

	// TypeNotificationMirror mirrors an Android notification to the desktop (Phase 4).
	TypeNotificationMirror = "NOTIFICATION_MIRROR"

	// TypeDirectoryRequest requests a file-system listing or action (Phase 3).
	TypeDirectoryRequest = "DIRECTORY_REQUEST"

	// TypeAuthHandshake is used for PIN-based pairing and session authentication.
	TypeAuthHandshake = "AUTH_HANDSHAKE"

	// TypeAuth is the flat auth packet type sent by Android client.
	TypeAuth = "AUTH"

	// TypeWebRTCOffer is sent by the client to initiate WebRTC SDP handshaking.
	TypeWebRTCOffer = "WEBRTC_OFFER"

	// TypeWebRTCAnswer is sent by the daemon to respond to the client's SDP offer.
	TypeWebRTCAnswer = "WEBRTC_ANSWER"

	// TypeWebRTCIceCandidate is used to exchange network candidate details.
	TypeWebRTCIceCandidate = "WEBRTC_ICE_CANDIDATE"
)

// ─── Click Type Constants ────────────────────────────────────────────────────

const (
	ClickNone   = "NONE"
	ClickLeft   = "LEFT"
	ClickRight  = "RIGHT"
	ClickDouble = "DOUBLE"
)

// ─── Wire Envelope ───────────────────────────────────────────────────────────

// ControlPacket is the top-level JSON envelope for every message on the
// WebSocket control channel.  The Payload field is kept as raw JSON so that
// it can be lazily decoded into the correct typed struct after inspecting Type.
type ControlPacket struct {
	// Type discriminator — one of the Type* constants above.
	Type string `json:"type"`

	// Timestamp is a Unix-epoch millisecond timestamp set by the sender.
	Timestamp int64 `json:"timestamp"`

	// Payload is the type-specific JSON body, decoded lazily.
	Payload json.RawMessage `json:"payload"`
}

// ─── Typed Payloads ──────────────────────────────────────────────────────────

// TrackpadDelta represents a relative pointer movement with an optional click.
type TrackpadDelta struct {
	// DX is the horizontal delta in logical pixels.
	DX float64 `json:"dx"`

	// DY is the vertical delta in logical pixels.
	DY float64 `json:"dy"`

	// ClickType is one of NONE, LEFT, RIGHT, DOUBLE.
	ClickType string `json:"clickType"`
}

// Keystroke represents a single key press with zero or more modifier keys.
type Keystroke struct {
	// Key is either a named key ("enter", "backspace") or a printable character.
	Key string `json:"key"`

	// Modifiers is a list of active modifiers, e.g. ["CTRL","SHIFT"].
	Modifiers []string `json:"modifiers"`
}

// SystemMacro triggers a predefined OS-level action such as locking the
// screen or toggling media playback.  Implemented in Phase 4.
type SystemMacro struct {
	// Action is the macro verb, e.g. "LOCK_SCREEN", "MEDIA_PLAY_PAUSE".
	Action string `json:"action"`

	// Target is an optional argument for the action (e.g. an app name).
	Target string `json:"target"`
}

// ClipboardSync carries clipboard text for bi-directional sync (Phase 3).
type ClipboardSync struct {
	// Text is the clipboard content.
	Text string `json:"text"`
}

// NotificationMirror mirrors an Android notification to the desktop (Phase 4).
type NotificationMirror struct {
	// ID is the unique notification identifier on the Android side.
	ID string `json:"id"`

	// Title is the notification title.
	Title string `json:"title"`

	// Body is the notification body text.
	Body string `json:"body"`
}

// DirectoryRequest asks the daemon to list or act on a file-system path (Phase 3).
type DirectoryRequest struct {
	// Path is the absolute file-system path to inspect.
	Path string `json:"path"`

	// Action is the requested operation, e.g. "LIST", "OPEN", "DELETE".
	Action string `json:"action"`
}

// AuthHandshake contains pairing PIN hashes or saved tokens sent by the client.
type AuthHandshake struct {
	PINHash string `json:"pinHash"`
	Token   string `json:"token"`
}

// AuthResponse returns pairing success states and persistent authorization tokens.
type AuthResponse struct {
	Success bool   `json:"success"`
	Token   string `json:"token"`
	Message string `json:"message"`
}

// WebRTCSignaling represents WebRTC SDP and ICE signaling payloads.
type WebRTCSignaling struct {
	SDP           string `json:"sdp"`
	Candidate     string `json:"candidate"`
	SdpMid        string `json:"sdpMid"`
	SdpMLineIndex int    `json:"sdpMLineIndex"`
}

// ─── Packet Parser ───────────────────────────────────────────────────────────

// ParsePacket deserialises a raw JSON message into a ControlPacket envelope
// and then decodes the Payload into the appropriate typed struct.
//
// Returns:
//   - The parsed ControlPacket (always populated on success).
//   - The concrete payload value (e.g. *TrackpadDelta, *Keystroke, …).
//   - An error if the JSON is malformed or the Type is unrecognised.
func ParsePacket(data []byte) (*ControlPacket, interface{}, error) {
	var pkt ControlPacket
	if err := json.Unmarshal(data, &pkt); err != nil {
		return nil, nil, fmt.Errorf("protocol: unmarshal envelope: %w", err)
	}

	switch pkt.Type {
	case TypeTrackpadDelta:
		var p TrackpadDelta
		if err := json.Unmarshal(pkt.Payload, &p); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal TrackpadDelta payload: %w", err)
		}
		return &pkt, &p, nil

	case TypeKeystroke:
		var p Keystroke
		if err := json.Unmarshal(pkt.Payload, &p); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal Keystroke payload: %w", err)
		}
		return &pkt, &p, nil

	case TypeSystemMacro:
		var p SystemMacro
		if err := json.Unmarshal(pkt.Payload, &p); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal SystemMacro payload: %w", err)
		}
		return &pkt, &p, nil

	case TypeClipboardSync:
		var p ClipboardSync
		if err := json.Unmarshal(pkt.Payload, &p); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal ClipboardSync payload: %w", err)
		}
		return &pkt, &p, nil

	case TypeNotificationMirror:
		var p NotificationMirror
		if err := json.Unmarshal(pkt.Payload, &p); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal NotificationMirror payload: %w", err)
		}
		return &pkt, &p, nil

	case TypeDirectoryRequest:
		var p DirectoryRequest
		if err := json.Unmarshal(pkt.Payload, &p); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal DirectoryRequest payload: %w", err)
		}
		return &pkt, &p, nil

	case TypeAuthHandshake:
		var p AuthHandshake
		if err := json.Unmarshal(pkt.Payload, &p); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal AuthHandshake payload: %w", err)
		}
		return &pkt, &p, nil

	case TypeAuth:
		var p AuthHandshake
		type FlatAuth struct {
			PIN string `json:"pin"`
		}
		var f FlatAuth
		if err := json.Unmarshal(data, &f); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal flat Auth payload: %w", err)
		}
		p.PINHash = f.PIN
		return &pkt, &p, nil

	case TypeWebRTCOffer, TypeWebRTCAnswer, TypeWebRTCIceCandidate:
		var p WebRTCSignaling
		if err := json.Unmarshal(pkt.Payload, &p); err != nil {
			return &pkt, nil, fmt.Errorf("protocol: unmarshal WebRTCSignaling payload: %w", err)
		}
		return &pkt, &p, nil

	default:
		return &pkt, nil, fmt.Errorf("protocol: unknown packet type %q", pkt.Type)
	}
}
