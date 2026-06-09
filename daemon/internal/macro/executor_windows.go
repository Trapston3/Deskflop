//go:build windows

package macro

import (
	"os/exec"
)

// lockWorkstation natively locks Windows using rundll32.
func lockWorkstation() error {
	return exec.Command("rundll32.exe", "user32.dll,LockWorkStation").Start()
}

// toggleMute runs PowerShell Wscript shell script key commands to toggle mute status.
func toggleMute() error {
	return exec.Command("powershell", "-Command", "(New-Object -ComObject Wscript.Shell).SendKeys([char]173)").Start()
}

// toggleMedia sends standard virtual key code play/pause key commands via PowerShell.
func toggleMedia() error {
	return exec.Command("powershell", "-Command", "(New-Object -ComObject Wscript.Shell).SendKeys([char]179)").Start()
}

// putToSleep triggers Windows standby natively using powrprof dll.
func putToSleep() error {
	return exec.Command("rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0").Start()
}
