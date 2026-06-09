//go:build windows

// Package input — Windows mouse control.
package input

import (
	"syscall"
	"unsafe"

	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/protocol"
)

var (
	user32           = syscall.NewLazyDLL("user32.dll")
	getCursorPosProc = user32.NewProc("GetCursorPos")
	setCursorPosProc = user32.NewProc("SetCursorPos")
	mouseEventProc   = user32.NewProc("mouse_event")
)

const (
	MOUSEEVENTF_LEFTDOWN   = 0x0002
	MOUSEEVENTF_LEFTUP     = 0x0004
	MOUSEEVENTF_RIGHTDOWN  = 0x0008
	MOUSEEVENTF_RIGHTUP    = 0x0010
)

type Point struct {
	X, Y int32
}

func getCursorPos() (int, int) {
	var pt Point
	getCursorPosProc.Call(uintptr(unsafe.Pointer(&pt)))
	return int(pt.X), int(pt.Y)
}

func setCursorPos(x, y int) {
	setCursorPosProc.Call(uintptr(x), uintptr(y))
}

func mouseClick(event uint32) {
	mouseEventProc.Call(uintptr(event), 0, 0, 0, 0)
}

// HandleTrackpadDelta processes a TRACKPAD_DELTA packet on Windows by moving the Windows
// cursor by the given delta (scaled by sensitivity) and optionally generating
// a click event.
func (h *Handler) HandleTrackpadDelta(p protocol.TrackpadDelta) {
	curX, curY := getCursorPos()

	newX := curX + int(p.DX*h.sensitivity)
	newY := curY + int(p.DY*h.sensitivity)

	setCursorPos(newX, newY)

	log.Debug().
		Float64("dx", p.DX).
		Float64("dy", p.DY).
		Int("newX", newX).
		Int("newY", newY).
		Str("click", p.ClickType).
		Msg("input: Windows trackpad delta applied")

	switch p.ClickType {
	case protocol.ClickLeft:
		mouseClick(MOUSEEVENTF_LEFTDOWN | MOUSEEVENTF_LEFTUP)
	case protocol.ClickRight:
		mouseClick(MOUSEEVENTF_RIGHTDOWN | MOUSEEVENTF_RIGHTUP)
	case protocol.ClickDouble:
		mouseClick(MOUSEEVENTF_LEFTDOWN | MOUSEEVENTF_LEFTUP)
		mouseClick(MOUSEEVENTF_LEFTDOWN | MOUSEEVENTF_LEFTUP)
	case protocol.ClickNone, "":
		// No click
	default:
		log.Warn().Str("clickType", p.ClickType).Msg("input: unknown Windows click type")
	}
}
