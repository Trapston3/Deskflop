//go:build windows

// Package ble provides a Bluetooth Low Energy GATT server stub for Windows.
package ble

import (
	"context"

	"github.com/deskflop/daemon/internal/server"
	"github.com/rs/zerolog/log"
)

// Server stub for Windows environments.
type Server struct {
	handler server.InputHandler
}

// NewServer creates a stub BLE Server for Windows.
func NewServer(handler server.InputHandler) *Server {
	return &Server{
		handler: handler,
	}
}

// Start prints a warning log and drains on Windows since tinygo BLE server is unsupported on Windows.
func (s *Server) Start(ctx context.Context) error {
	log.Warn().Msg("ble: GATT server is not supported on Windows platforms (unsupported by tinygo.org/x/bluetooth) — BLE fallback channel disabled")
	<-ctx.Done()
	return ctx.Err()
}
