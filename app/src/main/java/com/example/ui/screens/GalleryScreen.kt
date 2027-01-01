package com.example.ui.screens

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.core.AppScreen
import com.example.core.GalleryAlbum
import com.example.core.MediaEntry
import com.example.ui.CameraViewModel
import com.example.ui.SharpScanUiState
import com.example.ui.components.StudioPillChip
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanelStrong
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RecordSignalRed
import com.example.ui.theme.TitaniumSilver
import com.example.ui.theme.TitaniumWhite
import java.util.Locale

@Composable
fun GalleryScreen(
    state: SharpScanUiState,
    viewModel: CameraViewModel
) {
    val selected = state.selectedMedia
    BackHandler {
        if (selected != null) viewModel.openMediaDetail(null)
        else viewModel.navigateTo(AppScreen.CAMERA)
    }

    val filtered = state.mediaEntries.filter { entry ->
        when (state.selectedAlbum) {
            GalleryAlbum.ALL -> true
            GalleryAlbum.PHOTOS -> !entry.isVideo
            GalleryAlbum.VIDEOS -> entry.isVideo
            GalleryAlbum.PORTRAITS -> entry.displayName.contains("PORTRAIT", ignoreCase = true)
            GalleryAlbum.CINEMATIC -> entry.displayName.contains("CINEMATIC", ignoreCase = true)
            GalleryAlbum.NIGHT -> entry.displayName.contains("NIGHT", ignoreCase = true) || entry.displayName.contains("LONGEXP", ignoreCase = true)
            GalleryAlbum.FAVORITES -> entry.isFavorite
        }
    }

    if (selected != null) {
        MediaDetailViewer(
            entry = selected,
            state = state,
            onClose = { viewModel.openMediaDetail(null) },
            onFavorite = { viewModel.toggleFavorite(selected) },
            onShare = { viewModel.shareMedia(selected) },
            onDelete = { viewModel.deleteMedia(selected) }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.navigateTo(AppScreen.CAMERA) }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = TitaniumWhite)
            }
            Text("Sharp Scan Gallery", style = MaterialTheme.typography.titleLarge)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GalleryAlbum.entries.forEach { album ->
                StudioPillChip(
                    label = album.label,
                    selected = album == state.selectedAlbum,
                    onClick = { viewModel.selectAlbum(album) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No captures yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Photos, portraits, and videos captured with Sharp Scan save directly to Android MediaStore and appear here.",
                        style = MaterialTheme.typography.bodySmall.copy(color = CoolSlate),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { "${it.isVideo}_${it.id}" }) { entry ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(0.5.dp, GlassBorder, RoundedCornerShape(10.dp))
                            .clickable { viewModel.openMediaDetail(entry) }
                    ) {
                        AsyncImage(
                            model = entry.uri,
                            contentDescription = entry.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (entry.isVideo) {
                            Icon(
                                Icons.Outlined.PlayCircleOutline,
                                contentDescription = "Video",
                                tint = TitaniumWhite,
                                modifier = Modifier.align(Alignment.Center).size(28.dp)
                            )
                            Text(
                                text = String.format(Locale.ENGLISH, "%.0fs", entry.durationMs / 1000f),
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = TitaniumWhite,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(GlassPanelStrong)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                        if (entry.isFavorite) {
                            Icon(
                                Icons.Filled.Favorite,
                                contentDescription = "Favorite",
                                tint = RecordSignalRed,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaDetailViewer(
    entry: MediaEntry,
    state: SharpScanUiState,
    onClose: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val meta = state.selectedMetadata
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = TitaniumWhite)
            }
            Text(entry.displayName.take(26), style = MaterialTheme.typography.labelMedium)
            Row {
                IconButton(onClick = onFavorite) {
                    Icon(
                        if (entry.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (entry.isFavorite) RecordSignalRed else TitaniumWhite
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share", tint = TitaniumWhite)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = TitaniumSilver)
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (entry.isVideo) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(entry.uri)
                            setOnPreparedListener { mp -> mp.isLooping = true; start() }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AsyncImage(
                    model = entry.uri,
                    contentDescription = entry.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (meta != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(GlassPanelStrong)
                    .border(0.75.dp, GlassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("${meta.resolution}  ·  ${meta.fileSize}  ·  ${meta.capturedDate}", style = MaterialTheme.typography.labelMedium)
                val extra = if (entry.isVideo) {
                    "Duration ${meta.duration}  ·  FPS ${meta.focalLength}  ·  ${meta.cameraModel}"
                } else {
                    "${meta.cameraModel}  ·  ${meta.focalLength}  ·  ${meta.exposure}  ·  ${meta.iso}"
                }
                Text(extra, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
