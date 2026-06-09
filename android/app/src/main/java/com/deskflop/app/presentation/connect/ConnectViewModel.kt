package com.deskflop.app.presentation.connect

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deskflop.app.data.network.ConnectionManager
import com.deskflop.app.domain.model.ConnectionState
import com.deskflop.app.domain.usecase.ConnectToDaemonUseCase
import com.deskflop.app.data.discovery.MdnsDiscoveryBrowser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * UI state for the connection screen.
 */
data class ConnectUiState(
    val host: String = "",
    val port: String = "8765",
    val pairingPIN: String = "",
    val errorMessage: String? = null,
    val isLoading: Boolean = false,
    val history: List<String> = emptyList(),
    val discoveredDaemons: List<MdnsDiscoveryBrowser.DiscoveredDaemon> = emptyList(),
)

/**
 * ViewModel for the [ConnectScreen].
 *
 * Manages the host/port input fields, triggers connection via the use case,
 * and persists the last successful connection to DataStore.
 */
@HiltViewModel
class ConnectViewModel @Inject constructor(
    private val connectToDaemonUseCase: ConnectToDaemonUseCase,
    private val connectionManager: ConnectionManager,
    private val mdnsDiscoveryBrowser: MdnsDiscoveryBrowser,
    private val dataStore: DataStore<Preferences>,
) : ViewModel() {

    companion object {
        private val KEY_LAST_HOST = stringPreferencesKey("last_host")
        private val KEY_LAST_PORT = intPreferencesKey("last_port")
        private val KEY_CONNECTION_HISTORY = stringPreferencesKey("connection_history")
    }

    private val _uiState = MutableStateFlow(ConnectUiState())
    val uiState: StateFlow<ConnectUiState> = _uiState.asStateFlow()

    /** Connection state from the underlying transport. */
    val connectionState: StateFlow<ConnectionState> = connectionManager.connectionState
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ConnectionState.Disconnected,
        )

    init {
        loadLastConnection()
        loadHistory()
        observeConnectionState()
        observeMdnsDaemons()
    }

    fun onHostChange(host: String) {
        _uiState.update { it.copy(host = host, errorMessage = null) }
    }

    fun onPortChange(port: String) {
        // Allow only digits
        if (port.all { c -> c.isDigit() } || port.isEmpty()) {
            _uiState.update { it.copy(port = port, errorMessage = null) }
        }
    }

    fun onConnectClick() {
        val state = _uiState.value
        val host = state.host.trim()
        val port = state.port.toIntOrNull()

        if (host.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter a host address") }
            return
        }
        if (port == null || port !in 1..65535) {
            _uiState.update { it.copy(errorMessage = "Port must be between 1 and 65535") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                connectToDaemonUseCase(host, port)
                saveLastConnection(host, port)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Connection failed",
                    )
                }
            }
        }
    }

    fun onDisconnectClick() {
        viewModelScope.launch {
            connectionManager.disconnect()
        }
    }

    fun onPINChange(pin: String) {
        if (pin.length <= 4 && (pin.isEmpty() || pin.all { it.isDigit() })) {
            _uiState.update { it.copy(pairingPIN = pin, errorMessage = null) }
        }
    }

    fun onSubmitPINClick() {
        val pin = _uiState.value.pairingPIN
        if (pin.length != 4) {
            _uiState.update { it.copy(errorMessage = "PIN must be exactly 4 digits") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                connectionManager.submitPairingPIN(pin)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "PIN pairing failed",
                    )
                }
            }
        }
    }

    /**
     * Parses the scanned QR code URI and initiates an automatic connection.
     * URI Format: deskflop://connect?host={IP}&port={PORT}&pin={PIN}
     */
    fun onScanResult(uriStr: String) {
        try {
            if (!uriStr.startsWith("deskflop://connect")) {
                _uiState.update { it.copy(errorMessage = "Invalid scan code format") }
                return
            }

            val query = uriStr.substringAfter("?", "")
            if (query.isEmpty()) return

            var hostVal = ""
            var portVal = "8765"
            var pinVal = ""

            val params = query.split("&")
            for (param in params) {
                val pair = param.split("=")
                if (pair.size == 2) {
                    val key = pair[0]
                    val value = pair[1]
                    when (key) {
                        "host" -> hostVal = value
                        "port" -> portVal = value
                        "pin" -> pinVal = value
                    }
                }
            }

            if (hostVal.isBlank()) {
                _uiState.update { it.copy(errorMessage = "Scan code missing host address") }
                return
            }

            _uiState.update {
                it.copy(
                    host = hostVal,
                    port = portVal,
                    pairingPIN = pinVal,
                    errorMessage = null
                )
            }

            if (pinVal.isNotEmpty()) {
                connectionManager.setPendingPin(pinVal)
            }

            // Trigger connection sequence
            onConnectClick()
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Failed to parse scan code: ${e.message}") }
        }
    }

    // ── Private ──────────────────────────────────────────────────────────

    private fun loadLastConnection() {
        viewModelScope.launch {
            val prefs = dataStore.data.first()
            val lastHost = prefs[KEY_LAST_HOST]
            val lastPort = prefs[KEY_LAST_PORT]
            if (lastHost != null) {
                _uiState.update {
                    it.copy(
                        host = lastHost,
                        port = (lastPort ?: 8765).toString(),
                    )
                }
            }
        }
    }

    private fun saveLastConnection(host: String, port: Int) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_LAST_HOST] = host
                prefs[KEY_LAST_PORT] = port

                // Update connection history list
                val currentHistory = prefs[KEY_CONNECTION_HISTORY] ?: ""
                val entry = "$host:$port"
                val list = currentHistory.split(",")
                    .filter { it.isNotBlank() && it != entry }
                    .toMutableList()
                list.add(0, entry)
                prefs[KEY_CONNECTION_HISTORY] = list.take(5).joinToString(",")
            }
        }
    }

    private fun loadHistory() {
        viewModelScope.launch {
            dataStore.data.collect { prefs ->
                val historyStr = prefs[KEY_CONNECTION_HISTORY] ?: ""
                val historyList = historyStr.split(",").filter { it.isNotBlank() }
                _uiState.update { it.copy(history = historyList) }
            }
        }
    }

    private fun observeMdnsDaemons() {
        viewModelScope.launch {
            mdnsDiscoveryBrowser.discoverDaemons().collect { daemons ->
                _uiState.update { it.copy(discoveredDaemons = daemons) }
                // Auto-fill host/port if at least one daemon is discovered
                if (daemons.isNotEmpty() && _uiState.value.host.isBlank()) {
                    val firstDaemon = daemons.first()
                    _uiState.update { it.copy(host = firstDaemon.host, port = firstDaemon.port.toString()) }
                }
            }
        }
    }

    private fun observeConnectionState() {
        viewModelScope.launch {
            connectionManager.connectionState.collect { state ->
                when (state) {
                    is ConnectionState.Connected -> {
                        _uiState.update { it.copy(isLoading = false, errorMessage = null) }
                    }
                    is ConnectionState.Error -> {
                        _uiState.update {
                            it.copy(isLoading = false, errorMessage = state.message)
                        }
                    }
                    is ConnectionState.Reconnecting -> {
                        _uiState.update { it.copy(isLoading = true) }
                    }
                    is ConnectionState.Connecting -> {
                        _uiState.update { it.copy(isLoading = true) }
                    }
                    is ConnectionState.NeedsPairing -> {
                        _uiState.update { it.copy(isLoading = false, errorMessage = null) }
                        // True zero-friction automatic PIN submission if captured via QR scan
                        val pin = _uiState.value.pairingPIN
                        if (pin.length == 4) {
                            onSubmitPINClick()
                        }
                    }
                    is ConnectionState.Disconnected -> {
                        _uiState.update { it.copy(isLoading = false) }
                    }
                }
            }
        }
    }
}
