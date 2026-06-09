// Package notify displays desktop notifications mirrored from the Android
// client's NotificationListenerService.
package notify

import (
	"sync"
	"time"

	"github.com/gen2brain/beeep"
	"github.com/rs/zerolog/log"
)

// Display renders notifications on the host desktop using the beeep library.
type Display struct {
	mu         sync.Mutex
	lastNotify time.Time
}

var (
	instance *Display
	once     sync.Once
)

// GetDisplay returns a singleton instance of the notification Display.
func GetDisplay() *Display {
	once.Do(func() {
		instance = &Display{}
	})
	return instance
}

// Show renders a desktop notification with the given title and body.
// It enforces a rate limiter (maximum 5 notifications per second) to prevent spamming.
func (d *Display) Show(title, body string) error {
	d.mu.Lock()
	now := time.Now()
	// Rate limit: 200ms interval (max 5/sec)
	if now.Sub(d.lastNotify) < 200*time.Millisecond {
		d.mu.Unlock()
		log.Warn().Str("title", title).Msg("notify: rate-limited notification request dropped")
		return nil
	}
	d.lastNotify = now
	d.mu.Unlock()

	log.Info().Str("title", title).Msg("notify: spawning desktop toast")

	// Spawn in a separate goroutine to avoid blocking the WebSocket read pump
	go func() {
		// Use empty iconPath to fallback to standard system app icon
		if err := beeep.Notify(title, body, ""); err != nil {
			log.Error().Err(err).Msg("notify: failed to spawn OS desktop notification")
		}
	}()

	return nil
}

