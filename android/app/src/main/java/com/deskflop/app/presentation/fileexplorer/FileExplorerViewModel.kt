package com.deskflop.app.presentation.fileexplorer

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deskflop.app.data.network.ConnectionManager
import com.deskflop.app.domain.model.ConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject

@Serializable
data class DirItem(
    val name: String,
    val path: String,
    val is_dir: Boolean,
    val size_bytes: Long,
    val mod_time_unix: Long,
    val extension: String,
)

sealed interface FileExplorerUiState {
    object Loading : FileExplorerUiState
    data class Success(val items: List<DirItem>) : FileExplorerUiState
    data class Error(val message: String) : FileExplorerUiState
}

@HiltViewModel
class FileExplorerViewModel @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val okHttpClient: OkHttpClient,
) : ViewModel() {

    private val tag = "FileExplorerViewModel"

    private val _currentPath = MutableStateFlow("")
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _uiState = MutableStateFlow<FileExplorerUiState>(FileExplorerUiState.Loading)
    val uiState: StateFlow<FileExplorerUiState> = _uiState.asStateFlow()

    private val _daemonHost = MutableStateFlow<String?>(null)
    val daemonHost: StateFlow<String?> = _daemonHost.asStateFlow()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    init {
        // Observe unified activeHostIp network anchor to resolve daemon IP address
        viewModelScope.launch {
            connectionManager.activeHostIp.collectLatest { host ->
                if (host != null) {
                    _daemonHost.value = host
                    // Re-fetch when connection is active
                    fetchDirectory()
                } else {
                    _daemonHost.value = null
                    _uiState.value = FileExplorerUiState.Error("Daemon disconnected. Please connect first.")
                }
            }
        }
    }

    /**
     * Navigates into a sub-directory.
     */
    fun browseTo(path: String) {
        _currentPath.value = path
        fetchDirectory()
    }

    /**
     * Navigates one folder up.
     */
    fun navigateUp() {
        val path = _currentPath.value
        if (path.isEmpty()) return

        // Extract parent directory path cleanly supporting both / and \ separator types
        val lastSeparator = maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\'))
        if (lastSeparator <= 0) {
            // Root reached
            _currentPath.value = ""
        } else {
            _currentPath.value = path.substring(0, lastSeparator)
        }
        fetchDirectory()
    }

    /**
     * Re-fetches the active directory listing.
     */
    fun refresh() {
        fetchDirectory()
    }

    /**
     * Helper to retrieve absolute HTTP 206 streaming url for any asset.
     */
    fun getStreamUrl(filePath: String): String {
        val host = _daemonHost.value ?: "127.0.0.1"
        return "http://$host:8766/api/stream?path=$filePath"
    }

    private fun fetchDirectory() {
        val host = _daemonHost.value
        if (host == null) {
            _uiState.value = FileExplorerUiState.Error("No active connection to daemon")
            return
        }

        _uiState.value = FileExplorerUiState.Loading

        viewModelScope.launch {
            try {
                val pathQuery = _currentPath.value
                val url = "http://$host:8766/api/dir?path=${java.net.URLEncoder.encode(pathQuery, "UTF-8")}"

                val request = Request.Builder()
                    .url(url)
                    .get()
                    .build()

                val items = withContext(Dispatchers.IO) {
                    okHttpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IOException("Server returned code ${response.code}")
                        }
                        val bodyString = response.body?.string() ?: throw IOException("Empty body")
                        json.decodeFromString<List<DirItem>>(bodyString)
                    }
                }

                // Sort directories first, then files alphabetically
                val sorted = items.sortedWith(
                    compareBy<DirItem> { !it.is_dir }
                        .thenBy { it.name.lowercase() }
                )

                _uiState.value = FileExplorerUiState.Success(sorted)
            } catch (e: Exception) {
                Log.e(tag, "Failed to read directory", e)
                _uiState.value = FileExplorerUiState.Error(e.message ?: "Failed to list folder")
            }
        }
    }
}
