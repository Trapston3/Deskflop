package com.deskflop.app.presentation.macro

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deskflop.app.data.repository.RemoteControlRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Hilt ViewModel for the Macro Center screen.
 *
 * Exposes commands to trigger pre-approved host desktop macros asynchronously.
 */
@HiltViewModel
class MacroCenterViewModel @Inject constructor(
    private val repository: RemoteControlRepository
) : ViewModel() {

    /**
     * Sends a SYSTEM_MACRO payload to the daemon over WebSocket.
     */
    fun triggerMacro(action: String, target: String) {
        viewModelScope.launch {
            try {
                repository.sendSystemMacro(action, target)
            } catch (e: Exception) {
                // Silently swallow/log network send exceptions to keep the UI smooth
            }
        }
    }
}
