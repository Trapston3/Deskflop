package com.deskflop.app.presentation.trackpad

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardTab
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskflop.app.R
import com.deskflop.app.domain.model.ConnectionState
import com.deskflop.app.presentation.connect.FluidGradientBackground
import com.deskflop.app.presentation.theme.DeskflopTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import androidx.compose.ui.graphics.RectangleShape
import com.deskflop.app.presentation.utils.cleanDrawMetric
import com.deskflop.app.presentation.utils.onMeasured

/**
 * Premium trackpad controller screen mimicking a hardware control deck.
 * Implements Apple human interface design patterns, tactile haptic vibrations,
 * pulsing status indicator lights, and Kyant0 dynamic backdrop refraction shaders.
 *
 * @param onDisconnected Callback when the user or transport disconnects.
 * @param viewModel Hilt-provided ViewModel.
 */
@Composable
fun TrackpadScreen(
    onDisconnected: () -> Unit,
    viewModel: TrackpadViewModel = hiltViewModel(),
) {
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val isKeyboardVisible by viewModel.isKeyboardVisible.collectAsStateWithLifecycle()

    LaunchedEffect(connectionState) {
        if (connectionState is ConnectionState.Disconnected ||
            connectionState is ConnectionState.Error
        ) {
            onDisconnected()
        }
    }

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

            TrackpadScreenContent(
                connectionState = connectionState,
                isKeyboardVisible = isKeyboardVisible,
                onDrag = viewModel::onTrackpadDrag,
                onTap = viewModel::onTap,
                onDoubleTap = viewModel::onDoubleTap,
                onTwoFingerTap = viewModel::onTwoFingerTap,
                onToggleKeyboard = viewModel::toggleKeyboard,
                onKeystroke = viewModel::onKeystroke,
                onDisconnect = viewModel::disconnect,
                backdrop = backdrop,
            )
        }
    }
}

@Composable
private fun TrackpadScreenContent(
    connectionState: ConnectionState,
    isKeyboardVisible: Boolean,
    onDrag: (Float, Float) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onTwoFingerTap: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onKeystroke: (String, List<String>) -> Unit,
    onDisconnect: () -> Unit,
    backdrop: Backdrop,
) {
    var isMeasured by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onMeasured { isMeasured = it },
    ) {
        if (isMeasured) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            // ── Top Connection Status Bar ──
            ConnectionStatusBar(
                connectionState = connectionState,
                onDisconnect = onDisconnect,
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars),
            )

            // ── Tactile Hardware Trackpad Surface ──
            TrackpadSurface(
                onDrag = onDrag,
                onTap = onTap,
                onDoubleTap = onDoubleTap,
                onTwoFingerTap = onTwoFingerTap,
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )

            // ── Bottom Controller Action Bar ──
            BottomActionBar(
                onLeftClick = onTap,
                onRightClick = onTwoFingerTap,
                onToggleKeyboard = onToggleKeyboard,
                isKeyboardActive = isKeyboardVisible,
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
            )
        }

        // ── Slide-up Keyboard Overlay ──
        AnimatedVisibility(
            visible = isKeyboardVisible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            KeyboardOverlay(
                onKeystroke = onKeystroke,
                onDismiss = onToggleKeyboard,
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
            )
        }
        }
    }
}

@Composable
private fun ConnectionStatusBar(
    connectionState: ConnectionState,
    onDisconnect: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val infiniteTransition = rememberInfiniteTransition(label = "statusPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val dotColor by animateColorAsState(
        targetValue = when (connectionState) {
            is ConnectionState.Connected -> Color(0xFF3FB950)
            is ConnectionState.Reconnecting -> Color(0xFF58A6FF)
            else -> Color(0xFF8B949E)
        },
        label = "dotColor",
    )

    Box(
        modifier = modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    val cleanBlur = 12.dp.toPx().cleanDrawMetric(12f)
                    blur(radius = cleanBlur)
                    colorControls(brightness = 0.02f, contrast = 1.05f)
                }
            )
            .background(Color.White.copy(alpha = 0.02f))
            .border(
                width = 0.5.dp,
                color = Color.White.copy(alpha = 0.05f),
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(dotColor),
            )

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = when (connectionState) {
                    is ConnectionState.Connected ->
                        "CONNECTED TO ${connectionState.host.uppercase()}"
                    is ConnectionState.Reconnecting ->
                        "RECONNECTING (${connectionState.attempt}/${connectionState.maxAttempts})…"
                    else -> "OFFLINE"
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.weight(1f),
            )

            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDisconnect()
                }
            ) {
                Text(
                    text = stringResource(R.string.btn_disconnect).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun TrackpadSurface(
    onDrag: (Float, Float) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onTwoFingerTap: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val dotColor = Color.White.copy(alpha = 0.07f)
    val gridSpacing = with(LocalDensity.current) { 32.dp.toPx() }
    val dotRadius = with(LocalDensity.current) { 1.dp.toPx() }

    Box(
        modifier = modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedCornerShape(32.dp) },
                effects = {
                    val cleanBlur = 24.dp.toPx().cleanDrawMetric(24f)
                    val cleanRefH = 8.dp.toPx().cleanDrawMetric(8f)
                    val cleanRefA = 12.dp.toPx().cleanDrawMetric(12f)

                    blur(radius = cleanBlur)
                    lens(
                        refractionHeight = cleanRefH,
                        refractionAmount = cleanRefA,
                        chromaticAberration = true,
                    )
                }
            )
            .clip(RoundedCornerShape(32.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(32.dp),
            )
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f || w.isNaN() || h.isNaN()) return@drawBehind

                val spacing = gridSpacing.cleanDrawMetric(32f)
                val radius = dotRadius.cleanDrawMetric(1f)

                val cols = (w / spacing).toInt().coerceAtMost(100) + 1
                val rows = (h / spacing).toInt().coerceAtMost(100) + 1

                for (col in 0..cols) {
                    for (row in 0..rows) {
                        drawCircle(
                            color = dotColor,
                            radius = radius,
                            center = Offset(
                                x = col * spacing,
                                y = row * spacing,
                            ),
                        )
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTap()
                    },
                    onDoubleTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDoubleTap()
                    },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDrag(dragAmount.x, dragAmount.y)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.TouchApp,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.15f),
                modifier = Modifier.size(54.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "TRACKPAD ACTIVE",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                ),
                color = Color.White.copy(alpha = 0.25f),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Drag to move • Tap to select",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.15f),
            )
        }
    }
}

@Composable
private fun BottomActionBar(
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit,
    onToggleKeyboard: () -> Unit,
    isKeyboardActive: Boolean,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    val cleanBlur = 16.dp.toPx().cleanDrawMetric(16f)
                    blur(radius = cleanBlur)
                    colorControls(brightness = 0.02f)
                }
            )
            .background(Color.White.copy(alpha = 0.02f))
            .border(
                width = 0.5.dp,
                color = Color.White.copy(alpha = 0.05f),
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionButton(
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Mouse,
                        contentDescription = stringResource(R.string.btn_left_click),
                        modifier = Modifier.size(20.dp),
                    )
                },
                label = "LEFT CLICK",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLeftClick()
                },
            )

            ActionButton(
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Mouse,
                        contentDescription = stringResource(R.string.btn_right_click),
                        modifier = Modifier.size(20.dp),
                    )
                },
                label = "RIGHT CLICK",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRightClick()
                },
            )

            ActionButton(
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Keyboard,
                        contentDescription = stringResource(R.string.btn_keyboard),
                        modifier = Modifier.size(20.dp),
                    )
                },
                label = "KEYBOARD",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleKeyboard()
                },
                isActive = isKeyboardActive,
            )
        }
    }
}

@Composable
private fun ActionButton(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    isActive: Boolean = false,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                } else {
                    Color.White.copy(alpha = 0.05f)
                },
                contentColor = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.White.copy(alpha = 0.7f)
                },
            ),
        ) {
            icon()
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                letterSpacing = 1.sp,
            ),
            color = Color.White.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun KeyboardOverlay(
    onKeystroke: (String, List<String>) -> Unit,
    onDismiss: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    var textFieldValue by remember { mutableStateOf(TextFieldValue("")) }
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) },
                effects = {
                    val cleanBlur = 20.dp.toPx().cleanDrawMetric(20f)
                    blur(radius = cleanBlur)
                    colorControls(brightness = 0.04f, contrast = 1.1f)
                }
            )
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .border(
                width = 0.5.dp,
                color = Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
        ) {
            BasicTextField(
                value = textFieldValue,
                onValueChange = { newValue ->
                    val oldText = textFieldValue.text
                    val newText = newValue.text

                    if (newText.length > oldText.length) {
                        val added = newText.substring(oldText.length)
                        added.forEach { char ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onKeystroke(char.toString(), emptyList())
                        }
                    }

                    textFieldValue = newValue
                },
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(
                    onSend = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onKeystroke("Enter", emptyList())
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                decorationBox = { innerTextField ->
                    Box {
                        if (textFieldValue.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.keyboard_placeholder),
                                color = Color.White.copy(alpha = 0.25f),
                                fontSize = 16.sp,
                            )
                        }
                        innerTextField()
                    }
                },
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Special Keyboard Accessory Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpecialKeyButton(
                    icon = {
                        Icon(
                            Icons.Rounded.KeyboardReturn,
                            contentDescription = "Enter",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onKeystroke("Enter", emptyList())
                    },
                    modifier = Modifier.weight(1f),
                )
                SpecialKeyButton(
                    icon = {
                        Icon(
                            Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Backspace",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onKeystroke("Backspace", emptyList())
                    },
                    modifier = Modifier.weight(1f),
                )
                SpecialKeyButton(
                    icon = {
                        Icon(
                            Icons.Rounded.KeyboardTab,
                            contentDescription = "Tab",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onKeystroke("Tab", emptyList())
                    },
                    modifier = Modifier.weight(1f),
                )
                SpecialKeyButton(
                    icon = {
                        Text(
                            "ESC",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onKeystroke("Escape", emptyList())
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SpecialKeyButton(
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        shape = RoundedCornerShape(12.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color.White.copy(alpha = 0.05f),
            contentColor = Color.White.copy(alpha = 0.7f),
        ),
    ) {
        icon()
    }
}
