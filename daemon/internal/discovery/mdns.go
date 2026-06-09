// Package discovery provides mDNS/DNS-SD service broadcasting so that
// Android clients on the same LAN can automatically find the daemon without
// manual IP entry.
package discovery

import (
	"context"
	"fmt"
	"os"

	"github.com/libp2p/zeroconf/v2"
	"github.com/rs/zerolog/log"
)

// Broadcaster advertises the Deskflop daemon on the local network via mDNS.
type Broadcaster struct {
}

// NewBroadcaster creates a new mDNS Broadcaster.
func NewBroadcaster() *Broadcaster {
	return &Broadcaster{}
}

// Start begins advertising the daemon on the local network.
// The advertisement is torn down when ctx is cancelled.
func (b *Broadcaster) Start(ctx context.Context, port int) error {
	hostname, err := os.Hostname()
	if err != nil {
		hostname = "DeskflopDaemon"
	}
	instanceName := fmt.Sprintf("deskflop-%s", hostname)

	log.Info().
		Str("instance", instanceName).
		Int("port", port).
		Msg("discovery: starting mDNS broadcaster")

	server, err := zeroconf.Register(
		instanceName,
		"_deskflop._tcp",
		"local.",
		port,
		[]string{"v=0.1.0", "os=windows"},
		nil,
	)
	if err != nil {
		return fmt.Errorf("discovery: failed to register mDNS service: %w", err)
	}
	defer server.Shutdown()

	<-ctx.Done()
	log.Info().Msg("discovery: shutting down mDNS broadcaster")
	return ctx.Err()
}
