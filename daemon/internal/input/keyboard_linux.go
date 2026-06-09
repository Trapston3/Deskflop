//go:build linux

// Package input — Linux keyboard control.
package input

import (
	"strings"

	"github.com/go-vgo/robotgo"
	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/macro"
	"github.com/deskflop/daemon/internal/protocol"
)

// HandleKeystroke processes a KEYSTROKE packet on Linux.
func (h *Handler) HandleKeystroke(p protocol.Keystroke) {
	log.Debug().
		Str("key", p.Key).
		Strs("modifiers", p.Modifiers).
		Msg("input: Linux keystroke received")

	if p.Key == "CUSTOM_STRING" {
		if len(p.Modifiers) > 0 && p.Modifiers[0] != "" {
			robotgo.TypeStr(p.Modifiers[0])
		}
		return
	}

	key := resolveKey(p.Key)
	mods := resolveModifiers(p.Modifiers)

	if len(mods) > 0 {
		robotgo.KeyTap(key, mods...)
	} else {
		robotgo.KeyTap(key)
	}

	log.Debug().
		Str("resolvedKey", key).
		Strs("resolvedMods", strings.Join(mods, "+")).
		Msg("input: Linux key tap executed")
}

// HandleSystemMacro processes a SYSTEM_MACRO packet on Linux.
func (h *Handler) HandleSystemMacro(p protocol.SystemMacro) {
	log.Info().Str("action", p.Action).Str("target", p.Target).Msg("input: Linux executing system macro")
	if err := macro.GetExecutor().Execute(p.Action, p.Target); err != nil {
		log.Error().Err(err).Msg("input: Linux macro execution failed")
	}
}
