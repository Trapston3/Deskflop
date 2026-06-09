// Package input dispatches decoded control packets to the host OS input
// subsystem using github.com/go-vgo/robotgo.
//
// This file contains shared structural and initialization code for the
// input subsystem. The actual OS-specific mouse and keyboard automation
// loops are isolated in separate files using build tags.
package input

import (
	"strings"

	"github.com/rs/zerolog/log"
)

// Handler implements [server.InputHandler] by translating control packets
// into native OS input events via robotgo.
type Handler struct {
	// sensitivity is a multiplier applied to trackpad deltas.
	// A value of 1.0 means 1:1 mapping; higher values accelerate the cursor.
	sensitivity float64
}

// NewHandler creates an input Handler with the given mouse sensitivity.
// A typical default is 1.5 for comfortable LAN control.
func NewHandler(sensitivity float64) *Handler {
	if sensitivity <= 0 {
		sensitivity = 1.0
	}
	return &Handler{sensitivity: sensitivity}
}

var keyMap = map[string]string{
	"ENTER":        "enter",
	"BACKSPACE":    "backspace",
	"TAB":          "tab",
	"ESCAPE":       "escape",
	"SPACE":        "space",
	"DELETE":       "delete",
	"HOME":         "home",
	"END":          "end",
	"PAGE_UP":      "pageup",
	"PAGE_DOWN":    "pagedown",
	"INSERT":       "insert",
	"UP":           "up",
	"DOWN":         "down",
	"LEFT":         "left",
	"RIGHT":        "right",
	"F1":           "f1",
	"F2":           "f2",
	"F3":           "f3",
	"F4":           "f4",
	"F5":           "f5",
	"F6":           "f6",
	"F7":           "f7",
	"F8":           "f8",
	"F9":           "f9",
	"F10":          "f10",
	"F11":          "f11",
	"F12":          "f12",
	"PRINT_SCREEN": "printscreen",
	"CAPS_LOCK":    "capslock",
	"NUM_LOCK":     "numlock",
	"SCROLL_LOCK":  "scrolllock",
}

var modMap = map[string]string{
	"CTRL":    "ctrl",
	"ALT":     "alt",
	"SHIFT":   "shift",
	"CMD":     "cmd",
	"COMMAND": "cmd",
	"META":    "cmd",
	"WIN":     "cmd",
	"SUPER":   "cmd",
}

func resolveKey(key string) string {
	if mapped, ok := keyMap[strings.ToUpper(key)]; ok {
		return mapped
	}
	return strings.ToLower(key)
}

func resolveModifiers(modifiers []string) []string {
	if len(modifiers) == 0 {
		return nil
	}

	resolved := make([]string, 0, len(modifiers))
	for _, mod := range modifiers {
		upper := strings.ToUpper(strings.TrimSpace(mod))
		if mapped, ok := modMap[upper]; ok {
			resolved = append(resolved, mapped)
		} else if upper != "" {
			log.Warn().Str("modifier", mod).Msg("input: unknown modifier skipped")
		}
	}
	return resolved
}
