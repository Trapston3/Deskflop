//go:build !windows

package macro

import (
	"os/exec"
	"runtime"
)

// lockWorkstation natively suspends displays on Mac or triggers screenlock on Linux.
func lockWorkstation() error {
	if runtime.GOOS == "darwin" {
		return exec.Command("pmset", "displaysleepnow").Start()
	}
	return exec.Command("xdg-screensaver", "lock").Start()
}

// toggleMute controls sound volume and toggles mute state using osascript or amixer.
func toggleMute() error {
	if runtime.GOOS == "darwin" {
		return exec.Command("osascript", "-e", "set volume with output muted").Start()
	}
	return exec.Command("amixer", "-D", "pulse", "set", "Master", "1+", "toggle").Start()
}

// toggleMedia controls active music players via keycodes or playerctl.
func toggleMedia() error {
	if runtime.GOOS == "darwin" {
		return exec.Command("osascript", "-e", "tell application \"System Events\" to key code 16").Start()
	}
	return exec.Command("playerctl", "play-pause").Start()
}

// putToSleep triggers macOS sleep natively or systemctl suspend on Linux.
func putToSleep() error {
	if runtime.GOOS == "darwin" {
		return exec.Command("osascript", "-e", "tell application \"System Events\" to sleep").Start()
	}
	return exec.Command("systemctl", "suspend").Start()
}
