//go:build windows

// Package input — Windows keyboard control.
package input

import (
	"strings"
	"syscall"

	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/macro"
	"github.com/deskflop/daemon/internal/protocol"
)

var (
	keybdEventProc = syscall.NewLazyDLL("user32.dll").NewProc("keybd_event")
)

var vkMap = map[string]byte{
	"enter":        0x0D, // VK_RETURN
	"backspace":    0x08, // VK_BACK
	"tab":          0x09, // VK_TAB
	"escape":       0x1B, // VK_ESCAPE
	"space":        0x20, // VK_SPACE
	"delete":       0x2E, // VK_DELETE
	"home":         0x24, // VK_HOME
	"end":          0x23, // VK_END
	"pageup":       0x21, // VK_PRIOR
	"pagedown":     0x22, // VK_NEXT
	"insert":       0x2D, // VK_INSERT
	"up":           0x26, // VK_UP
	"down":         0x28, // VK_DOWN
	"left":         0x25, // VK_LEFT
	"right":        0x27, // VK_RIGHT
	"f1":           0x70,
	"f2":           0x71,
	"f3":           0x72,
	"f4":           0x73,
	"f5":           0x74,
	"f6":           0x75,
	"f7":           0x76,
	"f8":           0x77,
	"f9":           0x78,
	"f10":          0x79,
	"f11":          0x7A,
	"f12":          0x7B,
	"ctrl":         0x11, // VK_CONTROL
	"alt":          0x12, // VK_MENU
	"shift":        0x10, // VK_SHIFT
	"cmd":          0x5B, // VK_LWIN
}

func tapKey(vk byte, shift bool) {
	if shift {
		keybdEventProc.Call(0x10, 0, 0, 0) // Shift Down
	}
	keybdEventProc.Call(uintptr(vk), 0, 0, 0) // Key Down
	keybdEventProc.Call(uintptr(vk), 0, 0x0002, 0) // Key Up (KEYEVENTF_KEYUP)
	if shift {
		keybdEventProc.Call(0x10, 0, 0x0002, 0) // Shift Up
	}
}

func charToVk(r rune) (byte, bool) {
	if r >= 'a' && r <= 'z' {
		return byte(r - 'a' + 0x41), false
	}
	if r >= 'A' && r <= 'Z' {
		return byte(r - 'A' + 0x41), true
	}
	if r >= '0' && r <= '9' {
		return byte(r - '0' + 0x30), false
	}
	switch r {
	case ' ':
		return 0x20, false
	case '.':
		return 0xBE, false
	case ':':
		return 0xBA, true
	case '-':
		return 0xBD, false
	case '_':
		return 0xBD, true
	case '/':
		return 0xBF, false
	case '\\':
		return 0xDC, false
	case '@':
		return 0x32, true
	case ',':
		return 0xBC, false
	case ';':
		return 0xBA, false
	case '=':
		return 0xBB, false
	case '+':
		return 0xBB, true
	case '*':
		return 0x38, true
	case '?':
		return 0xBF, true
	case '!':
		return 0x31, true
	case '\n':
		return 0x0D, false // Enter
	case '\t':
		return 0x09, false // Tab
	}
	return 0, false
}

func typeString(s string) {
	for _, r := range s {
		vk, shift := charToVk(r)
		if vk != 0 {
			tapKey(vk, shift)
		}
	}
}

func tapKeyWithModifiers(key string, mods []string) {
	// 1. Press modifiers down
	for _, mod := range mods {
		if vk, ok := vkMap[mod]; ok {
			keybdEventProc.Call(uintptr(vk), 0, 0, 0)
		}
	}

	// 2. Press and release main key
	var vk byte
	var ok bool
	if vk, ok = vkMap[key]; !ok {
		// Try to resolve as single character
		if len(key) == 1 {
			vk, _ = charToVk(rune(key[0]))
		}
	}
	if vk != 0 {
		keybdEventProc.Call(uintptr(vk), 0, 0, 0)
		keybdEventProc.Call(uintptr(vk), 0, 0x0002, 0)
	}

	// 3. Release modifiers (in reverse order)
	for i := len(mods) - 1; i >= 0; i-- {
		mod := mods[i]
		if vk, ok := vkMap[mod]; ok {
			keybdEventProc.Call(uintptr(vk), 0, 0x0002, 0)
		}
	}
}

// HandleKeystroke processes a KEYSTROKE packet on Windows.
func (h *Handler) HandleKeystroke(p protocol.Keystroke) {
	log.Debug().
		Str("key", p.Key).
		Strs("modifiers", p.Modifiers).
		Msg("input: Windows keystroke received")

	if p.Key == "CUSTOM_STRING" {
		if len(p.Modifiers) > 0 && p.Modifiers[0] != "" {
			typeString(p.Modifiers[0])
		}
		return
	}

	key := resolveKey(p.Key)
	mods := resolveModifiers(p.Modifiers)

	tapKeyWithModifiers(key, mods)

	log.Debug().
		Str("resolvedKey", key).
		Str("resolvedMods", strings.Join(mods, "+")).
		Msg("input: Windows key tap executed")
}

// HandleSystemMacro processes a SYSTEM_MACRO packet on Windows.
func (h *Handler) HandleSystemMacro(p protocol.SystemMacro) {
	log.Info().Str("action", p.Action).Str("target", p.Target).Msg("input: Windows executing system macro")
	if err := macro.GetExecutor().Execute(p.Action, p.Target); err != nil {
		log.Error().Err(err).Msg("input: Windows macro execution failed")
	}
}
