package com.deskflop.app.domain.usecase

import com.deskflop.app.data.repository.RemoteControlRepository
import javax.inject.Inject

/**
 * Sends a trackpad input delta to the daemon.
 *
 * Designed to be called at ~60Hz from the gesture detector.
 * The repository handles packet serialization and transport.
 */
class SendTrackpadInputUseCase @Inject constructor(
    private val repository: RemoteControlRepository,
) {

    /**
     * Sends a trackpad movement or click event.
     *
     * @param dx Horizontal delta in device-independent pixels.
     * @param dy Vertical delta in device-independent pixels.
     * @param clickType Click type: "NONE", "LEFT", "RIGHT", or "DOUBLE".
     */
    suspend operator fun invoke(
        dx: Float,
        dy: Float,
        clickType: String = "NONE",
    ) {
        repository.sendTrackpadDelta(dx, dy, clickType)
    }
}
