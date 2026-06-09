//go:build !windows

// Package ble provides a Bluetooth Low Energy GATT server for unbuffered
// trackpad fallback when the local network connection fails.
package ble

import (
	"context"
	"encoding/binary"
	"math"

	"github.com/deskflop/daemon/internal/protocol"
	"github.com/deskflop/daemon/internal/server"
	"github.com/rs/zerolog/log"
	"tinygo.org/x/bluetooth"
)

// Server implements a BLE GATT server for the Deskflop daemon.
type Server struct {
	adapter *bluetooth.Adapter
	handler server.InputHandler
}

// NewServer creates a new BLE Server.
func NewServer(handler server.InputHandler) *Server {
	return &Server{
		adapter: bluetooth.DefaultAdapter,
		handler: handler,
	}
}

// Start enables the BLE adapter, configures the GATT service, and starts advertising.
func (s *Server) Start(ctx context.Context) error {
	err := s.adapter.Enable()
	if err != nil {
		log.Warn().Err(err).Msg("ble: failed to enable bluetooth adapter")
		return err
	}

	// Deskflop Service UUID
	serviceUUID, _ := bluetooth.ParseUUID("d35f0001-1234-5678-1234-56789abcdef0")
	// Trackpad Input Characteristic UUID
	trackpadUUID, _ := bluetooth.ParseUUID("d35f0002-1234-5678-1234-56789abcdef0")

	err = s.adapter.AddService(&bluetooth.Service{
		UUID: serviceUUID,
		Characteristics: []bluetooth.CharacteristicConfig{
			{
				UUID:  trackpadUUID,
				Flags: bluetooth.CharacteristicWriteWithoutResponse | bluetooth.CharacteristicWrite,
				WriteEvent: func(client bluetooth.Connection, offset int, value []byte) {
					s.handleTrackpadPayload(value)
				},
			},
		},
	})
	if err != nil {
		log.Error().Err(err).Msg("ble: failed to add GATT service")
		return err
	}

	adv := s.adapter.DefaultAdvertisement()
	err = adv.Configure(bluetooth.AdvertisementOptions{
		LocalName:    "Deskflop",
		ServiceUUIDs: []bluetooth.UUID{serviceUUID},
	})
	if err != nil {
		log.Error().Err(err).Msg("ble: failed to configure advertisement")
		return err
	}

	err = adv.Start()
	if err != nil {
		log.Error().Err(err).Msg("ble: failed to start advertisement")
		return err
	}

	log.Info().Msg("ble: GATT server listening for trackpad input")

	// Block until context is done
	<-ctx.Done()
	log.Info().Msg("ble: shutting down GATT server")
	adv.Stop()
	return ctx.Err()
}

// handleTrackpadPayload parses the 10-byte binary payload and delegates it to the InputHandler.
// Payload format: [1 byte Type | 4 bytes dX float32 | 4 bytes dY float32 | 1 byte clickType]
// Note: We use float32 here to save bytes over BLE, converting to float64 for the handler.
func (s *Server) handleTrackpadPayload(data []byte) {
	if len(data) != 10 {
		log.Debug().Int("len", len(data)).Msg("ble: ignored invalid trackpad payload length")
		return
	}

	// data[0] is PacketType, expected to be 1 for TRACKPAD_DELTA
	if data[0] != 1 {
		return
	}

	dxBits := binary.LittleEndian.Uint32(data[1:5])
	dyBits := binary.LittleEndian.Uint32(data[5:9])
	dx := math.Float32frombits(dxBits)
	dy := math.Float32frombits(dyBits)

	clickTypeByte := data[9]
	var clickType string
	switch clickTypeByte {
	case 1:
		clickType = "LEFT"
	case 2:
		clickType = "RIGHT"
	case 3:
		clickType = "DOUBLE"
	default:
		clickType = "NONE"
	}

	s.handler.HandleTrackpadDelta(protocol.TrackpadDelta{
		DX:        float64(dx),
		DY:        float64(dy),
		ClickType: clickType,
	})
}
