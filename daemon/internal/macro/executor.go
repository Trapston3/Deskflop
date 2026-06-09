// Package macro provides asynchronous execution of system-level macros
// triggered by SYSTEM_MACRO control packets from the Android client.
package macro

import (
	"fmt"
	"os/exec"
	"runtime"
	"sync"

	"github.com/rs/zerolog/log"
)

// Executor runs predefined system macros on the host machine.
type Executor struct {
	mu sync.Mutex
}

var (
	instance *Executor
	once     sync.Once
)

// GetExecutor returns a singleton instance of the macro Executor.
func GetExecutor() *Executor {
	once.Do(func() {
		instance = &Executor{}
	})
	return instance
}

// Execute runs the macro identified by action, passing target as an argument.
// It executes commands inside separate goroutines utilizing Command.Start()
// to satisfy the concurrency mandate and prevent blocking the WebSocket read pump.
func (e *Executor) Execute(action, target string) error {
	log.Info().Str("action", action).Str("target", target).Msg("macro: trigger requested")

	switch action {
	case "LAUNCH":
		go func() {
			var cmd *exec.Cmd
			if runtime.GOOS == "windows" {
				switch target {
				case "vscode":
					cmd = exec.Command("cmd", "/c", "start", "code")
				case "terminal":
					cmd = exec.Command("cmd", "/c", "start", "cmd.exe")
				default:
					log.Warn().Str("target", target).Msg("macro: unknown Windows launch target")
					return
				}
			} else if runtime.GOOS == "darwin" {
				switch target {
				case "vscode":
					cmd = exec.Command("open", "-a", "Visual Studio Code")
				case "terminal":
					cmd = exec.Command("open", "-a", "Terminal")
				default:
					log.Warn().Str("target", target).Msg("macro: unknown macOS launch target")
					return
				}
			} else { // Linux fallback
				switch target {
				case "vscode":
					cmd = exec.Command("code")
				case "terminal":
					cmd = exec.Command("x-terminal-emulator")
				default:
					log.Warn().Str("target", target).Msg("macro: unknown Linux launch target")
					return
				}
			}

			log.Debug().Str("cmd", cmd.String()).Msg("macro: launching process")
			if err := cmd.Start(); err != nil {
				log.Error().Err(err).Str("target", target).Msg("macro: failed to start process")
			}
		}()

	case "SYSTEM":
		go func() {
			switch target {
			case "lock":
				if err := lockWorkstation(); err != nil {
					log.Error().Err(err).Msg("macro: failed to lock workstation")
				}
			case "mute":
				if err := toggleMute(); err != nil {
					log.Error().Err(err).Msg("macro: failed to toggle mute")
				}
			case "media_play_pause":
				if err := toggleMedia(); err != nil {
					log.Error().Err(err).Msg("macro: failed to play/pause media")
				}
			case "sleep":
				if err := putToSleep(); err != nil {
					log.Error().Err(err).Msg("macro: failed to put host to sleep")
				}
			default:
				log.Warn().Str("target", target).Msg("macro: unknown system macro target")
			}
		}()

	default:
		return fmt.Errorf("macro: unrecognized action %q", action)
	}

	return nil
}

