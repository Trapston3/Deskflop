// Deskflop Daemon — headless desktop agent for the Deskflop remote control
// ecosystem.
//
// The daemon exposes a WebSocket control channel that accepts input packets
// (trackpad deltas, keystrokes) from the Android client and translates them
// into native OS events via robotgo.  It also serves lightweight HTTP
// endpoints for health checks and (in future phases) file browsing.
//
// Usage:
//
//	deskflop-daemon -port 8765 -sensitivity 1.5
//
// Flags:
//
//	-port          TCP port for the HTTP/WebSocket server (default 8765)
//	-sensitivity   Mouse sensitivity multiplier (default 1.5)
//
// The daemon prints all local IP addresses on startup so the user can enter
// the correct address in the Android client.  Graceful shutdown is triggered
// by SIGINT or SIGTERM.
package main

import (
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"net"
	"net/http"
	"os"
	"os/exec"
	"os/signal"
	"runtime"
	"syscall"
	"time"

	"github.com/rs/zerolog"
	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/auth"
	"github.com/deskflop/daemon/internal/ble"
	"github.com/deskflop/daemon/internal/clipboard"
	"github.com/deskflop/daemon/internal/discovery"
	"github.com/deskflop/daemon/internal/input"
	"github.com/deskflop/daemon/internal/mirror"
	"github.com/deskflop/daemon/internal/network"
	"github.com/deskflop/daemon/internal/protocol"
	"github.com/deskflop/daemon/internal/server"
)

// Build-time variables — set via ldflags in CI/CD.
var (
	version   = "0.1.0"
	buildDate = "dev"
)

func main() {
	// ── Parse command-line flags ─────────────────────────────────────────
	port := flag.Int("port", 8765, "TCP port for the HTTP/WebSocket server")
	sensitivity := flag.Float64("sensitivity", 1.5, "Mouse sensitivity multiplier (1.0 = raw)")
	flag.Parse()

	// ── Configure zerolog ───────────────────────────────────────────────
	// Use a pretty console writer for development; swap to JSON for
	// production by removing the ConsoleWriter wrapper.
	output := zerolog.ConsoleWriter{
		Out:        os.Stdout,
		TimeFormat: time.RFC3339,
	}
	log.Logger = zerolog.New(output).
		With().
		Timestamp().
		Str("service", "deskflop-daemon").
		Logger()

	zerolog.SetGlobalLevel(zerolog.DebugLevel)

	// ── Startup banner ──────────────────────────────────────────────────
	log.Info().
		Str("version", version).
		Str("build", buildDate).
		Int("port", *port).
		Float64("sensitivity", *sensitivity).
		Msg("🚀 Deskflop daemon starting")

	printLocalIPs()

	// ── Initialize secure PIN pairing coordinator ──────────────────────
	auth.GetPairManager()

	// ── Context with OS signal cancellation ─────────────────────────────
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()

	// ── Initialise the input handler and WebSocket hub ───────────────────
	handler := input.NewHandler(*sensitivity)
	hub := server.NewHub(handler)
	go hub.Run(ctx)

	// ── Initialize secure WebRTC WAN Manager ────────────────────────────
	mgr := network.GetWebRtcManager()
	mgr.Initialize(handler)
	mgr.OnSignaling = func(packetType string, sdp string, candidate string, sdpMid string, sdpMLineIndex int) {
		var payload []byte
		var err error

		if packetType == protocol.TypeWebRTCIceCandidate {
			sig := protocol.WebRTCSignaling{
				Candidate:     candidate,
				SdpMid:        sdpMid,
				SdpMLineIndex: sdpMLineIndex,
			}
			payload, err = json.Marshal(sig)
		} else if packetType == protocol.TypeWebRTCAnswer {
			sig := protocol.WebRTCSignaling{
				SDP: sdp,
			}
			payload, err = json.Marshal(sig)
		}

		if err != nil {
			log.Error().Err(err).Msg("main: failed to marshal WebRTC signaling payload")
			return
		}

		pkt := protocol.ControlPacket{
			Type:      packetType,
			Timestamp: time.Now().UnixNano() / int64(time.Millisecond),
			Payload:   payload,
		}
		pktBytes, err := json.Marshal(pkt)
		if err != nil {
			log.Error().Err(err).Msg("main: failed to marshal WebRTC signaling packet")
			return
		}
		hub.Broadcast(pktBytes)
	}

	// ── Start mDNS Discovery ────────────────────────────────────────────
	mdns := discovery.NewBroadcaster()
	go mdns.Start(ctx, *port)

	// ── Start BLE GATT Server ───────────────────────────────────────────
	bleServer := ble.NewServer(handler)
	go bleServer.Start(ctx)

	// ── Start dedicated HTTP Range File Server on Port 8766 ─────────────
	server.StartFileServer(ctx, 8766)

	// Auto-launch the Web Control Portal on port 8766 after a tiny delay
	go func() {
		time.Sleep(500 * time.Millisecond)
		openBrowser("http://localhost:8766")
	}()

	// ── Start Screen Mirroring TCP Streamer on Port 8767 ────────────
	mirrorStreamer := mirror.NewStreamer()
	go mirrorStreamer.Start(ctx, 8767)

	// ── Start Clipboard Monitor ───────────────
	clipMonitor := clipboard.GetMonitor()
	go clipMonitor.Start(ctx, hub.Broadcast)

	// ── Set up HTTP routes ──────────────────────────────────────────────
	mux := http.NewServeMux()

	// WebSocket control channel — the primary communication path.
	mux.HandleFunc("GET /ws/control", server.HandleWebSocket(hub))

	// Health check — used by the Android client before WS upgrade.
	mux.HandleFunc("GET /health", server.HandleHealth())

	// File server stub — returns 501 until Phase 3.
	mux.HandleFunc("GET /files/", server.HandleFileRequest())

	// ── Start the HTTP server ───────────────────────────────────────────
	addr := fmt.Sprintf("0.0.0.0:%d", *port)
	srv := &http.Server{
		Addr:              addr,
		Handler:           mux,
		ReadHeaderTimeout: 10 * time.Second,
		IdleTimeout:       120 * time.Second,
	}

	// Run the server in a goroutine so we can block on shutdown signals.
	errCh := make(chan error, 1)
	go func() {
		log.Info().Str("addr", addr).Msg("http: server listening")
		if err := srv.ListenAndServe(); err != nil && err != http.ErrServerClosed {
			errCh <- fmt.Errorf("http: listen failed: %w", err)
		}
	}()

	// ── Wait for shutdown signal or fatal error ─────────────────────────
	select {
	case <-ctx.Done():
		log.Info().Msg("⏹  shutdown signal received — draining connections")
	case err := <-errCh:
		log.Fatal().Err(err).Msg("http: fatal server error")
	}

	// ── Graceful shutdown with timeout ──────────────────────────────────
	shutdownCtx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	if err := srv.Shutdown(shutdownCtx); err != nil {
		log.Error().Err(err).Msg("http: shutdown error")
	} else {
		log.Info().Msg("✅ daemon shut down gracefully")
	}
}

// printLocalIPs logs all non-loopback IPv4 addresses so the user knows what
// to type into the Android client's manual connection screen.
func printLocalIPs() {
	ifaces, err := net.Interfaces()
	if err != nil {
		log.Warn().Err(err).Msg("net: failed to enumerate interfaces")
		return
	}

	for _, iface := range ifaces {
		// Skip down, loopback, and point-to-point interfaces.
		if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 {
			continue
		}

		addrs, err := iface.Addrs()
		if err != nil {
			log.Warn().Err(err).Str("iface", iface.Name).Msg("net: failed to get addresses")
			continue
		}

		for _, addr := range addrs {
			var ip net.IP
			switch v := addr.(type) {
			case *net.IPNet:
				ip = v.IP
			case *net.IPAddr:
				ip = v.IP
			}

			// Only show IPv4 addresses — easier for manual entry.
			if ip == nil || ip.To4() == nil {
				continue
			}

			log.Info().
				Str("iface", iface.Name).
				Str("ip", ip.String()).
				Msg("📡 reachable at this address")
		}
	}
}

// openBrowser launches the user's default system browser to the specified URL.
func openBrowser(url string) {
	var cmd *exec.Cmd
	switch runtime.GOOS {
	case "windows":
		cmd = exec.Command("cmd", "/c", "start", url)
	case "darwin":
		cmd = exec.Command("open", url)
	default: // "linux", "freebsd", "openbsd", "netbsd"
		cmd = exec.Command("xdg-open", url)
	}
	if err := cmd.Start(); err != nil {
		log.Error().Err(err).Str("url", url).Msg("failed to auto-launch default browser")
	} else {
		log.Info().Str("url", url).Msg("browser auto-launched successfully")
	}
}
