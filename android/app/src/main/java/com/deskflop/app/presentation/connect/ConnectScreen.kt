package com.deskflop.app.presentation.connect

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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskflop.app.R
import com.deskflop.app.domain.model.ConnectionState
import com.deskflop.app.presentation.theme.DeskflopTheme
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.deskflop.app.presentation.utils.cleanDrawMetric
import com.deskflop.app.presentation.utils.onMeasured

@Composable
fun ConnectScreen(
    onConnected: () -> Unit,
    viewModel: ConnectViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()

    LaunchedEffect(connectionState) {
        if (connectionState is ConnectionState.Connected) {
            onConnected()
        }
    }

    ConnectScreenContent(
        uiState = uiState,
        connectionState = connectionState,
        onHostChange = viewModel::onHostChange,
        onPortChange = viewModel::onPortChange,
        onConnectClick = viewModel::onConnectClick,
        onDisconnectClick = viewModel::onDisconnectClick,
        onPINChange = viewModel::onPINChange,
        onSubmitPIN = viewModel::onSubmitPINClick,
        onScanResult = viewModel::onScanResult,
    )
}

@Composable
fun ConnectScreenContent(
    uiState: ConnectUiState,
    connectionState: ConnectionState,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onPINChange: (String) -> Unit,
    onSubmitPIN: () -> Unit,
    onScanResult: (String) -> Unit,
) {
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

            Scaffold(
                containerColor = Color.Transparent,
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "DESKFLOP",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 8.sp,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "FLUID REMOTE DESKTOP CORE",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 3.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )

                    Spacer(modifier = Modifier.height(40.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { RoundedCornerShape(32.dp) },
                                effects = {
                                    val cleanBlur = 16.dp.toPx().cleanDrawMetric(16f)
                                    val cleanRefH = 12.dp.toPx().cleanDrawMetric(12f)
                                    val cleanRefA = 16.dp.toPx().cleanDrawMetric(16f)

                                    blur(radius = cleanBlur)
                                    colorControls(brightness = 0.05f, contrast = 1.1f, saturation = 1.3f)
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
                                shape = RoundedCornerShape(32.dp),
                            )
                            .padding(28.dp),
                    ) {
                        if (connectionState is ConnectionState.NeedsPairing) {
                            PairingCardContent(
                                uiState = uiState,
                                onPINChange = onPINChange,
                                onSubmitPIN = onSubmitPIN,
                                onCancelClick = onDisconnectClick,
                            )
                        } else {
                            val isConnecting = connectionState is ConnectionState.Connecting ||
                                    connectionState is ConnectionState.Reconnecting

                            ConnectCardContent(
                                uiState = uiState,
                                connectionState = connectionState,
                                onHostChange = onHostChange,
                                onPortChange = onPortChange,
                                onConnectClick = onConnectClick,
                                onDisconnectClick = onDisconnectClick,
                                scannerButton = {
                                    val context = LocalContext.current
                                    val scanner = remember { GmsBarcodeScanning.getClient(context) }

                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .drawBackdrop(
                                                backdrop = backdrop,
                                                shape = { RoundedCornerShape(20.dp) },
                                                effects = {
                                                    val cleanBlur = 10.dp.toPx().cleanDrawMetric(10f)
                                                    blur(radius = cleanBlur)
                                                    colorControls(brightness = 0.02f, contrast = 1.05f, saturation = 1.1f)
                                                }
                                            )
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(Color.White.copy(alpha = 0.02f))
                                            .border(
                                                width = 0.5.dp,
                                                color = Color.White.copy(alpha = 0.05f),
                                                shape = RoundedCornerShape(20.dp),
                                            )
                                            .clickable(enabled = !isConnecting) {
                                                scanner.startScan()
                                                    .addOnSuccessListener { barcode ->
                                                        barcode.rawValue?.let { onScanResult(it) }
                                                    }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QrCodeScanner,
                                            contentDescription = "Scan QR Code",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }

                    if (uiState.history.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(32.dp))
                        Text(
                            text = "RECENT CONNECTIONS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.align(Alignment.Start),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            uiState.history.forEach { entry ->
                                val parts = entry.split(":")
                                val hHost = parts.getOrNull(0) ?: ""
                                val hPort = parts.getOrNull(1) ?: "8765"

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .drawBackdrop(
                                            backdrop = backdrop,
                                            shape = { RoundedCornerShape(20.dp) },
                                            effects = {
                                                val cleanBlur = 10.dp.toPx().cleanDrawMetric(10f)
                                                blur(radius = cleanBlur)
                                                colorControls(brightness = 0.02f, contrast = 1.05f, saturation = 1.1f)
                                            }
                                        )
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White.copy(alpha = 0.02f))
                                        .border(
                                            width = 0.5.dp,
                                            color = Color.White.copy(alpha = 0.05f),
                                            shape = RoundedCornerShape(20.dp),
                                        )
                                        .clickable {
                                            onHostChange(hHost)
                                            onPortChange(hPort)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 14.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "$hHost : $hPort",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = 0.5.sp,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
        }
    }
}

@Composable
private fun PairingCardContent(
    uiState: ConnectUiState,
    onPINChange: (String) -> Unit,
    onSubmitPIN: () -> Unit,
    onCancelClick: () -> Unit,
) {
    val focusManager = LocalFocusManager.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "SECURE DEVICE PAIRING",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            ),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Enter the 4-digit PIN printed on your laptop terminal to authorize control of this host.",
            style = MaterialTheme.typography.bodySmall.copy(
                lineHeight = 16.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(28.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = uiState.pairingPIN,
                onValueChange = onPINChange,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        onSubmitPIN()
                    }
                ),
                modifier = Modifier
                    .size(width = 240.dp, height = 56.dp)
                    .alpha(0.01f)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until 4) {
                    val digit = uiState.pairingPIN.getOrNull(i)?.toString() ?: ""
                    val isFocused = uiState.pairingPIN.length == i

                    val borderColor by animateColorAsState(
                        targetValue = if (isFocused) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.15f),
                        animationSpec = tween(200),
                        label = "digitBoxBorder"
                    )

                    val boxScale by animateFloatAsState(
                        targetValue = if (isFocused) 1.05f else 1.0f,
                        animationSpec = tween(150),
                        label = "digitBoxScale"
                    )

                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .scale(boxScale)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.02f))
                            .border(
                                width = if (isFocused) 2.dp else 1.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = digit,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        val isLoading = uiState.isLoading
        val buttonScale by animateFloatAsState(
            targetValue = if (isLoading) 0.96f else 1f,
            animationSpec = tween(150),
            label = "authButtonScale",
        )

        Button(
            onClick = onSubmitPIN,
            enabled = !isLoading && uiState.pairingPIN.length == 4,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .scale(buttonScale),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            } else {
                Text(
                    text = "AUTHORIZE DEVICE",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        TextButton(
            onClick = onCancelClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(20.dp),
        ) {
            Text(
                text = "Cancel & Disconnect",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF58A6FF)),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Authorization Pending",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }

        AnimatedVisibility(
            visible = uiState.errorMessage != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun ConnectCardContent(
    uiState: ConnectUiState,
    connectionState: ConnectionState,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    scannerButton: @Composable () -> Unit,
) {
    val focusManager = LocalFocusManager.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OutlinedTextField(
            value = uiState.host,
            onValueChange = onHostChange,
            label = { Text(stringResource(R.string.label_host)) },
            placeholder = { Text("192.168.1.x") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
            ),
            colors = connectTextFieldColors(),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(18.dp))

        OutlinedTextField(
            value = uiState.port,
            onValueChange = onPortChange,
            label = { Text(stringResource(R.string.label_port)) },
            placeholder = { Text("8765") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    onConnectClick()
                },
            ),
            colors = connectTextFieldColors(),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(28.dp))

        val isConnected = connectionState is ConnectionState.Connected
        val isConnecting = connectionState is ConnectionState.Connecting ||
                connectionState is ConnectionState.Reconnecting

        val buttonScale by animateFloatAsState(
            targetValue = if (isConnecting) 0.96f else 1f,
            animationSpec = tween(150),
            label = "buttonScale",
        )

        if (!isConnected) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onConnectClick,
                    enabled = !isConnecting,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .scale(buttonScale),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                    ),
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = when (connectionState) {
                                is ConnectionState.Reconnecting ->
                                    "Reconnecting (${connectionState.attempt}/${connectionState.maxAttempts})…"
                                else -> stringResource(R.string.status_connecting)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_connect),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }

                // Render the slot-based glassmorphic QR Scanner button
                scannerButton()
            }
        } else {
            TextButton(
                onClick = onDisconnectClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LinkOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.btn_disconnect),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        ConnectionStatusIndicator(connectionState = connectionState)

        AnimatedVisibility(
            visible = uiState.errorMessage != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
fun FluidGradientBackground(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "fluidGradient")

    val offset1X by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "offset1X",
    )
    val offset1Y by infiniteTransition.animateFloat(
        initialValue = 0.1f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "offset1Y",
    )
    val offset2X by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(15000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "offset2X",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val w = size.width
                val h = size.height

                if (w <= 0f || h <= 0f || w.isNaN() || h.isNaN()) return@drawBehind

                val o1X = offset1X.cleanDrawMetric(0f)
                val o1Y = offset1Y.cleanDrawMetric(0.1f)
                val o2X = offset2X.cleanDrawMetric(1f)

                drawRect(Color(0xFF010409))

                val radius1 = (w * 1.0f).cleanDrawMetric(w)
                if (radius1 > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF1E0047).copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(w * o1X, h * o1Y),
                            radius = radius1,
                        ),
                        center = Offset(w * o1X, h * o1Y),
                        radius = radius1,
                    )
                }

                val radius2 = (w * 0.9f).cleanDrawMetric(w * 0.9f)
                if (radius2 > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF002D38).copy(alpha = 0.45f), Color.Transparent),
                            center = Offset(w * o2X, h * (1f - o1Y)),
                            radius = radius2,
                        ),
                        center = Offset(w * o2X, h * (1f - o1Y)),
                        radius = radius2,
                    )
                }

                val radius3 = (w * 0.8f).cleanDrawMetric(w * 0.8f)
                if (radius3 > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF10002B).copy(alpha = 0.4f), Color.Transparent),
                            center = Offset(w * (1f - o1X), h * o2X),
                            radius = radius3,
                        ),
                        center = Offset(w * (1f - o1X), h * o2X),
                        radius = radius3,
                    )
                }
            },
    )
}

@Composable
private fun ConnectionStatusIndicator(
    connectionState: ConnectionState,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "statusPulse")

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val dotColor by animateColorAsState(
        targetValue = when (connectionState) {
            is ConnectionState.Connected -> Color(0xFF3FB950)
            is ConnectionState.Connecting,
            is ConnectionState.Reconnecting -> Color(0xFF58A6FF)
            is ConnectionState.Error -> Color(0xFFF85149)
            is ConnectionState.Disconnected -> Color(0xFF8B949E)
            is ConnectionState.NeedsPairing -> Color(0xFF58A6FF)
        },
        animationSpec = tween(300),
        label = "dotColor",
    )

    val statusText = when (connectionState) {
        is ConnectionState.Connected ->
            "Connected to ${connectionState.host}:${connectionState.port}"
        is ConnectionState.Connecting -> "Connecting…"
        is ConnectionState.Reconnecting ->
            "Reconnecting (${connectionState.attempt}/${connectionState.maxAttempts})…"
        is ConnectionState.Error -> "Connection Error"
        is ConnectionState.Disconnected -> "Disconnected"
        is ConnectionState.NeedsPairing -> "Needs Pairing"
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .alpha(
                    when (connectionState) {
                        is ConnectionState.Connected,
                        is ConnectionState.Connecting,
                        is ConnectionState.Reconnecting,
                        is ConnectionState.NeedsPairing -> pulseAlpha
                        else -> 1f
                    },
                )
                .clip(CircleShape)
                .background(dotColor),
        ) {
            if (connectionState is ConnectionState.Connected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.Center),
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun connectTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
)

@Preview(showBackground = true, backgroundColor = 0xFF010409)
@Composable
private fun ConnectScreenDisconnectedPreview() {
    DeskflopTheme(dynamicColor = false) {
        ConnectScreenContent(
            uiState = ConnectUiState(host = "192.168.1.42", port = "8765"),
            connectionState = ConnectionState.Disconnected,
            onHostChange = {},
            onPortChange = {},
            onConnectClick = {},
            onDisconnectClick = {},
            onPINChange = {},
            onSubmitPIN = {},
            onScanResult = {},
        )
    }
}