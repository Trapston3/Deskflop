//go:build darwin

// Package input — macOS mouse control.
package input

import (
	"github.com/go-vgo/robotgo"
	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/protocol"
)

// HandleTrackpadDelta processes a TRACKPAD_DELTA packet on macOS by moving the macOS
// cursor by the given delta (scaled by sensitivity) and optionally generating
// a click event.
func (h *Handler) HandleTrackpadDelta(p protocol.TrackpadDelta) {
	curX, curY := robotgo.Location()

	newX := curX + int(p.DX*h.sensitivity)
	newY := curY + int(p.DY*h.sensitivity)

	robotgo.Move(newX, newY)

	log.Debug().
		Float64("dx", p.DX).
		Float64("dy", p.DY).
		Int("newX", newX).
		Int("newY", newY).
		Str("click", p.ClickType).
		Msg("input: macOS trackpad delta applied")

	switch p.ClickType {
	case protocol.ClickLeft:
		robotgo.Click("left")
	case protocol.ClickRight:
		robotgo.Click("right")
	case protocol.ClickDouble:
		robotgo.Click("left", true)
	case protocol.ClickNone, "":
		// No click
	default:
		log.Warn().Str("clickType", p.ClickType).Msg("input: unknown macOS click type")
	}
}
