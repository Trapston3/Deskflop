//go:build windows || linux || darwin

// Package mirror provides a dedicated high-throughput TCP streaming server
// on port 8767 for low-latency visual desktop screen mirroring.
package mirror

import (
	"context"
	"encoding/binary"
	"fmt"
	"io"
	"net"
	"sync"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/rs/zerolog/log"
)

// Game implements the ebiten.Game interface to paint the frame buffer.
type Game struct {
	streamer *Streamer
}

// Update handles logical state updates (no-op for pure painting).
func (g *Game) Update() error {
	return nil
}

// Draw copies the volatile pixel buffer onto the screen texture.
func (g *Game) Draw(screen *ebiten.Image) {
	g.streamer.pixelMu.RLock()
	defer g.streamer.pixelMu.RUnlock()
	screen.WritePixels(g.streamer.pixelBuffer)
}

// Layout defines the logical dimension scale of the painting canvas.
func (g *Game) Layout(outsideWidth, outsideHeight int) (screenWidth, screenHeight int) {
	return 320, 480
}

// Streamer manages dedicated screen mirroring TCP sockets, decodes incoming
// procedural RGBA frame packages, and draws them dynamically on a native window.
type Streamer struct {
	mu          sync.Mutex
	listener    net.Listener
	activeConn  net.Conn
	pixelBuffer []byte
	pixelMu     sync.RWMutex
	windowOpen  bool
}

// NewStreamer creates a new Screen Mirroring Streamer with a default dark canvas.
func NewStreamer() *Streamer {
	buf := make([]byte, 320*480*4)
	// Initialize with premium dark surface color (R=13, G=17, B=23, A=255)
	for i := 0; i < len(buf); i += 4 {
		buf[i] = 13
		buf[i+1] = 17
		buf[i+2] = 23
		buf[i+3] = 255
	}
	return &Streamer{
		pixelBuffer: buf,
	}
}

// Start boots up the dedicated high-performance TCP server on port 8767
// running asynchronously within its own goroutine.
func (s *Streamer) Start(ctx context.Context, port int) error {
	addr := fmt.Sprintf(":%d", port)
	l, err := net.Listen("tcp", addr)
	if err != nil {
		log.Error().Err(err).Int("port", port).Msg("mirror: failed to bind TCP streamer socket")
		return err
	}

	s.mu.Lock()
	s.listener = l
	s.mu.Unlock()

	log.Info().Str("addr", addr).Msg("mirror: dedicated screen stream server listening")

	// Spawn separate connection accept loop goroutine
	go s.acceptLoop(ctx)

	// Graceful shutdown loop
	<-ctx.Done()
	log.Info().Msg("mirror: dedicated screen stream server shutting down")
	s.mu.Lock()
	if s.listener != nil {
		s.listener.Close()
	}
	if s.activeConn != nil {
		s.activeConn.Close()
	}
	s.mu.Unlock()

	return ctx.Err()
}

func (s *Streamer) acceptLoop(ctx context.Context) {
	for {
		conn, err := s.listener.Accept()
		if err != nil {
			select {
			case <-ctx.Done():
				// Closed during server shutdown — normal routine exit
				return
			default:
				log.Error().Err(err).Msg("mirror: socket accept failed")
				continue
			}
		}

		s.mu.Lock()
		// Disconnect existing streaming session to enforce single-client limits
		if s.activeConn != nil {
			log.Info().Str("remote", s.activeConn.RemoteAddr().String()).Msg("mirror: closing active capture session to accept new connection")
			s.activeConn.Close()
		}
		s.activeConn = conn

		// Open the drawing canvas window dynamically on the first connection
		if !s.windowOpen {
			s.windowOpen = true
			go s.startWindow()
		}
		s.mu.Unlock()

		log.Info().Str("remote", conn.RemoteAddr().String()).Msg("mirror: client casting session connected")
		go s.handleCastingSession(ctx, conn)
	}
}

// handleCastingSession processes the active streaming session, consuming frame packets.
func (s *Streamer) handleCastingSession(ctx context.Context, conn net.Conn) {
	defer func() {
		conn.Close()
		s.mu.Lock()
		if s.activeConn == conn {
			s.activeConn = nil
		}
		s.mu.Unlock()
		log.Info().Str("remote", conn.RemoteAddr().String()).Msg("mirror: casting session drained and closed")
	}()

	header := make([]byte, 12)

	for {
		select {
		case <-ctx.Done():
			return
		default:
			// Read the 12-byte packet header: [Magic 4B | Counter 4B | Size 4B]
			_, err := io.ReadFull(conn, header)
			if err != nil {
				log.Warn().Err(err).Msg("mirror: failed to read frame header — client disconnected")
				return
			}

			magic := binary.BigEndian.Uint32(header[0:4])
			frameCounter := binary.BigEndian.Uint32(header[4:8])
			payloadSize := binary.BigEndian.Uint32(header[8:12])

			// Validate header bounds and magic signature "DFLP" (0x44464C50)
			if magic != 0x44464C50 {
				log.Error().Uint32("magic", magic).Msg("mirror: invalid magic signature in frame header")
				return
			}

			expectedSize := uint32(320 * 480 * 4)
			if payloadSize != expectedSize {
				log.Error().Uint32("payloadSize", payloadSize).Uint32("expected", expectedSize).Msg("mirror: payload size mismatch")
				return
			}

			// Read raw pixel byte buffer matrix
			payloadBuf := make([]byte, payloadSize)
			_, err = io.ReadFull(conn, payloadBuf)
			if err != nil {
				log.Error().Err(err).Msg("mirror: failed to read pixel payload")
				return
			}

			// Lock volatile memory and copy frame pixels
			s.pixelMu.Lock()
			copy(s.pixelBuffer, payloadBuf)
			s.pixelMu.Unlock()

			if frameCounter%60 == 0 {
				log.Debug().Uint32("frame", frameCounter).Msg("mirror: successfully swallowed 60-frame cycle")
			}
		}
	}
}

// startWindow sets up and launches the Ebiten graphics canvas loop.
func (s *Streamer) startWindow() {
	ebiten.SetWindowSize(320, 480)
	ebiten.SetWindowTitle("Deskflop Screen Mirror")
	ebiten.SetWindowResizingMode(ebiten.WindowResizingModeEnabled)

	game := &Game{streamer: s}
	log.Info().Msg("ebiten: launching desktop painting canvas window loop")
	if err := ebiten.RunGame(game); err != nil {
		log.Error().Err(err).Msg("ebiten: window game loop encountered failure")
	}
}
