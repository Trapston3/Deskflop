package auth

import (
	"crypto/rand"
	"crypto/sha256"
	"encoding/hex"
	"fmt"
	"math/big"
	"os"
	"path/filepath"
	"strings"
	"sync"

	"github.com/rs/zerolog/log"
)

// PairManager coordinates zero-configuration pairing and session authentication tokens.
type PairManager struct {
	mu           sync.RWMutex
	pairingPIN   string
	pinHash      string
	sessionToken string
	tokenPath    string
}

var (
	instance *PairManager
	once     sync.Once
)

// GetPairManager returns the singleton pairing coordinator.
func GetPairManager() *PairManager {
	once.Do(func() {
		// Store configuration securely in AppData or home directory under a hidden folder
		home, _ := os.UserHomeDir()
		tokenDir := filepath.Join(home, ".deskflop")
		_ = os.MkdirAll(tokenDir, 0700)

		instance = &PairManager{
			tokenPath: filepath.Join(tokenDir, "auth_token"),
		}
		instance.initialize()
	})
	return instance
}

// initialize loads existing authorization tokens or boots pairing mode.
func (pm *PairManager) initialize() {
	pm.mu.Lock()
	defer pm.mu.Unlock()

	// Load existing persistent token if present
	if data, err := os.ReadFile(pm.tokenPath); err == nil {
		pm.sessionToken = strings.TrimSpace(string(data))
		log.Info().Msg("🔑 auth: loaded existing secure pairing configuration token")
		return
	}

	// Generating a cryptographically secure random 4-digit numeric PIN
	pinVal, err := rand.Int(rand.Reader, big.NewInt(10000))
	if err != nil {
		pm.pairingPIN = "4826" // Safe hardcoded fallback if entropy is low
	} else {
		pm.pairingPIN = fmt.Sprintf("%04d", pinVal.Int64())
	}

	// Calculate verification PIN hash (SHA-256)
	hasher := sha256.New()
	hasher.Write([]byte(pm.pairingPIN))
	pm.pinHash = hex.EncodeToString(hasher.Sum(nil))

	// Print beautiful terminal prompt to verify pairing explicitly
	fmt.Println("\n┌──────────────────────────────────────────────────────────┐")
	fmt.Printf("│  DESKFLOP SECURE PAIRING REQUIRED                        │\n")
	fmt.Printf("│  ENTER THE PIN DISPLAYED BELOW IN YOUR PHONE APP CARD:   │\n")
	fmt.Printf("│                                                          │\n")
	fmt.Printf("│                  [  %s  ]                             │\n", pm.pairingPIN)
	fmt.Printf("│                                                          │\n")
	fmt.Println("└──────────────────────────────────────────────────────────┘\n")
}

// GetPINHash returns the active pairing PIN SHA-256 hash.
func (pm *PairManager) GetPINHash() string {
	pm.mu.RLock()
	defer pm.mu.RUnlock()
	return pm.pinHash
}

// GetPIN returns the active pairing PIN.
func (pm *PairManager) GetPIN() string {
	pm.mu.RLock()
	defer pm.mu.RUnlock()
	return pm.pairingPIN
}

// GenerateSessionToken generates, persists, and returns a new session token.
func (pm *PairManager) GenerateSessionToken() (string, error) {
	pm.mu.Lock()
	defer pm.mu.Unlock()

	bytes := make([]byte, 32)
	if _, err := rand.Read(bytes); err != nil {
		return "", err
	}
	token := hex.EncodeToString(bytes)
	pm.sessionToken = token

	// Persist token safely with exclusive user read-write constraints (0600)
	if err := os.WriteFile(pm.tokenPath, []byte(token), 0600); err != nil {
		log.Error().Err(err).Msg("auth: failed to persist session token to disk")
		return "", err
	}

	log.Info().Msg("auth: new pairing session token persisted successfully")
	return token, nil
}

// VerifyToken checks if a client-provided token matches the active session token.
func (pm *PairManager) VerifyToken(token string) bool {
	pm.mu.RLock()
	defer pm.mu.RUnlock()
	if pm.sessionToken == "" || token == "" {
		return false
	}
	return pm.sessionToken == token
}

// HasToken returns true if the daemon has already been successfully paired.
func (pm *PairManager) HasToken() bool {
	pm.mu.RLock()
	defer pm.mu.RUnlock()
	return pm.sessionToken != ""
}
