// Package server provides HTTP and WebSocket handlers for the Deskflop daemon.
//
// This file contains the lightweight HTTP endpoints (health check, file stub)
// that run alongside the WebSocket control channel, and starts the dedicated
// file server on port 8766.
package server

import (
	"context"
	"embed"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"time"

	"github.com/rs/zerolog/log"

	"github.com/deskflop/daemon/internal/auth"
)

//go:embed assets/*
var assetsFS embed.FS

// ─── Health Check ────────────────────────────────────────────────────────────

// healthResponse is the JSON body returned by the /health endpoint.
type healthResponse struct {
	Status  string `json:"status"`
	Version string `json:"version"`
	Phase   int    `json:"phase"`
}

// HandleHealth returns an [http.HandlerFunc] that responds with a JSON health
// status. This endpoint is used by the Android client to verify connectivity
// before upgrading to WebSocket.
func HandleHealth() http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		log.Debug().
			Str("remote", r.RemoteAddr).
			Msg("http: health check")

		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusOK)

		resp := healthResponse{
			Status:  "ok",
			Version: "0.1.0",
			Phase:   3,
		}
		if err := json.NewEncoder(w).Encode(resp); err != nil {
			log.Error().Err(err).Msg("http: failed to encode health response")
		}
	}
}

// HandleFileRequest returns an [http.HandlerFunc] that responds with
// 501 Not Implemented. Kept for legacy routes on the main port.
func HandleFileRequest() http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		log.Warn().
			Str("path", r.URL.Path).
			Str("remote", r.RemoteAddr).
			Msg("http: legacy file route requested")

		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusNotImplemented)

		resp := map[string]string{
			"error": "Please use port 8766 for file operations",
		}
		_ = json.NewEncoder(w).Encode(resp)
	}
}

// ─── Phase 3 File Explorer & Streaming Server (Port 8766) ─────────────────────

// DirItem represents a file or folder listing entry with metadata.
type DirItem struct {
	Name        string `json:"name"`
	Path        string `json:"path"`
	IsDir       bool   `json:"is_dir"`
	SizeBytes   int64  `json:"size_bytes"`
	ModTimeUnix int64  `json:"mod_time_unix"`
	Extension   string `json:"extension"`
}

// StartFileServer boots up the dedicated range-based file server on port 8766.
func StartFileServer(ctx context.Context, port int) {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /api/dir", handleDir)
	mux.HandleFunc("GET /api/stream", handleStream)
	mux.HandleFunc("GET /api/info", handleInfo)

	// Serve embedded static assets for Web Control Portal
	mux.HandleFunc("GET /", func(w http.ResponseWriter, r *http.Request) {
		path := r.URL.Path
		if path == "/" || path == "/index.html" {
			data, err := assetsFS.ReadFile("assets/index.html")
			if err != nil {
				http.Error(w, "Not Found", http.StatusNotFound)
				return
			}
			w.Header().Set("Content-Type", "text/html; charset=utf-8")
			w.WriteHeader(http.StatusOK)
			_, _ = w.Write(data)
			return
		}
		if path == "/qrcode.min.js" {
			data, err := assetsFS.ReadFile("assets/qrcode.min.js")
			if err != nil {
				http.Error(w, "Not Found", http.StatusNotFound)
				return
			}
			w.Header().Set("Content-Type", "application/javascript")
			w.WriteHeader(http.StatusOK)
			_, _ = w.Write(data)
			return
		}
		http.Error(w, "Not Found", http.StatusNotFound)
	})

	addr := fmt.Sprintf(":%d", port)
	srv := &http.Server{
		Addr:              addr,
		Handler:           mux,
		ReadHeaderTimeout: 10 * time.Second,
		IdleTimeout:       120 * time.Second,
	}

	go func() {
		log.Info().Str("addr", addr).Msg("http: dedicated file server listening")
		if err := srv.ListenAndServe(); err != nil && err != http.ErrServerClosed {
			log.Error().Err(err).Msg("http: file server error")
		}
	}()

	go func() {
		<-ctx.Done()
		log.Info().Msg("http: dedicated file server shutting down")
		shutdownCtx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		defer cancel()
		if err := srv.Shutdown(shutdownCtx); err != nil {
			log.Error().Err(err).Msg("http: file server shutdown error")
		}
	}()
}

type infoResponse struct {
	IPs  []string `json:"ips"`
	Port int      `json:"port"`
	PIN  string   `json:"pin"`
}

func handleInfo(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Access-Control-Allow-Origin", "*")
	w.Header().Set("Access-Control-Allow-Methods", "GET, OPTIONS")
	w.Header().Set("Access-Control-Allow-Headers", "*")
	if r.Method == http.MethodOptions {
		w.WriteHeader(http.StatusOK)
		return
	}

	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(http.StatusOK)

	pm := auth.GetPairManager()
	resp := infoResponse{
		IPs:  getLocalIPv4s(),
		Port: 8765, // primary WS control channel port
		PIN:  pm.GetPIN(),
	}
	_ = json.NewEncoder(w).Encode(resp)
}

func getLocalIPv4s() []string {
	var ips []string
	ifaces, err := net.Interfaces()
	if err != nil {
		return []string{"127.0.0.1"}
	}
	for _, iface := range ifaces {
		if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, err := iface.Addrs()
		if err != nil {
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
			if ip != nil && ip.To4() != nil {
				ips = append(ips, ip.String())
			}
		}
	}
	if len(ips) == 0 {
		return []string{"127.0.0.1"}
	}
	return ips
}

// handleDir serves a directory listing JSON response.
func handleDir(w http.ResponseWriter, r *http.Request) {
	// Enable CORS
	w.Header().Set("Access-Control-Allow-Origin", "*")
	w.Header().Set("Access-Control-Allow-Methods", "GET, OPTIONS")
	w.Header().Set("Access-Control-Allow-Headers", "*")
	if r.Method == http.MethodOptions {
		w.WriteHeader(http.StatusOK)
		return
	}

	pathParam := r.URL.Query().Get("path")
	home, err := os.UserHomeDir()
	if err != nil {
		log.Error().Err(err).Msg("http: failed to get home dir")
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusForbidden)
		_, _ = w.Write([]byte(`{"error": "Forbidden", "message": "Unable to determine home directory"}`))
		return
	}

	var targetDir string
	if pathParam == "" {
		targetDir = home
	} else {
		targetDir = filepath.Clean(pathParam)
	}

	// Security: Prevent path traversal outside the user's home directory
	absDir, err := filepath.Abs(targetDir)
	if err != nil {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusBadRequest)
		_, _ = w.Write([]byte(`{"error": "Bad Request", "message": "Invalid path"}`))
		return
	}
	absHome, err := filepath.Abs(home)
	if err != nil {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusInternalServerError)
		_, _ = w.Write([]byte(`{"error": "Internal Server Error", "message": "Failed to resolve home path"}`))
		return
	}

	homeWithSeparator := absHome
	if !strings.HasSuffix(homeWithSeparator, string(filepath.Separator)) {
		homeWithSeparator += string(filepath.Separator)
	}

	if absDir != absHome && !strings.HasPrefix(absDir, homeWithSeparator) {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusForbidden)
		_, _ = w.Write([]byte(`{"error": "Forbidden", "message": "Access denied: path is outside the home directory"}`))
		return
	}

	entries, err := os.ReadDir(absDir)
	if err != nil {
		w.Header().Set("Content-Type", "application/json")
		if os.IsNotExist(err) {
			w.WriteHeader(http.StatusNotFound)
			_ = json.NewEncoder(w).Encode(map[string]string{
				"error":   "Not Found",
				"message": fmt.Sprintf("Directory does not exist: %s", absDir),
			})
		} else {
			w.WriteHeader(http.StatusForbidden)
			_ = json.NewEncoder(w).Encode(map[string]string{
				"error":   "Forbidden",
				"message": fmt.Sprintf("Failed to read directory: %s", err.Error()),
			})
		}
		return
	}

	items := make([]DirItem, 0, len(entries))
	for _, entry := range entries {
		info, err := entry.Info()
		var size int64
		var modTime int64
		if err == nil {
			size = info.Size()
			modTime = info.ModTime().Unix()
		}

		name := entry.Name()
		ext := filepath.Ext(name)
		if len(ext) > 0 && ext[0] == '.' {
			ext = ext[1:]
		}

		items = append(items, DirItem{
			Name:        name,
			Path:        filepath.Join(absDir, name),
			IsDir:       entry.IsDir(),
			SizeBytes:   size,
			ModTimeUnix: modTime,
			Extension:   ext,
		})
	}

	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(http.StatusOK)
	if err := json.NewEncoder(w).Encode(items); err != nil {
		log.Error().Err(err).Msg("http: failed to encode directory listing")
	}
}

// handleStream serves file streams supporting HTTP 206 manual byte-range slicing.
func handleStream(w http.ResponseWriter, r *http.Request) {
	// Enable CORS
	w.Header().Set("Access-Control-Allow-Origin", "*")
	w.Header().Set("Access-Control-Allow-Methods", "GET, OPTIONS")
	w.Header().Set("Access-Control-Allow-Headers", "*")
	if r.Method == http.MethodOptions {
		w.WriteHeader(http.StatusOK)
		return
	}

	filePath := r.URL.Query().Get("path")
	if filePath == "" {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusBadRequest)
		_, _ = w.Write([]byte(`{"error": "Bad Request", "message": "Missing path parameter"}`))
		return
	}

	filePath = filepath.Clean(filePath)
	absFile, err := filepath.Abs(filePath)
	if err != nil {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusBadRequest)
		_, _ = w.Write([]byte(`{"error": "Bad Request", "message": "Invalid path"}`))
		return
	}

	home, err := os.UserHomeDir()
	if err != nil {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusInternalServerError)
		_, _ = w.Write([]byte(`{"error": "Internal Server Error", "message": "Failed to resolve home path"}`))
		return
	}
	absHome, err := filepath.Abs(home)
	if err != nil {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusInternalServerError)
		_, _ = w.Write([]byte(`{"error": "Internal Server Error", "message": "Failed to resolve home path"}`))
		return
	}

	homeWithSeparator := absHome
	if !strings.HasSuffix(homeWithSeparator, string(filepath.Separator)) {
		homeWithSeparator += string(filepath.Separator)
	}

	if absFile != absHome && !strings.HasPrefix(absFile, homeWithSeparator) {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusForbidden)
		_, _ = w.Write([]byte(`{"error": "Forbidden", "message": "Access denied: file is outside the home directory"}`))
		return
	}

	file, err := os.Open(absFile)
	if err != nil {
		w.Header().Set("Content-Type", "application/json")
		if os.IsNotExist(err) {
			w.WriteHeader(http.StatusNotFound)
			_ = json.NewEncoder(w).Encode(map[string]string{
				"error":   "Not Found",
				"message": "File not found",
			})
		} else {
			w.WriteHeader(http.StatusForbidden)
			_ = json.NewEncoder(w).Encode(map[string]string{
				"error":   "Forbidden",
				"message": "Permission denied",
			})
		}
		return
	}
	defer file.Close()

	stat, err := file.Stat()
	if err != nil {
		http.Error(w, `{"error": "Internal Server Error", "message": "Failed to stat file"}`, http.StatusInternalServerError)
		return
	}

	if stat.IsDir() {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusForbidden)
		_, _ = w.Write([]byte(`{"error": "Forbidden", "message": "Cannot stream a directory"}`))
		return
	}

	fileSize := stat.Size()
	contentType := getMimeType(filePath)

	w.Header().Set("Accept-Ranges", "bytes")
	w.Header().Set("Content-Type", contentType)

	rangeHeader := r.Header.Get("Range")
	if rangeHeader == "" || !strings.HasPrefix(rangeHeader, "bytes=") {
		// Serve standard HTTP 200
		w.Header().Set("Content-Length", strconv.FormatInt(fileSize, 10))
		w.WriteHeader(http.StatusOK)
		if _, err := io.Copy(w, file); err != nil {
			log.Debug().Err(err).Str("file", filePath).Msg("http: standard stream interrupted")
		}
		return
	}

	rangeStr := strings.TrimPrefix(rangeHeader, "bytes=")
	if idx := strings.Index(rangeStr, ","); idx != -1 {
		rangeStr = rangeStr[:idx]
	}

	parts := strings.Split(rangeStr, "-")
	if len(parts) != 2 {
		w.Header().Set("Content-Length", strconv.FormatInt(fileSize, 10))
		w.WriteHeader(http.StatusOK)
		_, _ = io.Copy(w, file)
		return
	}

	var start, end int64
	var parseErr error

	p0 := strings.TrimSpace(parts[0])
	p1 := strings.TrimSpace(parts[1])

	if p0 == "" {
		if p1 == "" {
			w.Header().Set("Content-Length", strconv.FormatInt(fileSize, 10))
			w.WriteHeader(http.StatusOK)
			_, _ = io.Copy(w, file)
			return
		}
		suffixLen, err := strconv.ParseInt(p1, 10, 64)
		if err != nil || suffixLen <= 0 {
			w.Header().Set("Content-Length", strconv.FormatInt(fileSize, 10))
			w.WriteHeader(http.StatusOK)
			_, _ = io.Copy(w, file)
			return
		}
		start = fileSize - suffixLen
		if start < 0 {
			start = 0
		}
		end = fileSize - 1
	} else {
		start, parseErr = strconv.ParseInt(p0, 10, 64)
		if parseErr != nil || start < 0 {
			w.Header().Set("Content-Length", strconv.FormatInt(fileSize, 10))
			w.WriteHeader(http.StatusOK)
			_, _ = io.Copy(w, file)
			return
		}

		if p1 == "" {
			end = fileSize - 1
		} else {
			end, parseErr = strconv.ParseInt(p1, 10, 64)
			if parseErr != nil || end < start {
				w.Header().Set("Content-Length", strconv.FormatInt(fileSize, 10))
				w.WriteHeader(http.StatusOK)
				_, _ = io.Copy(w, file)
				return
			}
			if end >= fileSize {
				end = fileSize - 1
			}
		}
	}

	if start >= fileSize {
		w.Header().Set("Content-Range", fmt.Sprintf("bytes */%d", fileSize))
		w.WriteHeader(http.StatusRequestedRangeNotSatisfiable)
		return
	}

	chunkSize := end - start + 1

	_, err = file.Seek(start, io.SeekStart)
	if err != nil {
		http.Error(w, `{"error": "Internal Server Error", "message": "Failed to seek file"}`, http.StatusInternalServerError)
		return
	}

	w.Header().Set("Content-Range", fmt.Sprintf("bytes %d-%d/%d", start, end, fileSize))
	w.Header().Set("Content-Length", strconv.FormatInt(chunkSize, 10))
	w.WriteHeader(http.StatusPartialContent)

	if _, err := io.CopyN(w, file, chunkSize); err != nil {
		log.Debug().Err(err).Str("file", filePath).Msg("http: range stream copy interrupted")
	}
}

// getMimeType maps file extensions to standard web content types.
func getMimeType(path string) string {
	ext := strings.ToLower(filepath.Ext(path))
	switch ext {
	case ".mp4":
		return "video/mp4"
	case ".mkv":
		return "video/x-matroska"
	case ".avi":
		return "video/x-msvideo"
	case ".mov":
		return "video/quicktime"
	case ".mp3":
		return "audio/mpeg"
	case ".wav":
		return "audio/wav"
	case ".png":
		return "image/png"
	case ".jpg", ".jpeg":
		return "image/jpeg"
	case ".gif":
		return "image/gif"
	case ".webp":
		return "image/webp"
	case ".pdf":
		return "application/pdf"
	case ".txt":
		return "text/plain"
	case ".json":
		return "application/json"
	}
	return "application/octet-stream"
}

