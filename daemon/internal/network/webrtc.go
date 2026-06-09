package network

import (
	"encoding/binary"
	"fmt"
	"math"
	"sync"

	"github.com/pion/webrtc/v3"
	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/protocol"
)

// InputHandler defines the required subset of input dispatch capabilities.
// This allows implicit satisfaction from server.InputHandler, completely
// decoupling the network package from the server package.
type InputHandler interface {
	HandleTrackpadDelta(p protocol.TrackpadDelta)
	HandleKeystroke(p protocol.Keystroke)
	HandleSystemMacro(p protocol.SystemMacro)
}

// WebRtcManager coordinates the peer-to-peer WebRTC signaling and data channel lifecycle.
type WebRtcManager struct {
	mu             sync.Mutex
	peerConnection *webrtc.PeerConnection
	inputHandler   InputHandler
	OnSignaling    func(packetType string, sdp string, candidate string, sdpMid string, sdpMLineIndex int)
}

var (
	instance *WebRtcManager
	once     sync.Once
)

// GetWebRtcManager returns the singleton manager instance.
func GetWebRtcManager() *WebRtcManager {
	once.Do(func() {
		instance = &WebRtcManager{}
	})
	return instance
}

// Initialize configures the manager with the input handler.
func (w *WebRtcManager) Initialize(handler InputHandler) {
	w.mu.Lock()
	defer w.mu.Unlock()
	w.inputHandler = handler
}

// HandleOffer processes the incoming SDP offer, sets up the PeerConnection and DataChannel listeners,
// sets the remote description, generates a local SDP answer, and returns it.
func (w *WebRtcManager) HandleOffer(sdpOffer string) (string, error) {
	w.mu.Lock()
	defer w.mu.Unlock()

	log.Info().Msg("webrtc: received remote SDP offer — initializing peer connection")

	// Disconnect existing peer connection if active
	if w.peerConnection != nil {
		w.peerConnection.Close()
	}

	config := webrtc.Configuration{
		ICEServers: []webrtc.ICEServer{
			{
				URLs: []string{"stun:stun.l.google.com:19302"},
			},
		},
	}

	pc, err := webrtc.NewPeerConnection(config)
	if err != nil {
		log.Error().Err(err).Msg("webrtc: failed to create peer connection")
		return "", err
	}
	w.peerConnection = pc

	// Track ICE connection state transitions
	pc.OnICEConnectionStateChange(func(state webrtc.ICEConnectionState) {
		log.Info().Str("state", state.String()).Msg("webrtc: ICE connection state changed")
	})

	// Generate local candidates and forward them across signaling callback hook
	pc.OnICECandidate(func(c *webrtc.ICECandidate) {
		if c == nil {
			return
		}
		w.mu.Lock()
		onSig := w.OnSignaling
		w.mu.Unlock()

		if onSig != nil {
			candidateInit := c.ToJSON()
			sdpMid := ""
			if candidateInit.SDPMid != nil {
				sdpMid = *candidateInit.SDPMid
			}
			sdpMLineIndex := 0
			if candidateInit.SDPMLineIndex != nil {
				sdpMLineIndex = int(*candidateInit.SDPMLineIndex)
			}
			log.Info().Str("candidate", candidateInit.Candidate).Msg("webrtc: local ICE candidate gathered — forwarding to handler")
			onSig(protocol.TypeWebRTCIceCandidate, "", candidateInit.Candidate, sdpMid, sdpMLineIndex)
		}
	})

	// Configure Data Channel listener
	pc.OnDataChannel(func(d *webrtc.DataChannel) {
		log.Info().Str("label", d.Label()).Msg("webrtc: data channel established by client")

		if d.Label() == "deskflop-control" {
			d.OnMessage(func(msg webrtc.DataChannelMessage) {
				w.processDataChannelPayload(msg.Data, msg.IsString)
			})
		}
	})

	// Set remote description
	err = pc.SetRemoteDescription(webrtc.SessionDescription{
		Type: webrtc.SDPTypeOffer,
		SDP:  sdpOffer,
	})
	if err != nil {
		log.Error().Err(err).Msg("webrtc: failed to set remote description")
		return "", err
	}

	// Create local description answer
	answer, err := pc.CreateAnswer(nil)
	if err != nil {
		log.Error().Err(err).Msg("webrtc: failed to create local answer")
		return "", err
	}

	err = pc.SetLocalDescription(answer)
	if err != nil {
		log.Error().Err(err).Msg("webrtc: failed to set local description")
		return "", err
	}

	return answer.SDP, nil
}

// HandleIceCandidate injects a negotiated ICE candidate from the remote client.
func (w *WebRtcManager) HandleIceCandidate(candidate string, sdpMid string, sdpMLineIndex int) error {
	w.mu.Lock()
	pc := w.peerConnection
	w.mu.Unlock()

	if pc == nil {
		log.Warn().Msg("webrtc: ignored remote ICE candidate — peer connection is uninitialized")
		return fmt.Errorf("webrtc: peer connection is nil")
	}

	mIndex := uint16(sdpMLineIndex)
	err := pc.AddICECandidate(webrtc.ICECandidateInit{
		Candidate:     candidate,
		SDPMid:        &sdpMid,
		SDPMLineIndex: &mIndex,
	})
	if err != nil {
		log.Error().Err(err).Msg("webrtc: failed to add ICE candidate")
		return err
	}

	log.Debug().Str("candidate", candidate).Msg("webrtc: successfully added remote ICE candidate")
	return nil
}

// processDataChannelPayload parses text or binary control packets and routes them to the InputHandler.
func (w *WebRtcManager) processDataChannelPayload(data []byte, isString bool) {
	if !isString {
		// Handle high-speed unbuffered 10-byte binary trackpad packets (matching BLE layout)
		if len(data) == 10 && data[0] == 1 {
			dxBits := binary.LittleEndian.Uint32(data[1:5])
			dyBits := binary.LittleEndian.Uint32(data[5:9])
			dx := math.Float32frombits(dxBits)
			dy := math.Float32frombits(dyBits)

			clickTypeByte := data[9]
			var clickType string
			switch clickTypeByte {
			case 1:
				clickType = protocol.ClickLeft
			case 2:
				clickType = protocol.ClickRight
			case 3:
				clickType = protocol.ClickDouble
			default:
				clickType = protocol.ClickNone
			}

			w.inputHandler.HandleTrackpadDelta(protocol.TrackpadDelta{
				DX:        float64(dx),
				DY:        float64(dy),
				ClickType: clickType,
			})
			return
		}
		log.Warn().Int("len", len(data)).Msg("webrtc: ignored unknown binary message length")
		return
	}

	// Parse JSON control envelope
	pkt, payload, err := protocol.ParsePacket(data)
	if err != nil {
		log.Warn().Err(err).Msg("webrtc: failed to parse JSON data channel packet")
		return
	}

	switch pkt.Type {
	case protocol.TypeTrackpadDelta:
		if p, ok := payload.(*protocol.TrackpadDelta); ok {
			w.inputHandler.HandleTrackpadDelta(*p)
		}
	case protocol.TypeKeystroke:
		if p, ok := payload.(*protocol.Keystroke); ok {
			w.inputHandler.HandleKeystroke(*p)
		}
	case protocol.TypeSystemMacro:
		if p, ok := payload.(*protocol.SystemMacro); ok {
			w.inputHandler.HandleSystemMacro(*p)
		}
	}
}

