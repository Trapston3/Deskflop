package com.deskflop.app.domain.usecase

import com.deskflop.app.data.repository.RemoteControlRepository
import javax.inject.Inject

/**
 * Sends a keystroke command to the daemon.
 *
 * Handles both simple key presses and modified combos (e.g., Ctrl+C).
 */
class SendKeystrokeUseCase @Inject constructor(
    private val repository: RemoteControlRepository,
) {

    /**
     * Sends a keystroke event.
     *
     * @param key Key identifier (e.g., "a", "Enter", "Escape", "F5").
     * @param modifiers Active modifier keys (e.g., "Ctrl", "Shift", "Alt", "Meta").
     */
    suspend operator fun invoke(
        key: String,
        modifiers: List<String> = emptyList(),
    ) {
        require(key.isNotBlank()) { "Key must not be blank" }
        repository.sendKeystroke(key, modifiers)
    }
}
