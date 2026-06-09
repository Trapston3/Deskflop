package com.deskflop.app.presentation.mirror

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskflop.app.data.network.StreamState
import com.deskflop.app.presentation.connect.FluidGradientBackground
import kotlin.OptIn
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import kotlin.math.roundToInt
import com.deskflop.app.presentation.utils.cleanDrawMetric
import com.deskflop.app.presentation.utils.onMeasured

/**
 * Premium screen mirroring interface adhering strictly to Apple's HIG and the Kyant0 LiquidGlass styling.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScreenMirrorScreen(
    viewModel: ScreenMirrorViewModel = hiltViewModel(),
) {
    val streamState by viewModel.streamState.collectAsStateWithLifecycle()
    val targetFramerate by viewModel.targetFramerate.collectAsStateWithLifecycle()
    val bitrateLimitMbps by viewModel.bitrateLimitMbps.collectAsStateWithLifecycle()

    val haptic = LocalHapticFeedback.current
    val backdrop = rememberLayerBackdrop()

    var isMeasured by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onMeasured { isMeasured = it }
    ) {
        if (isMeasured) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
            ) {
                FluidGradientBackground()
            }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 90.dp), // Clear navigation capsule
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ── Apple HIG Title Banner ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cast,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "SCREEN MIRRORING",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ── Floating Performance Tuning Control Deck ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(32.dp) },
                        effects = {
                            val cleanBlur = 16.dp.toPx().cleanDrawMetric(16f)
                            val cleanRefH = 10.dp.toPx().cleanDrawMetric(10f)
                            val cleanRefA = 14.dp.toPx().cleanDrawMetric(14f)

                            blur(radius = cleanBlur)
                            colorControls(brightness = 0.04f, contrast = 1.08f, saturation = 1.25f)
                            lens(
                                refractionHeight = cleanRefH,
                                refractionAmount = cleanRefA,
                                chromaticAberration = true
                            )
                        }
                    )
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color.White.copy(alpha = 0.03f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(32.dp)
                    )
                    .combinedClickable(
                        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onClick = {}
                    )
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Start Capturing Trigger
                    val isStreaming = streamState is StreamState.Streaming
                    val isInitializing = streamState is StreamState.Initializing

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "VIDEO STREAM FEED",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.5.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isStreaming) "Broadcasting feed asynchronously" else "Stream currently inactive",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }

                        // Glowing Pulsing Ring Indicator
                        GlowingRingIndicator(streamState = streamState)
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // continuous gesture performance sliders
                    PerformanceSlider(
                        title = "Target Framerate",
                        value = targetFramerate.toFloat(),
                        valueRange = 15f..120f,
                        icon = Icons.Rounded.Tune,
                        displayValue = "$targetFramerate FPS",
                        onValueChange = { viewModel.onFramerateChange(it.roundToInt()) }
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    PerformanceSlider(
                        title = "Bandwidth Stream Allocation Limit",
                        value = bitrateLimitMbps,
                        valueRange = 1f..50f,
                        icon = Icons.Rounded.Speed,
                        displayValue = String.format("%.1f Mbps", bitrateLimitMbps),
                        onValueChange = { viewModel.onBitrateChange(it) }
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    // START SCREEN MIRRORING Trigger Pill
                    val buttonScale by animateFloatAsState(
                        targetValue = if (isInitializing) 0.96f else 1f,
                        animationSpec = tween(150),
                        label = "btnScale"
                    )

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            viewModel.toggleMirroring()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .scale(buttonScale),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isStreaming) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        )
                    ) {
                        if (isInitializing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "INITIALIZING CAPTURE FEED…",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                            )
                        } else {
                            Icon(
                                imageVector = if (isStreaming) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isStreaming) "STOP SCREEN MIRRORING" else "START SCREEN MIRRORING",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ── Video Refraction Surface Canvas Container ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(28.dp) },
                        effects = {
                            val cleanBlur = 24.dp.toPx().cleanDrawMetric(24f)
                            val cleanRefH = 12.dp.toPx().cleanDrawMetric(12f)
                            val cleanRefA = 18.dp.toPx().cleanDrawMetric(18f)

                            blur(radius = cleanBlur)
                            colorControls(brightness = -0.06f, contrast = 1.15f, saturation = 1.3f)
                            lens(
                                refractionHeight = cleanRefH,
                                refractionAmount = cleanRefA,
                                chromaticAberration = true
                            )
                        }
                    )
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.Black.copy(alpha = 0.2f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(28.dp)
                    )
                    .combinedClickable(
                        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onClick = {}
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Render Canvas Loading Shimmer Overlay Asynchronously
                VideoShimmerCanvas(streamState = streamState)
            }
        }
        }
        }
    }
}

@Composable
private fun PerformanceSlider(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    displayValue: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
            Text(
                text = displayValue,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.1f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun GlowingRingIndicator(
    streamState: StreamState,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ringPulse")

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseScale"
    )

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseAlpha"
    )

    val activeColor by animateColorAsState(
        targetValue = when (streamState) {
            is StreamState.Streaming -> Color(0xFF3FB950) // Green
            is StreamState.Initializing -> Color(0xFF58A6FF) // Cyan
            is StreamState.Error -> Color(0xFFF85149) // Red
            is StreamState.Inactive -> Color(0xFF8B949E) // Muted Grey
        },
        animationSpec = tween(300),
        label = "indicatorColor"
    )

    Box(
        modifier = modifier.size(36.dp),
        contentAlignment = Alignment.Center
    ) {
        val showPulse = streamState is StreamState.Streaming || streamState is StreamState.Initializing
        if (showPulse) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .scale(pulseScale)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(activeColor.copy(alpha = 0.35f))
            )
        }

        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(activeColor)
                .border(2.dp, Color.White.copy(alpha = 0.15f), CircleShape)
        )
    }
}

@Composable
private fun VideoShimmerCanvas(
    streamState: StreamState,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "shimmerTransition")

    val shimmerOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when (streamState) {
            is StreamState.Streaming -> {
                // Streaming state placeholder: draw active screen mirroring canvas graphics
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val w = size.width
                            val h = size.height
                            if (w <= 0f || h <= 0f || w.isNaN() || h.isNaN()) return@drawBehind

                            val sweepX = (w * shimmerOffset).cleanDrawMetric(0f)
                            val radius = (w * 0.7f).cleanDrawMetric(w * 0.7f)
                            if (radius <= 0f) return@drawBehind

                            // Slate dark base
                            drawRect(Color(0xFF040609))

                            // Glow sweep
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xFF58A6FF).copy(alpha = 0.18f), Color.Transparent),
                                    center = Offset(sweepX, h / 2),
                                    radius = radius
                                ),
                                center = Offset(sweepX, h / 2),
                                radius = radius
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.CastConnected,
                            contentDescription = null,
                            tint = Color(0xFF3FB950),
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "ACTIVE MIRROR STREAM DECODING",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            ),
                            color = Color.White
                        )
                        Text(
                            text = "Programmatic canvas ready for video pipeline rendering",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            is StreamState.Initializing -> {
                // Initializing shimmer canvas
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val w = size.width
                            val h = size.height
                            if (w <= 0f || h <= 0f || w.isNaN() || h.isNaN()) return@drawBehind

                            drawRect(Color(0xFF020406))

                            // Linear sweeping loading shimmer
                            val sweepX = (w * shimmerOffset).cleanDrawMetric(0f)
                            val startX = (sweepX - w * 0.3f).cleanDrawMetric(0f)
                            val endX = (sweepX + w * 0.3f).cleanDrawMetric(w * 0.6f)

                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0xFF58A6FF).copy(alpha = 0.12f),
                                        Color.Transparent
                                    ),
                                    startX = startX,
                                    endX = endX
                                )
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = "INITIALIZING CAPTURE ENCODERS…",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            is StreamState.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(28.dp)
                ) {
                    Text(
                        text = "CAPTURE SESSION ERROR",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        ),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = streamState.let { if (it is StreamState.Error) it.message else "Connection interrupted" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            is StreamState.Inactive -> {
                // Muted offline placeholder graphic
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "MIRROR FEED INACTIVE",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        ),
                        color = Color.White.copy(alpha = 0.3f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
