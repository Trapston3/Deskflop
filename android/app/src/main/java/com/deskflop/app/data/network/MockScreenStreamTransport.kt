package com.deskflop.app.data.network

import android.util.Log
import com.deskflop.app.data.model.ControlPacket
import com.deskflop.app.domain.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.io.OutputStream
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-performance concrete implementation of [IScreenStreamTransport] transforming
 * the system into a high-speed network streaming socket pump.
 *
 * Establishes a raw TCP socket, optimizes for low-latency (TCP_NODELAY), and pumps
 * a 60Hz procedural frame pattern buffer simulating active video captures.
 */
@Singleton
class MockScreenStreamTransport @Inject constructor() : IScreenStreamTransport {

    companion object {
        private const val TAG = "MockScreenStream"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _streamState = MutableStateFlow<StreamState>(StreamState.Inactive)

    private var socket: Socket? = null
    private var outputStream: OutputStream? = null
    private var streamingJob: Job? = null

    override suspend fun startCaptureSession(targetHost: String, port: Int) {
        stopCaptureSession()

        Log.i(TAG, "startCaptureSession: Initiating high-throughput screen streaming to $targetHost:$port...")
        _streamState.value = StreamState.Initializing

        streamingJob = scope.launch(Dispatchers.IO) {
            try {
                // Initialize raw native TCP Socket targeting port 8767
                val s = Socket(targetHost, port).apply {
                    // Bypass system buffering delays
                    tcpNoDelay = true
                    sendBufferSize = 1024 * 1024 // Allocate 1MB output stream buffer space
                }
                socket = s
                outputStream = BufferedOutputStream(s.getOutputStream(), 320 * 480 * 4)

                _streamState.value = StreamState.Streaming
                Log.i(TAG, "startCaptureSession: TCP Socket connected. Launching 60Hz frame generator...")

                var frameCounter = 0
                val width = 320
                val height = 480
                val payloadSize = width * height * 4

                // Pre-allocate buffers once to prevent high-frequency GC sweeps
                val headerBuffer = ByteArray(12)
                val pixelBuffer = ByteArray(payloadSize)

                // Write Magic "DFLP" signature (0x44464C50) to header bytes [0-4]
                headerBuffer[0] = 'D'.toByte()
                headerBuffer[1] = 'F'.toByte()
                headerBuffer[2] = 'L'.toByte()
                headerBuffer[3] = 'P'.toByte()

                // Write Payload size to header bytes [8-12]
                writeInt(headerBuffer, 8, payloadSize)

                while (isActive) {
                    val startTime = System.currentTimeMillis()

                    frameCounter++
                    // Write frame counter to header bytes [4-8]
                    writeInt(headerBuffer, 4, frameCounter)

                    // Write dynamic shifting pixel matrix gradient pattern
                    val shift = frameCounter * 3
                    var idx = 0
                    for (y in 0 until height) {
                        for (x in 0 until width) {
                            val r = ((x + shift) % 256).toByte()
                            val g = ((y + shift) % 256).toByte()
                            val b = (((x + y + shift) / 2) % 256).toByte()
                            val a = 255.toByte()

                            pixelBuffer[idx++] = r
                            pixelBuffer[idx++] = g
                            pixelBuffer[idx++] = b
                            pixelBuffer[idx++] = a
                        }
                    }

                    // Flush chunk straight down the socket stream unbuffered
                    val out = outputStream
                    if (out != null) {
                        out.write(headerBuffer)
                        out.write(pixelBuffer)
                        out.flush()
                    }

                    if (frameCounter % 60 == 0) {
                        Log.d(TAG, "Frame pump: successfully pushed 60 frames (counter: $frameCounter)")
                    }

                    // Strict 60Hz clock rate throttling (16.6ms intervals)
                    val elapsed = System.currentTimeMillis() - startTime
                    val delayTime = (16L - elapsed).coerceAtLeast(0L)
                    delay(delayTime)
                }
            } catch (e: Exception) {
                Log.e(TAG, "startCaptureSession: Network stream pump encountered failure", e)
                if (isActive) {
                    _streamState.value = StreamState.Error(e.message ?: "Network stream failure")
                }
            } finally {
                cleanupSocket()
            }
        }
    }

    override suspend fun stopCaptureSession() {
        Log.i(TAG, "stopCaptureSession: Stopping active screen capturing session gracefully")
        streamingJob?.cancel()
        streamingJob = null
        cleanupSocket()
        _streamState.value = StreamState.Inactive
    }

    override fun observeStreamState(): StateFlow<StreamState> {
        return _streamState.asStateFlow()
    }

    override suspend fun sendReverseInput(packet: ControlPacket) {
        Log.d(TAG, "sendReverseInput: Dispatching reverse click/scroll event: type=${packet.type}")
    }

    private fun writeInt(buffer: ByteArray, offset: Int, value: Int) {
        buffer[offset] = (value ushr 24).toByte()
        buffer[offset + 1] = (value ushr 16).toByte()
        buffer[offset + 2] = (value ushr 8).toByte()
        buffer[offset + 3] = value.toByte()
    }

    private fun cleanupSocket() {
        try {
            outputStream?.close()
        } catch (e: java.io.IOException) {}
        outputStream = null

        try {
            socket?.close()
        } catch (e: java.io.IOException) {}
        socket = null
    }
}
