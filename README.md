# Deskflop: Premium Remote Desktop & Media Streaming Ecosystem

Deskflop is a high-performance, premium remote desktop control and media streaming suite consisting of a lightweight Go Daemon (desktop host) and a stunning glassmorphic Jetpack Compose Android Client. The system coordinates input automation, file system exploration, high-frequency media streaming, and WebRTC peer-to-peer WAN networking.

---

## 🚀 Key Features

### 1. Zero-CGO pure Go Input Automation (Windows, Linux, macOS)
* **Windows Native Input Engine:** Uses `user32.dll` direct system calls (`SetCursorPos`, `mouse_event`, and `keybd_event`) to capture relative trackpad dragging, taps, double-taps, click events, and alphanumeric keystrokes. Completely eliminates complex GCC/CGO compiler setups on Windows environments.
* **Linux/macOS Fallback:** Automatically falls back to standard mouse/keyboard automation drivers via Go compile build tags.

### 2. Cryptographic Secure Pairing & Session Authorizations
* **Zero-Touch Local Pairing:** Generates a secure, cryptographically random 4-digit pairing PIN displayed in the host console.
* **Session Tokens:** Validates PIN hashes over SHA-256 and issues permanent session tokens stored securely on both platforms (Go Daemon home directory folder and Android DataStore preferences).
* **Automatic Auth Handshake:** Employs an instant pairing handshake when upgraded to WebSocket, bypassing the authentication screen seamlessly for previously paired devices.

### 3. File Explorer Space & Low-Latency HTTP Range Streaming
* **File System Explorer:** Full-fidelity file system directory explorer serving JSON metadata trees over port `:8766`.
* **Manual HTTP 206 Slicing:** Serves files and high-frequency streams with full manual byte-range request seeking (`Content-Range`), enabling ExoPlayer and media handlers on the phone to stream and seek through massive videos/music instantly.

### 4. Non-Blocking Command Macro Executor
* **Async macro bridge:** Dispatches desktop command macros (Sleep, Lock Workstation, Mute Volume, Play/Pause Media, App launchers for VS Code/Terminal) in separate goroutines using non-blocking execution models.

### 5. WebRTC P2P WAN Networking
* Includes Pion WebRTC signaling pipelines inside the WebSocket broker to negotiate Peer-to-Peer direct connections over Google STUN endpoints, ensuring remote trackpad/keystroke commands can cross network firewalls (WAN) smoothly.

---

## 🔒 Security Audit & Exploit Safeguards

To prevent potential remote hacks and exploits, the following security measures have been hard-hardened:

### 🛡️ Path Traversal Mitigation
* **Vulnerability:** Standard file explorers accepting `path` query parameters can be exploited via directory traversal hacks (e.g., `../../../../Windows/System32` or accessing other users' files).
* **Safeguard:** The HTTP directory and streaming handlers (`handleDir` and `handleStream`) strictly resolve all relative path parameters to absolute files (`filepath.Abs`) and verify that they reside within the host user's home directory (`os.UserHomeDir`). Any attempt to traverse out of the home folder instantly returns an HTTP `403 Forbidden` error.

### 🛡️ Command Injection Defense
* **Vulnerability:** Macro centers executing shell commands with client-provided strings are susceptible to Remote Code Execution (RCE) exploits.
* **Safeguard:** The command execution loop restricts targets and programs to strict static allowlists (e.g., `vscode` and `terminal` only, running hardcoded command parameters like `cmd.exe`). No client-controlled shell arguments are ever executed.

---

## 📺 Screen Mirroring Status (Work in Progress)

The network and UI layers for High-Fidelity 60Hz Screen Mirroring are fully integrated, with core screen capture loops actively being developed:

* **What's Working:**
  * **Ebiten Desktop Renderer:** Built a multi-threaded frame consumer engine in Go (`streamer.go`) that listens on TCP port `:8767`, validates dynamic headers (`"DFLP"` magic bytes), and draws RGBA frames to a hardware-accelerated canvas.
  * **Android Performance View:** Fully implemented Compose views featuring performance tuning sliders (FPS, bitrate limits) that dynamically adjust parameters.
  * **smart TCP client socket:** Configured low-latency, unbuffered socket pumps (`TCP_NODELAY`) on Android to streams procedural frame matrices.
* **What's In Progress:**
  * Native Android screen capture (`MediaProjection` API capture loops) and H.264/H.265 hardware media encoding pipelines are being actively designed. In the current iteration, a 60Hz procedural RGBA shifting gradient shifts dynamically to verify the integrity of the TCP network pipeline.

---

## 🛠️ Build and Run

### Running the Go Daemon
1. Navigate into the daemon folder:
   ```cmd
   cd daemon
   ```
2. Build the binary:
   ```cmd
   go build -o deskflop-daemon.exe main.go
   ```
3. Run the host server:
   ```cmd
   go run main.go
   ```

### Building the Android Client
1. Navigate into the Android folder:
   ```cmd
   cd android
   ```
2. Assemble the debug package:
   ```cmd
   ./gradlew assembleDebug
   ```
