package com.deskflop.app.presentation.fileexplorer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.deskflop.app.presentation.connect.FluidGradientBackground
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import androidx.compose.ui.graphics.RectangleShape
import com.deskflop.app.presentation.utils.cleanDrawMetric
import java.text.CharacterIterator
import java.text.StringCharacterIterator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FileExplorerScreen(
    viewModel: FileExplorerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentPath by viewModel.currentPath.collectAsState()
    val daemonHost by viewModel.daemonHost.collectAsState()

    var activeVideoPath by remember { mutableStateOf<String?>(null) }
    var activeImagePath by remember { mutableStateOf<String?>(null) }

    val backdrop = rememberLayerBackdrop()

    BackHandler(enabled = currentPath.isNotEmpty() || activeVideoPath != null || activeImagePath != null) {
        when {
            activeVideoPath != null -> activeVideoPath = null
            activeImagePath != null -> activeImagePath = null
            else -> viewModel.navigateUp()
        }
    }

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
            modifier = Modifier.fillMaxSize()
        ) {
            ExplorerHeader(
                currentPath = currentPath,
                onNavigateUp = { viewModel.navigateUp() },
                onRefresh = { viewModel.refresh() },
                backdrop = backdrop
            )

            BreadcrumbBar(
                currentPath = currentPath,
                onBreadcrumbClick = { index, path -> viewModel.browseTo(path) },
                backdrop = backdrop
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                when (val state = uiState) {
                    is FileExplorerUiState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is FileExplorerUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp)
                                .align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Unable to load files",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            IconButton(
                                onClick = { viewModel.refresh() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.White.copy(alpha = 0.05f), CircleShape)
                                    .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = Color.White)
                            }
                        }
                    }
                    is FileExplorerUiState.Success -> {
                        if (state.items.isEmpty()) {
                            Text(
                                text = "This folder is empty.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(state.items, key = { it.path }) { item ->
                                    FileItemRow(
                                        item = item,
                                        onItemClick = { clicked ->
                                            if (clicked.is_dir) {
                                                viewModel.browseTo(clicked.path)
                                            } else {
                                                val ext = clicked.extension.lowercase()
                                                if (ext == "mp4" || ext == "mkv" || ext == "avi" || ext == "mov") {
                                                    activeVideoPath = clicked.path
                                                } else if (ext == "png" || ext == "jpg" || ext == "jpeg" || ext == "webp" || ext == "gif") {
                                                    activeImagePath = clicked.path
                                                }
                                            }
                                        },
                                        backdrop = backdrop
                                    )
                                }
                                item {
                                    Spacer(modifier = Modifier.height(80.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = activeVideoPath != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it }
        ) {
            activeVideoPath?.let { path ->
                val streamUrl = viewModel.getStreamUrl(path)
                MediaViewerContainer(
                    title = path.substringAfterLast(if (path.contains('\\')) '\\' else '/'),
                    onClose = { activeVideoPath = null },
                    backdrop = backdrop
                ) {
                    ExoPlayerWrapper(url = streamUrl)
                }
            }
        }

        AnimatedVisibility(
            visible = activeImagePath != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it }
        ) {
            activeImagePath?.let { path ->
                val streamUrl = viewModel.getStreamUrl(path)
                MediaViewerContainer(
                    title = path.substringAfterLast(if (path.contains('\\')) '\\' else '/'),
                    onClose = { activeImagePath = null },
                    backdrop = backdrop
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = streamUrl,
                            contentDescription = "Image preview",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExplorerHeader(
    currentPath: String,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    backdrop: Backdrop,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    val cleanBlur = 24.dp.toPx().cleanDrawMetric(24f)
                    val cleanRefH = 8.dp.toPx().cleanDrawMetric(8f)
                    val cleanRefA = 12.dp.toPx().cleanDrawMetric(12f)

                    blur(radius = cleanBlur)
                    colorControls(brightness = -0.02f, contrast = 1.05f, saturation = 1.2f)
                    lens(refractionHeight = cleanRefH, refractionAmount = cleanRefA, chromaticAberration = true)
                }
            )
            .background(Color.White.copy(alpha = 0.01f))
            .border(width = 0.5.dp, color = Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (currentPath.isNotEmpty()) {
                    IconButton(
                        onClick = onNavigateUp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Go back",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Column {
                    Text(
                        text = "File Space",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = if (currentPath.isEmpty()) "Home Directory" else "Browsing folder",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.5f)
                    )
                }
            }

            IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun BreadcrumbBar(
    currentPath: String,
    onBreadcrumbClick: (Int, String) -> Unit,
    backdrop: Backdrop,
) {
    if (currentPath.isEmpty()) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    val cleanBlur = 24.dp.toPx().cleanDrawMetric(24f)
                    blur(radius = cleanBlur)
                    colorControls(brightness = -0.04f, contrast = 1.05f, saturation = 1.2f)
                }
            )
            .background(Color.White.copy(alpha = 0.01f))
            .border(width = 0.5.dp, color = Color.White.copy(alpha = 0.04f))
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        val separators = charArrayOf('/', '\\')
        val parts = currentPath.split(*separators).filter { it.isNotEmpty() }
        val scrollState = rememberScrollState()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Home",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onBreadcrumbClick(-1, "") }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )

            parts.forEachIndexed { index, part ->
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.size(16.dp)
                )

                val absolutePathBuilder = StringBuilder()
                val isWindows = currentPath.contains('\\')
                val separator = if (isWindows) '\\' else '/'

                if (!isWindows) absolutePathBuilder.append('/')
                for (i in 0..index) {
                    absolutePathBuilder.append(parts[i])
                    if (i < index) absolutePathBuilder.append(separator)
                }

                Text(
                    text = part,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (index == parts.lastIndex) Color.White else Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = index != parts.lastIndex) {
                            onBreadcrumbClick(index, absolutePathBuilder.toString())
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun FileItemRow(
    item: DirItem,
    onItemClick: (DirItem) -> Unit,
    backdrop: Backdrop,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedCornerShape(20.dp) },
                effects = {
                    val cleanBlur = 24.dp.toPx().cleanDrawMetric(24f)
                    val cleanRefH = 8.dp.toPx().cleanDrawMetric(8f)
                    val cleanRefA = 12.dp.toPx().cleanDrawMetric(12f)

                    blur(radius = cleanBlur)
                    colorControls(brightness = -0.02f, contrast = 1.05f, saturation = 1.2f)
                    lens(refractionHeight = cleanRefH, refractionAmount = cleanRefA, chromaticAberration = true)
                }
            )
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.02f))
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(20.dp))
            .clickable { onItemClick(item) }
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconColor = if (item.is_dir) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f)
            val icon = when {
                item.is_dir -> Icons.Rounded.Folder
                else -> {
                    val ext = item.extension.lowercase()
                    if (ext == "mp4" || ext == "mkv" || ext == "avi" || ext == "mov") {
                        Icons.Rounded.PlayArrow
                    } else if (ext == "png" || ext == "jpg" || ext == "jpeg" || ext == "webp" || ext == "gif") {
                        Icons.Rounded.Image
                    } else {
                        Icons.Rounded.InsertDriveFile
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = if (item.is_dir) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = if (item.is_dir) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val formattedDate = remember(item.mod_time_unix) {
                        val sdf = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
                        sdf.format(Date(item.mod_time_unix * 1000))
                    }
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.4f)
                    )
                    if (!item.is_dir) {
                        Text(
                            text = "  •  ",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.3f)
                        )
                        Text(
                            text = byteCountToDisplaySize(item.size_bytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaViewerContainer(
    title: String,
    onClose: () -> Unit,
    backdrop: Backdrop,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable(enabled = false) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f)
                .align(Alignment.Center)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { RoundedCornerShape(32.dp) },
                    effects = {
                        val cleanBlur = 32.dp.toPx().cleanDrawMetric(32f)
                        val cleanRefH = 12.dp.toPx().cleanDrawMetric(12f)
                        val cleanRefA = 16.dp.toPx().cleanDrawMetric(16f)

                        blur(radius = cleanBlur)
                        colorControls(brightness = -0.05f, contrast = 1.1f, saturation = 1.3f)
                        lens(refractionHeight = cleanRefH, refractionAmount = cleanRefA, chromaticAberration = true)
                    }
                )
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White.copy(alpha = 0.03f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(32.dp))
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.White.copy(alpha = 0.05f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close viewer",
                        tint = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.2f))
                    .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    }
}

private fun byteCountToDisplaySize(bytes: Long): String {
    var b = bytes
    if (-1000 < b && b < 1000) {
        return "$b B"
    }
    val ci: CharacterIterator = StringCharacterIterator("kMGTPE")
    while (b <= -999_950 || b >= 999_950) {
        b /= 1000
        ci.next()
    }
    return String.format(Locale.US, "%.1f %cB", b / 1000.0, ci.current())
}