// Package server provides the WebSocket hub and client management for the
// Deskflop daemon's real-time control channel.
//
// Architecture:
//
//	                    ┌──────────┐
//	  Android ──WS──▶  │  Client  │ ──readPump──▶ ParsePacket ──▶ InputHandler
//	                    │          │ ◀─writePump── send channel ◀── Hub.Broadcast
//	                    └──────────┘
//	                         │
//	                    ┌────▼─────┐
//	                    │   Hub    │  register / unregister / broadcast
//	                    └──────────┘
//
// The [Hub] is the central fan-out coordinator: it tracks connected clients
// and routes broadcast messages.  Each [Client] owns a read pump (incoming
// control packets) and a write pump (outgoing broadcast messages).  All
// dispatching goes through the [InputHandler] interface so that the server
// package stays decoupled from robotgo.
package server

import (
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"sync"
	"time"

	"github.com/coder/websocket"
	"github.com/coder/websocket/wsjson"
	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/auth"
	"github.com/deskflop/daemon/internal/clipboard"
	"github.com/deskflop/daemon/internal/network"
	"github.com/deskflop/daemon/internal/notify"
	"github.com/deskflop/daemon/internal/protocol"
)

// ─── InputHandler Interface ──────────────────────────────────────────────────

// InputHandler defines the contract for dispatching decoded control packets
// to the appropriate OS-level input subsystem (mouse, keyboard, macros).
// Implementations MUST be safe for concurrent use because multiple clients
// may send packets simultaneously.
type InputHandler interface {
	// HandleTrackpadDelta processes relative pointer movement and clicks.
	HandleTrackpadDelta(p protocol.TrackpadDelta)

	// HandleKeystroke processes a single key tap with optional modifiers.
	HandleKeystroke(p protocol.Keystroke)

	// HandleSystemMacro triggers a system-level macro action (Phase 4).
	HandleSystemMacro(p protocol.SystemMacro)
}

// ─── Hub ─────────────────────────────────────────────────────────────────────

// Hub maintains the set of active WebSocket clients and orchestrates
// registration, unregistration, and fan-out broadcasting.
//
// All mutations to the client set happen inside the Run goroutine via
// channels, making the Hub inherently concurrent-safe without external locking
// for those operations.  The RWMutex guards read-only snapshots taken outside
// the Run loop (e.g. client count for metrics).
type Hub struct {
	// clients is the canonical set of connected clients.
	clients map[*Client]bool

	// mu protects read-only access to clients from outside the Run loop.
	mu sync.RWMutex

	// register requests a new client be added to the hub.
	register chan *Client

	// unregister requests a client be removed from the hub.
	unregister chan *Client

	// broadcast delivers a message to every connected client.
	broadcast chan []byte

	// inputHandler dispatches decoded packets to the OS input subsystem.
	inputHandler InputHandler
}

// NewHub constructs a Hub wired to the given InputHandler for packet dispatch.
func NewHub(handler InputHandler) *Hub {
	return &Hub{
		clients:      make(map[*Client]bool),
		register:     make(chan *Client),
		unregister:   make(chan *Client),
		broadcast:    make(chan []byte, 256), // buffered to absorb burst broadcasts
		inputHandler: handler,
	}
}

// Run is the Hub's main event loop.  It processes client lifecycle events and
// fan-out broadcasts until ctx is cancelled.  Run MUST be started as a
// goroutine before any WebSocket connections are accepted.
func (h *Hub) Run(ctx context.Context) {
	log.Info().Msg("hub: event loop started")

	for {
		select {
		case <-ctx.Done():
			log.Info().Msg("hub: shutting down — closing all clients")
			h.mu.Lock()
			for client := range h.clients {
				close(client.send)
				delete(h.clients, client)
			}
			h.mu.Unlock()
			return

		case client := <-h.register:
			h.mu.Lock()
			h.clients[client] = true
			count := len(h.clients)
			h.mu.Unlock()
			log.Info().Int("totalClients", count).Msg("hub: client registered")

		case client := <-h.unregister:
			h.mu.Lock()
			if _, ok := h.clients[client]; ok {
				delete(h.clients, client)
				close(client.send)
			}
			count := len(h.clients)
			h.mu.Unlock()
			log.Info().Int("totalClients", count).Msg("hub: client unregistered")

		case data := <-h.broadcast:
			h.mu.RLock()
			for client := range h.clients {
				select {
				case client.send <- data:
				default:
					// Client's send buffer is full — drop the message to avoid
					// blocking the entire broadcast loop.
					log.Warn().Msg("hub: dropping broadcast message — client send buffer full")
				}
			}
			h.mu.RUnlock()
		}
	}
}

// Broadcast enqueues a raw JSON message for delivery to every connected client.
func (h *Hub) Broadcast(data []byte) {
	h.broadcast <- data
}

// ClientCount returns the number of currently connected clients.
func (h *Hub) ClientCount() int {
	h.mu.RLock()
	defer h.mu.RUnlock()
	return len(h.clients)
}

// ─── Client ──────────────────────────────────────────────────────────────────

// sendBufSize is the capacity of each client's outbound message buffer.
const sendBufSize = 64

// Client represents a single WebSocket connection managed by the Hub.
type Client struct {
	// conn is the underlying WebSocket connection (coder/websocket).
	conn *websocket.Conn

	// send is the buffered channel of outbound messages.
	send chan []byte

	// hub is a back-reference used during unregistration.
	hub *Hub

	// authenticated tracks whether the client has paired or authenticated.
	authenticated bool
}

// ─── WebSocket HTTP Handler ──────────────────────────────────────────────────

// HandleWebSocket returns an [http.HandlerFunc] that upgrades incoming HTTP
// requests to WebSocket connections, registers them with the Hub, and starts
// the read/write pump goroutines.
func HandleWebSocket(hub *Hub) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		// Accept the WebSocket upgrade.  InsecureSkipVerify allows connections
		// from any origin, which is fine for a LAN-only daemon.
		conn, err := websocket.Accept(w, r, &websocket.AcceptOptions{
			InsecureSkipVerify: true,
		})
		if err != nil {
			log.Error().Err(err).Str("remote", r.RemoteAddr).Msg("ws: accept failed")
			return
		}

		client := &Client{
			conn:          conn,
			send:          make(chan []byte, sendBufSize),
			hub:           hub,
			authenticated: false,
		}

		hub.register <- client

		log.Info().
			Str("remote", r.RemoteAddr).
			Msg("ws: client connected")

		// Start the write pump in a background goroutine.
		go client.writePump(r.Context())

		// Run the read pump synchronously to block the HTTP handler and
		// keep the request context alive until the client disconnects.
		client.readPump(r.Context(), hub.inputHandler)
	}
}

// ─── Read Pump ───────────────────────────────────────────────────────────────

// readPump reads messages from the WebSocket in a loop, parses them into
// typed control packets, and dispatches them to the InputHandler.
//
// When the connection is closed or an error occurs, the client is
// unregistered from the hub and the connection is closed.
func (c *Client) readPump(ctx context.Context, handler InputHandler) {
	defer func() {
		c.hub.unregister <- c
		c.conn.Close(websocket.StatusNormalClosure, "read pump exiting")
	}()

	for {
		// Read the next message.  coder/websocket returns an io.Reader; we
		// use wsjson.Read for convenience since all our packets are JSON.
		var raw []byte
		_, raw, err := c.conn.Read(ctx)
		if err != nil {
			// Check if this is a normal closure or context cancellation.
			if websocket.CloseStatus(err) == websocket.StatusNormalClosure ||
				ctx.Err() != nil {
				log.Info().Msg("ws: client disconnected gracefully")
			} else {
				log.Error().Err(err).Msg("ws: read error")
			}
			return
		}

		msg := string(raw)
		log.Debug().Interface("raw_message", msg).Msg("websocket: incoming message for auth")

		// Parse the raw JSON into a typed packet.
		pkt, payload, err := protocol.ParsePacket(raw)
		if err != nil {
			type TypeDetector struct {
				Type string `json:"type"`
			}
			var detector TypeDetector
			_ = json.Unmarshal(raw, &detector)

			if detector.Type == "AUTH" || detector.Type == "AUTH_HANDSHAKE" {
				log.Error().Err(err).Msg("Auth packet format mismatch")
				errMsg := fmt.Sprintf("Auth packet format mismatch: %v", err)
				_ = c.conn.Write(ctx, websocket.MessageText, []byte(errMsg))
			} else {
				log.Warn().Err(err).Msg("ws: failed to parse packet")
			}
			continue
		}

		// Enforce authentication gate. Only TypeAuthHandshake/TypeAuth is allowed until authenticated.
		if !c.authenticated && pkt.Type != protocol.TypeAuthHandshake && pkt.Type != protocol.TypeAuth {
			log.Warn().Str("type", pkt.Type).Msg("ws: unauthenticated packet rejected")
			
			resp := protocol.AuthResponse{
				Success: false,
				Message: "AUTH_REQUIRED",
			}
			respPayload, _ := json.Marshal(resp)
			respPkt := protocol.ControlPacket{
				Type:      protocol.TypeAuthHandshake,
				Timestamp: time.Now().UnixNano() / int64(time.Millisecond),
				Payload:   respPayload,
			}
			respBytes, _ := json.Marshal(respPkt)
			c.send <- respBytes
			continue
		}

		// Dispatch to the appropriate handler method.
		switch pkt.Type {
		case protocol.TypeTrackpadDelta:
			if p, ok := payload.(*protocol.TrackpadDelta); ok {
				handler.HandleTrackpadDelta(*p)
			}

		case protocol.TypeKeystroke:
			if p, ok := payload.(*protocol.Keystroke); ok {
				handler.HandleKeystroke(*p)
			}

		case protocol.TypeSystemMacro:
			if p, ok := payload.(*protocol.SystemMacro); ok {
				handler.HandleSystemMacro(*p)
			}

		case protocol.TypeClipboardSync:
			if p, ok := payload.(*protocol.ClipboardSync); ok {
				if err := clipboard.GetMonitor().WriteClipboard(p.Text); err != nil {
					log.Error().Err(err).Msg("ws: failed to write incoming remote text to clipboard")
				}
			}

		case protocol.TypeNotificationMirror:
			if p, ok := payload.(*protocol.NotificationMirror); ok {
				if err := notify.GetDisplay().Show(p.Title, p.Body); err != nil {
					log.Error().Err(err).Msg("ws: failed to spawn notification on desktop")
				}
			}

		case protocol.TypeAuthHandshake, protocol.TypeAuth:
			if p, ok := payload.(*protocol.AuthHandshake); ok {
				pm := auth.GetPairManager()
				var resp protocol.AuthResponse

				// If client provides a session token, verify it
				if p.Token != "" {
					if pm.VerifyToken(p.Token) {
						c.authenticated = true
						resp = protocol.AuthResponse{Success: true, Token: p.Token, Message: "Authenticated successfully"}
						log.Info().Msg("ws: client authenticated via session token")
					} else {
						resp = protocol.AuthResponse{Success: false, Message: "Invalid session token"}
						log.Warn().Msg("ws: client authentication failed — invalid session token")
					}
				} else if p.PINHash != "" {
					// Client attempts to pair with PIN hash
					if p.PINHash == pm.GetPINHash() {
						c.authenticated = true
						token, err := pm.GenerateSessionToken()
						if err != nil {
							resp = protocol.AuthResponse{Success: false, Message: "Failed to generate session token"}
							log.Error().Err(err).Msg("ws: failed to generate session token during pairing")
						} else {
							resp = protocol.AuthResponse{Success: true, Token: token, Message: "Pairing completed successfully"}
							log.Info().Msg("ws: client pairing completed successfully")
						}
					} else {
						resp = protocol.AuthResponse{Success: false, Message: "Invalid pairing PIN"}
						log.Warn().Msg("ws: client pairing failed — invalid PIN")
					}
				} else {
					resp = protocol.AuthResponse{Success: false, Message: "Missing pairing parameters"}
				}

				// Serialize response envelope
				respPayload, _ := json.Marshal(resp)
				respPkt := protocol.ControlPacket{
					Type:      protocol.TypeAuthHandshake,
					Timestamp: time.Now().UnixNano() / int64(time.Millisecond),
					Payload:   respPayload,
				}
				respBytes, _ := json.Marshal(respPkt)
				c.send <- respBytes
			}

		case protocol.TypeWebRTCOffer:
			if p, ok := payload.(*protocol.WebRTCSignaling); ok {
				answerSDP, err := network.GetWebRtcManager().HandleOffer(p.SDP)
				if err != nil {
					log.Error().Err(err).Msg("ws: failed to handle WebRTC offer")
					continue
				}

				resp := protocol.WebRTCSignaling{SDP: answerSDP}
				respPayload, _ := json.Marshal(resp)
				respPkt := protocol.ControlPacket{
					Type:      protocol.TypeWebRTCAnswer,
					Timestamp: time.Now().UnixNano() / int64(time.Millisecond),
					Payload:   respPayload,
				}
				respBytes, _ := json.Marshal(respPkt)
				c.send <- respBytes
			}

		case protocol.TypeWebRTCIceCandidate:
			if p, ok := payload.(*protocol.WebRTCSignaling); ok {
				err := network.GetWebRtcManager().HandleIceCandidate(p.Candidate, p.SdpMid, p.SdpMLineIndex)
				if err != nil {
					log.Error().Err(err).Msg("ws: failed to handle remote WebRTC ICE candidate")
				}
			}

		case protocol.TypeDirectoryRequest:
			log.Debug().Str("type", pkt.Type).Msg("ws: directory request — Phase 3 stub")

		default:
			log.Warn().Str("type", pkt.Type).Msg("ws: unhandled packet type")
		}
	}
}

// ─── Write Pump ──────────────────────────────────────────────────────────────

// writePump reads outbound messages from the client's send channel and writes
// them to the WebSocket connection.  It also sends periodic pings to detect
// dead connections.
func (c *Client) writePump(ctx context.Context) {
	// Ping interval to keep the connection alive and detect dead peers.
	ticker := time.NewTicker(30 * time.Second)
	defer ticker.Stop()

	for {
		select {
		case <-ctx.Done():
			return

		case msg, ok := <-c.send:
			if !ok {
				// Hub closed the channel — connection is being torn down.
				_ = c.conn.Close(websocket.StatusNormalClosure, "hub closed channel")
				return
			}
			if err := wsjson.Write(ctx, c.conn, msg); err != nil {
				log.Error().Err(err).Msg("ws: write error")
				return
			}

		case <-ticker.C:
			// Send a ping to keep the connection alive.
			if err := c.conn.Ping(ctx); err != nil {
				log.Warn().Err(err).Msg("ws: ping failed — connection may be dead")
				return
			}
		}
	}
}
