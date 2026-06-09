package com.deskflop.app.presentation.macro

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.deskflop.app.presentation.connect.FluidGradientBackground
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.deskflop.app.presentation.utils.cleanDrawMetric

/**
 * Macro item model defining the action triggers sent over the WebSocket channel.
 */
data class MacroItem(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val color: Color,
    val action: String,
    val target: String
)

@Composable
fun MacroCenterScreen(
    viewModel: MacroCenterViewModel = hiltViewModel()
) {
    val haptic = LocalHapticFeedback.current
    val backdrop = rememberLayerBackdrop()

    val macros = listOf(
        MacroItem("Lock Screen", "Secure host natively", Icons.Rounded.Lock, MaterialTheme.colorScheme.primary, "SYSTEM", "lock"),
        MacroItem("Launch IDE", "Open VS Code compiler", Icons.Rounded.Extension, Color(0xFF8DFFEC), "LAUNCH", "vscode"),
        MacroItem("Open Shell", "Quick terminal window", Icons.Rounded.Computer, Color(0xFFE2C08D), "LAUNCH", "terminal"),
        MacroItem("Mute Host", "Toggle host volume state", Icons.Rounded.VolumeUp, MaterialTheme.colorScheme.error, "SYSTEM", "mute"),
        MacroItem("Media Play", "Toggle active playback", Icons.Rounded.MusicNote, MaterialTheme.colorScheme.secondary, "SYSTEM", "media_play_pause"),
        MacroItem("Sleep Desktop", "Low power suspend state", Icons.Rounded.PowerSettingsNew, Color(0xFFC58DFF), "SYSTEM", "sleep")
    )

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
        ) {
            FluidGradientBackground()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            // Header
            Column {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Macro Center",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    ),
                    color = Color.White
                )
                Text(
                    text = "Phase 4 Integrated • Predefined Commands",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Macro Grid list of interactive panels
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(macros) { macro ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { RoundedCornerShape(24.dp) },
                                effects = {
                                    val cleanBlur = 20.dp.toPx().cleanDrawMetric(20f)
                                    val cleanRefH = 8.dp.toPx().cleanDrawMetric(8f)
                                    val cleanRefA = 12.dp.toPx().cleanDrawMetric(12f)

                                    blur(radius = cleanBlur)
                                    colorControls(brightness = -0.02f, contrast = 1.05f, saturation = 1.2f)
                                    lens(refractionHeight = cleanRefH, refractionAmount = cleanRefA, chromaticAberration = true)
                                }
                            )
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White.copy(alpha = 0.02f))
                            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(24.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.triggerMacro(macro.action, macro.target)
                            }
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Icon and Indicator Dot
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(macro.color.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                        .border(1.dp, macro.color.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = macro.icon,
                                        contentDescription = macro.title,
                                        tint = macro.color,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                // Interactive indicator dot showing active link
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
                                )
                            }

                            // Info labels
                            Column {
                                Text(
                                    text = macro.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = macro.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.4f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(80.dp)) // Padding for floating bottom navigation capsule
                }
            }
        }
    }
}
