package com.deskflop.app.data.network

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import android.util.Log
import com.deskflop.app.domain.model.ConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

@SuppressLint("MissingPermission")
@Singleton
class BleTransport @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val bluetoothManager: BluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter

    private var bluetoothGatt: BluetoothGatt? = null
    private var trackpadCharacteristic: BluetoothGattCharacteristic? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    // Match the UUIDs from the Go Daemon
    private val SERVICE_UUID = UUID.fromString("d35f0001-1234-5678-1234-56789abcdef0")
    private val TRACKPAD_UUID = UUID.fromString("d35f0002-1234-5678-1234-56789abcdef0")

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    Log.d("BleTransport", "Connected to GATT server.")
                    _connectionState.value = ConnectionState.Connecting
                    // Attempt to discover services after successful connection.
                    bluetoothGatt?.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    Log.d("BleTransport", "Disconnected from GATT server.")
                    _connectionState.value = ConnectionState.Disconnected
                    bluetoothGatt?.close()
                    bluetoothGatt = null
                    bluetoothGatt = null
                }
            } else {
                Log.w("BleTransport", "Error $status encountered, Disconnecting.")
                _connectionState.value = ConnectionState.Error("BLE Connection failed: status $status")
                bluetoothGatt?.close()
                bluetoothGatt = null
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(SERVICE_UUID)
                if (service != null) {
                    trackpadCharacteristic = service.getCharacteristic(TRACKPAD_UUID)
                    if (trackpadCharacteristic != null) {
                        Log.d("BleTransport", "Trackpad characteristic found!")
                        _connectionState.value = ConnectionState.Connected(
                            host = gatt.device.address,
                            port = 8765
                        )
                    } else {
                        _connectionState.value = ConnectionState.Error("Trackpad characteristic not found")
                    }
                } else {
                    _connectionState.value = ConnectionState.Error("Deskflop service not found")
                }
            } else {
                Log.w("BleTransport", "onServicesDiscovered received: $status")
                _connectionState.value = ConnectionState.Error("Service discovery failed: $status")
            }
        }
    }

    private var isScanning = false

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            super.onScanResult(callbackType, result)
            Log.d("BleTransport", "Found Deskflop BLE device: ${result.device.address}")
            stopScan()
            connectDevice(result.device)
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e("BleTransport", "BLE Scan failed with error: $errorCode")
            _connectionState.value = ConnectionState.Error("BLE Scan failed")
        }
    }

    fun connect(macAddress: String? = null) {
        if (bluetoothAdapter == null) {
            _connectionState.value = ConnectionState.Error("Bluetooth not supported")
            return
        }

        if (macAddress != null) {
            val device: BluetoothDevice = bluetoothAdapter.getRemoteDevice(macAddress)
            connectDevice(device)
        } else {
            startScan()
        }
    }

    private fun startScan() {
        if (isScanning) return
        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            _connectionState.value = ConnectionState.Error("BLE Scanner not available")
            return
        }

        _connectionState.value = ConnectionState.Connecting
        isScanning = true

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanner.startScan(listOf(filter), settings, scanCallback)
        Log.d("BleTransport", "Started BLE scan for Deskflop service")
    }

    private fun stopScan() {
        if (!isScanning) return
        isScanning = false
        bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
    }

    private fun connectDevice(device: BluetoothDevice) {
        _connectionState.value = ConnectionState.Connecting
        bluetoothGatt = device.connectGatt(context, false, gattCallback)
    }

    fun disconnect() {
        stopScan()
        bluetoothGatt?.disconnect()
    }

    /**
     * Sends binary trackpad data over BLE.
     * Payload format: [1 byte Type (1) | 4 bytes dX float32 | 4 bytes dY float32 | 1 byte clickType]
     */
    fun sendTrackpadDelta(dx: Float, dy: Float, clickType: String) {
        val characteristic = trackpadCharacteristic ?: return
        val gatt = bluetoothGatt ?: return

        val buffer = ByteBuffer.allocate(10)
        buffer.order(ByteOrder.LITTLE_ENDIAN)

        buffer.put(1.toByte()) // packet type = 1
        buffer.putFloat(dx)
        buffer.putFloat(dy)

        val clickByte: Byte = when (clickType) {
            "LEFT" -> 1
            "RIGHT" -> 2
            "DOUBLE" -> 3
            else -> 0
        }
        buffer.put(clickByte)

        characteristic.value = buffer.array()
        characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        gatt.writeCharacteristic(characteristic)
    }
}