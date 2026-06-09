package com.deskflop.app.presentation.dashboard

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deskflop.app.presentation.fileexplorer.FileExplorerScreen
import com.deskflop.app.presentation.macro.MacroCenterScreen
import com.deskflop.app.presentation.mirror.ScreenMirrorScreen
import com.deskflop.app.presentation.trackpad.TrackpadScreen
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.deskflop.app.presentation.utils.cleanDrawMetric
import com.deskflop.app.presentation.utils.onMeasured

data class TabItem(
    val title: String,
    val icon: ImageVector,
    val index: Int
)

@Composable
fun DashboardScreen(
    onDisconnected: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val backdrop = rememberLayerBackdrop()

    val tabs = listOf(
        TabItem("Trackpad", Icons.Rounded.TouchApp, 0),
        TabItem("File Space", Icons.Rounded.FolderOpen, 1),
        TabItem("Macros", Icons.Rounded.Extension, 2),
        TabItem("Mirror", Icons.Rounded.Cast, 3)
    )

    var isMeasured by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onMeasured { isMeasured = it }
    ) {
        if (isMeasured) {
            Scaffold(
                containerColor = Color.Transparent,
                modifier = Modifier.fillMaxSize()
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
        ) {
            // ── Switch Screen Deck ──
            Crossfade(
                targetState = selectedTab,
                label = "TabTransition",
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
            ) { tab ->
                when (tab) {
                    0 -> TrackpadScreen(onDisconnected = onDisconnected)
                    1 -> FileExplorerScreen()
                    2 -> MacroCenterScreen()
                    3 -> ScreenMirrorScreen()
                }
            }

            // ── Floating Liquid-Glass Tab Bar ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp, start = 24.dp, end = 24.dp)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(32.dp) },
                        effects = {
                            val cleanBlur = 24.dp.toPx().cleanDrawMetric(24f)
                            val cleanRefH = 8.dp.toPx().cleanDrawMetric(8f)
                            val cleanRefA = 12.dp.toPx().cleanDrawMetric(12f)

                            blur(radius = cleanBlur)
                            colorControls(brightness = -0.05f, contrast = 1.1f, saturation = 1.3f)
                            lens(
                                refractionHeight = cleanRefH,
                                refractionAmount = cleanRefA,
                                chromaticAberration = true
                            )
                        }
                    )
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color.White.copy(alpha = 0.02f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(32.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        val isSelected = selectedTab == tab.index
                        val tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.5f)

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable {
                                    if (selectedTab != tab.index) {
                                        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                        selectedTab = tab.index
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                tint = tint,
                                modifier = Modifier.size(24.dp)
                            )
                            if (isSelected) {
                                Text(
                                    text = tab.title,
                                    color = tint,
                                    fontSize = 13.sp,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        }
        }
    }
}