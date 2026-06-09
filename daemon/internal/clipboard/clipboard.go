// Package clipboard provides bi-directional clipboard synchronisation between
// the Android client and the host desktop.
package clipboard

import (
	"context"
	"crypto/md5"
	"encoding/hex"
	"encoding/json"
	"sync"
	"time"

	"github.com/atotto/clipboard"
	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/protocol"
)

// Monitor watches the system clipboard for changes and broadcasts new content
// to all connected clients via the provided broadcast callback.
type Monitor struct {
	mu       sync.Mutex
	lastHash string
}

var (
	instance *Monitor
	once     sync.Once
)

// GetMonitor returns a singleton instance of the clipboard Monitor.
func GetMonitor() *Monitor {
	once.Do(func() {
		instance = &Monitor{}
	})
	return instance
}

// WriteClipboard writes text safely to the OS system clipboard while updating the
// internal hash cache to completely prevent echoes.
func (m *Monitor) WriteClipboard(text string) error {
	m.mu.Lock()
	defer m.mu.Unlock()

	hash := m.getMD5Hash(text)
	m.lastHash = hash

	log.Debug().Str("hash", hash).Msg("clipboard: writing incoming remote text to system clipboard")
	return clipboard.WriteAll(text)
}

// Start begins polling the system clipboard for changes. When new content is
// detected it is wrapped in a ClipboardSync packet and sent to broadcast.
func (m *Monitor) Start(ctx context.Context, broadcast func([]byte)) {
	log.Info().Msg("clipboard: starting system clipboard monitor loop")

	ticker := time.NewTicker(500 * time.Millisecond)
	defer ticker.Stop()

	// Prime the hash with whatever is currently in the clipboard on boot
	if initialText, err := clipboard.ReadAll(); err == nil {
		m.mu.Lock()
		m.lastHash = m.getMD5Hash(initialText)
		m.mu.Unlock()
		log.Debug().Str("hash", m.lastHash).Msg("clipboard: monitor primed with existing content")
	}

	for {
		select {
		case <-ctx.Done():
			log.Info().Msg("clipboard: stopping monitor loop")
			return

		case <-ticker.C:
			currentText, err := clipboard.ReadAll()
			if err != nil {
				// Clipboard may contain a non-text format or be locked, ignore
				continue
			}

			if currentText == "" {
				continue
			}

			hash := m.getMD5Hash(currentText)

			m.mu.Lock()
			if hash != m.lastHash {
				m.lastHash = hash
				m.mu.Unlock()

				log.Info().Str("hash", hash).Msg("clipboard: local change detected, broadcasting sync packet")

				payloadBytes, err := json.Marshal(protocol.ClipboardSync{Text: currentText})
				if err != nil {
					log.Error().Err(err).Msg("clipboard: failed to marshal payload")
					continue
				}

				pkt := protocol.ControlPacket{
					Type:      protocol.TypeClipboardSync,
					Timestamp: time.Now().UnixNano() / int64(time.Millisecond),
					Payload:   payloadBytes,
				}

				pktBytes, err := json.Marshal(pkt)
				if err != nil {
					log.Error().Err(err).Msg("clipboard: failed to marshal control packet")
					continue
				}

				broadcast(pktBytes)
			} else {
				m.mu.Unlock()
			}
		}
	}
}

// getMD5Hash calculates the MD5 hash string of a given input text.
func (m *Monitor) getMD5Hash(text string) string {
	hasher := md5.New()
	hasher.Write([]byte(text))
	return hex.EncodeToString(hasher.Sum(nil))
}

