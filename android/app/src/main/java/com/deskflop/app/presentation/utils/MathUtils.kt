package com.deskflop.app.presentation.utils

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.composed

/**
 * High-performance inline extension firewall to intercept and sanitize invalid floating-point metrics
 * (NaN, infinite, or negative bounds) before they leak into Android's native hardware RenderThread.
 */
fun Float.cleanDrawMetric(fallback: Float = 0f): Float {
    return if (isNaN() || isInfinite() || this < 0f) fallback else this
}

/**
 * A custom modifier that tracks if the layout size is measured (width > 0 and height > 0)
 * to suppress unstable rendering or frame rate changes when dimensions are indeterminate.
 */
fun Modifier.onMeasured(onMeasuredChanged: (Boolean) -> Unit): Modifier = composed {
    var hasBeenMeasured by remember { mutableStateOf(false) }
    this.onGloballyPositioned { coordinates ->
        if (coordinates.size.width > 0 && coordinates.size.height > 0) {
            if (!hasBeenMeasured) {
                hasBeenMeasured = true
                onMeasuredChanged(true)
            }
        }
    }
}
