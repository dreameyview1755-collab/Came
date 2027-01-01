package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.HdrOn
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.core.AppScreen
import com.example.core.AspectRatioOption
import com.example.core.CameraMode
import com.example.core.FlashSetting
import com.example.core.TimerSetting
import com.example.ui.CameraViewModel
import com.example.ui.SharpScanUiState
import com.example.ui.components.CompositionGridOverlay
import com.example.ui.components.FocusReticleOverlay
import com.example.ui.components.LiveHistogramView
import com.example.ui.components.MoreModesSheet
import com.example.ui.components.PortraitStudioSheet
import com.example.ui.components.QrResultCard
import com.example.ui.components.SpiritLevelOverlay
import com.example.ui.components.StudioPillChip
import com.example.ui.components.VideoStudioSheet
import com.example.ui.components.ZoomWheel
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.GlassPanelStrong
import com.example.ui.theme.GlassSurfacePill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RecordSignalRed
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.TitaniumSilver
import com.example.ui.theme.TitaniumWhite
import java.util.Locale

@Composable
fun CameraScreen(
    state: SharpScanUiState,
    viewModel: CameraViewModel
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var viewfinderSize = remember { IntSize(1, 1) }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Minimal Flagship Top Toolbar
            TopToolbar(
                state = state,
                onFlash = viewModel::cycleFlash,
                onHdr = viewModel::toggleHdr,
                onAi = viewModel::toggleAi,
                onMotion = viewModel::toggleMotionPhoto,
                onAspect = viewModel::toggleAspectMenu,
                onTimer = viewModel::toggleTimerMenu,
                onSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                onMore = { viewModel.toggleMoreModesSheet(true) }
            )

            // Expandable Aspect Ratio / Timer quick dropdown bars
            AnimatedVisibility(visible = state.showAspectMenu) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(GlassPanelStrong)
                        .border(0.75.dp, GlassBorder, RoundedCornerShape(18.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AspectRatioOption.entries.forEach { ratio ->
                        StudioPillChip(
                            label = ratio.label,
                            selected = state.settings.aspectRatio == ratio,
                            onClick = { viewModel.setAspectRatio(ratio) },
                            testTag = "aspect_${ratio.name.lowercase()}"
                        )
                    }
                }
            }

            AnimatedVisibility(visible = state.showTimerMenu) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(GlassPanelStrong)
                        .border(0.75.dp, GlassBorder, RoundedCornerShape(18.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TimerSetting.entries.forEach { t ->
                        StudioPillChip(
                            label = t.label,
                            selected = state.settings.timer == t,
                            onClick = { viewModel.setTimer(t) },
                            testTag = "timer_${t.name.lowercase()}"
                        )
                    }
                }
            }

            // 2. Large Edge-to-Edge Live Viewfinder
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 0.dp),
                contentAlignment = Alignment.Center
            ) {
                val aspectModifier = when {
                    state.mode.isVideoBased -> Modifier.fillMaxWidth().aspectRatio(9f / 16f)
                    state.settings.aspectRatio == AspectRatioOption.RATIO_4_3 -> Modifier.fillMaxWidth().aspectRatio(3f / 4f)
                    state.settings.aspectRatio == AspectRatioOption.RATIO_16_9 -> Modifier.fillMaxWidth().aspectRatio(9f / 16f)
                    state.settings.aspectRatio == AspectRatioOption.RATIO_1_1 -> Modifier.fillMaxWidth().aspectRatio(1f)
                    state.settings.aspectRatio == AspectRatioOption.RATIO_9_16 -> Modifier.fillMaxWidth().aspectRatio(9f / 16f)
                    else -> Modifier.fillMaxSize()
                }

                Box(
                    modifier = aspectModifier
                        .clip(RoundedCornerShape(if (state.settings.aspectRatio == AspectRatioOption.FULL) 0.dp else 18.dp))
                        .background(Color.Black)
                        .onSizeChanged { viewfinderSize = it }
                        .pointerInput(state.minZoom, state.maxZoom) {
                            detectTransformGestures { _, _, zoomChange, _ ->
                                if (kotlin.math.abs(zoomChange - 1f) > 0.01f) {
                                    viewModel.setZoom(state.activeZoom * zoomChange)
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (state.settings.hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    viewModel.onPreviewTap(
                                        offset,
                                        viewfinderSize.width.toFloat(),
                                        viewfinderSize.height.toFloat(),
                                        lockAeAf = false
                                    )
                                },
                                onLongPress = { offset ->
                                    if (state.settings.hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    viewModel.onPreviewTap(
                                        offset,
                                        viewfinderSize.width.toFloat(),
                                        viewfinderSize.height.toFloat(),
                                        lockAeAf = true
                                    )
                                }
                            )
                        }
                ) {
                    val stabOff = state.stabilizationOffset
                    val stabScale = if (state.mode.isVideoBased && state.settings.videoStabilization.cropMargin > 0f) {
                        1f + state.settings.videoStabilization.cropMargin * 1.4f
                    } else 1f

                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, w: Int, h: Int) {
                                        viewModel.attachAndOpenCamera(this@apply)
                                    }

                                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, w: Int, h: Int) {
                                        viewModel.onSurfaceSizeChanged(this@apply, w, h)
                                    }

                                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (state.mode.isVideoBased) {
                                    scaleX = stabScale
                                    scaleY = stabScale
                                    translationX = stabOff.shiftXRatio * size.width
                                    translationY = stabOff.shiftYRatio * size.height
                                    rotationZ = stabOff.rotationDeg
                                }
                            }
                    )

                    // Live Portrait AI bokeh preview / Mask Diagnostic Overlay
                    val portraitOverlay = state.livePortraitBitmap
                    if (portraitOverlay != null && state.mode.isPortraitPipeline) {
                        Image(
                            bitmap = portraitOverlay.asImageBitmap(),
                            contentDescription = "Live Portrait AI Preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Shutter capture flash blink
                    if (state.showShutterFlash) {
                        Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.55f)))
                    }

                    if (state.settings.showGrid) CompositionGridOverlay()
                    if (state.settings.showLevel) SpiritLevelOverlay(state.levelRollDeg)

                    // Pro live histogram
                    if (state.mode == CameraMode.PRO || state.mode == CameraMode.PRO_VIDEO) {
                        LiveHistogramView(
                            bins = state.histogramBins,
                            iso = state.liveIso,
                            exposureNs = state.liveExposureNs,
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        )
                    }

                    // Active recording status badge
                    if (state.isRecording) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(GlassPanelStrong)
                                .border(0.75.dp, if (state.isPaused) TitaniumSilver else RecordSignalRed, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isPaused) TitaniumSilver else RecordSignalRed)
                            )
                            val mins = state.recordingSeconds / 60
                            val secs = state.recordingSeconds % 60
                            Text(
                                text = "${if (state.isPaused) "PAUSED " else ""}${String.format(Locale.ENGLISH, "%02d:%02d", mins, secs)} · ${state.settings.videoProfile.id}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = TitaniumWhite
                            )
                        }
                    }

                    // Active special mode badge (e.g. Document / Food / Super Moon / Macro)
                    if (!state.mode.isPrimary && !state.isRecording) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(GlassPanel)
                                .border(0.75.dp, GlassBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = state.mode.label.uppercase(Locale.ENGLISH),
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = TitaniumWhite
                            )
                        }
                    }

                    // Panorama stitch action chip
                    if (state.mode == CameraMode.PANORAMA && state.panoramaFrameCount > 0) {
                        StudioPillChip(
                            label = "Stitch Panorama (${state.panoramaFrameCount})",
                            selected = true,
                            onClick = viewModel::finishPanorama
                        )
                    }

                    // Time-Lapse indicator
                    if (state.isCapturingTimeLapse) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 14.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(GlassPanelStrong)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                "TIME-LAPSE · ${state.timeLapseFrameCount} frames",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = RecordSignalRed
                            )
                        }
                    }

                    // Timer countdown
                    if (state.countdownSeconds > 0) {
                        Text(
                            text = "${state.countdownSeconds}",
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 72.sp, color = TitaniumWhite)
                        )
                    }

                    // Tap to focus reticle + EV slider + AE/AF lock
                    val fPoint = state.focusPoint
                    if (fPoint != null) {
                        val cap = state.activeCameraCapability
                        val evIdx = if (state.mode.isVideoBased) state.settings.videoEvIndex else state.settings.photoEvIndex
                        FocusReticleOverlay(
                            point = fPoint,
                            locked = state.aeAfLocked,
                            evIndex = evIdx,
                            evMin = cap?.evMinIndex ?: -6,
                            evMax = cap?.evMaxIndex ?: 6,
                            evStep = cap?.evStepFloat ?: 0.333f,
                            onEvChange = { v -> if (state.mode.isVideoBased) viewModel.setVideoEv(v) else viewModel.setPhotoEv(v) },
                            onUnlock = viewModel::clearAeAfLock
                        )
                    }

                    // Offline QR scan result card
                    val qr = state.qrResult
                    if (qr != null && state.mode == CameraMode.QR_SCANNER) {
                        QrResultCard(
                            result = qr,
                            onOpenUrl = { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            onCopy = { value ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("QR Scan", value))
                            },
                            onDismiss = { viewModel.selectMode(CameraMode.QR_SCANNER) },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    // Status / error banners
                    val bannerMsg = state.errorBanner ?: state.statusBanner
                    androidx.compose.animation.AnimatedVisibility(
                        visible = bannerMsg != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
                    ) {
                        if (bannerMsg != null) {
                            val isErr = state.errorBanner != null
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GlassPanelStrong)
                                    .border(0.75.dp, if (isErr) StatusError else GlassBorder, RoundedCornerShape(14.dp))
                                    .clickable { viewModel.dismissBanner() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = bannerMsg,
                                    style = MaterialTheme.typography.bodySmall.copy(color = if (isErr) StatusError else StatusHealthy)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Lower Floating Controls Deck (Zoom Wheel + Collapsible Studio + Mode Carousel + Shutter)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianVoid)
                    .padding(top = 8.dp, bottom = 10.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Mode-specific collapsible studio panels
                when {
                    state.mode.isPortraitPipeline -> {
                        PortraitStudioSheet(
                            settings = state.settings,
                            expanded = state.portraitPanelExpanded,
                            activeTab = state.activePortraitTab,
                            lastModelUsed = state.lastMaskModelUsed,
                            lastInferenceMs = state.lastMaskInferenceMs,
                            onToggleExpanded = viewModel::togglePortraitPanel,
                            onSelectTab = viewModel::selectPortraitTab,
                            onBokehStrength = viewModel::setBokehStrength,
                            onBokehStyle = viewModel::setBokehStyle,
                            onAperture = viewModel::setAperture,
                            onSkinTone = viewModel::setSkinTone,
                            onLighting = viewModel::setPortraitLighting,
                            onQuality = viewModel::setPortraitQuality,
                            onDiagnosticView = viewModel::setDiagnosticView,
                            onUpdateSettings = viewModel::updateSettings
                        )
                    }
                    state.mode.isVideoBased -> {
                        VideoStudioSheet(
                            settings = state.settings,
                            capability = state.activeCameraCapability,
                            stabilizationStatus = state.stabilizationOffset.status,
                            expanded = state.videoPanelExpanded,
                            activeTab = state.activeVideoTab,
                            onToggleExpanded = viewModel::toggleVideoPanel,
                            onSelectTab = viewModel::selectVideoTab,
                            onSelectProfile = viewModel::setVideoProfile,
                            onSelectStabilization = viewModel::setStabilization,
                            onSetVideoEv = viewModel::setVideoEv,
                            onSetVideoWb = viewModel::setVideoWb,
                            onSetVideoKelvin = viewModel::setVideoKelvin,
                            onSetVideoColor = { viewModel.setColorProfile(true, it) },
                            onSetVideoNr = { viewModel.setNoiseReduction(true, it) },
                            onUpdateSettings = viewModel::updateSettings
                        )
                    }
                    state.mode == CameraMode.PRO -> {
                        com.example.ui.components.ProControlsBar(
                            activeTab = state.activeProTab,
                            settings = state.settings,
                            capability = state.activeCameraCapability,
                            manualIso = state.manualIso,
                            manualShutterNs = state.manualShutterNs,
                            manualFocusDiopters = state.manualFocusDiopters,
                            onSelectTab = viewModel::selectProTab,
                            onIso = viewModel::setManualIso,
                            onShutter = viewModel::setManualShutter,
                            onEv = viewModel::setPhotoEv,
                            onFocus = viewModel::setManualFocus,
                            onWb = viewModel::setPhotoWb,
                            onKelvin = viewModel::setPhotoKelvin,
                            onMetering = viewModel::setMetering
                        )
                    }
                }

                // Smooth interactive press-and-drag zoom wheel
                ZoomWheel(
                    currentZoom = state.activeZoom,
                    minZoom = state.minZoom,
                    maxZoom = state.maxZoom,
                    hasTrueUltrawide = state.hasTrueUltrawide,
                    maxHardwareZoom = state.activeCameraCapability?.maxHardwareZoomRatio ?: 1f,
                    hapticsEnabled = state.settings.hapticsEnabled,
                    onZoomChange = viewModel::setZoom
                )

                // Camera Mode Carousel: NIGHT | PORTRAIT | PHOTO | VIDEO | PRO | MORE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CameraMode.primaryCarousel.forEach { mode ->
                        val selected = state.mode == mode
                        Column(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    if (state.settings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectMode(mode)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("mode_tab_${mode.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = 1.0.sp,
                                color = if (selected) TitaniumWhite else CoolSlate
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 16.dp else 0.dp)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(if (selected) TitaniumWhite else Color.Transparent)
                            )
                        }
                    }
                    Text(
                        text = "MORE",
                        fontSize = 12.sp,
                        fontWeight = if (!state.mode.isPrimary) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 1.0.sp,
                        color = if (!state.mode.isPrimary) TitaniumWhite else CoolSlate,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { viewModel.toggleMoreModesSheet(true) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("mode_tab_more")
                    )
                }

                // Bottom Action Row: Gallery Thumbnail | Shutter / Record | Switch Lens
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left: Gallery preview (or Pause/Resume while recording)
                    if (state.isRecording) {
                        IconButton(
                            onClick = viewModel::togglePauseRecording,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(GlassSurfacePill)
                                .border(1.dp, GlassBorder, CircleShape)
                                .testTag("video_pause_btn")
                        ) {
                            Icon(
                                if (state.isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                contentDescription = if (state.isPaused) "Resume recording" else "Pause recording",
                                tint = TitaniumWhite
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(GlassSurfacePill)
                                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                                .clickable { viewModel.navigateTo(AppScreen.GALLERY) }
                                .testTag("open_gallery_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            val thumb = state.latestThumbnail
                            if (thumb != null) {
                                AsyncImage(
                                    model = thumb.uri,
                                    contentDescription = "Latest capture",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Open Gallery", tint = TitaniumSilver)
                            }
                        }
                    }

                    // Center: Sculpted Shutter / Video Record Button
                    val isVideoShutter = state.mode.isVideoBased || state.mode == CameraMode.TIME_LAPSE
                    val outerRingColor = if (isVideoShutter && state.isRecording) RecordSignalRed else TitaniumWhite
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .clip(CircleShape)
                            .border(3.dp, outerRingColor, CircleShape)
                            .padding(6.dp)
                            .clickable {
                                if (state.settings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.onShutterPressed()
                            }
                            .testTag("shutter_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        val innerShape = if (state.isRecording || state.isCapturingTimeLapse) RoundedCornerShape(10.dp) else CircleShape
                        val innerSize = if (state.isRecording || state.isCapturingTimeLapse) 30.dp else 58.dp
                        val innerColor = when {
                            isVideoShutter -> RecordSignalRed
                            state.isCapturing -> CoolSlate
                            else -> TitaniumWhite
                        }
                        Box(
                            modifier = Modifier
                                .size(innerSize)
                                .clip(innerShape)
                                .background(innerColor)
                        )
                    }

                    // Right: Switch Camera (or Still Snapshot during video recording)
                    if (state.isRecording) {
                        IconButton(
                            onClick = viewModel::captureVideoSnapshot,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(GlassSurfacePill)
                                .border(1.dp, GlassBorder, CircleShape)
                                .testTag("video_snapshot_btn")
                        ) {
                            Icon(Icons.Outlined.CameraAlt, contentDescription = "Take snapshot while recording", tint = TitaniumWhite)
                        }
                    } else {
                        IconButton(
                            onClick = viewModel::switchLens,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(GlassSurfacePill)
                                .border(1.dp, GlassBorder, CircleShape)
                                .testTag("switch_camera_btn")
                        ) {
                            Icon(Icons.Outlined.Cameraswitch, contentDescription = "Switch front and rear camera", tint = TitaniumWhite)
                        }
                    }
                }
            }
        }

        // More Modes Bottom Sheet
        if (state.showMoreModesSheet) {
            MoreModesSheet(
                currentMode = state.mode,
                onSelectMode = viewModel::selectMode,
                onDismiss = { viewModel.toggleMoreModesSheet(false) }
            )
        }
    }
}

@Composable
private fun TopToolbar(
    state: SharpScanUiState,
    onFlash: () -> Unit,
    onHdr: () -> Unit,
    onAi: () -> Unit,
    onMotion: () -> Unit,
    onAspect: () -> Unit,
    onTimer: () -> Unit,
    onSettings: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onFlash, modifier = Modifier.testTag("top_flash_btn")) {
            val icon = when (state.flash) {
                FlashSetting.OFF -> Icons.Outlined.FlashOff
                FlashSetting.AUTO -> Icons.Outlined.FlashAuto
                FlashSetting.ON -> Icons.Outlined.FlashOn
                FlashSetting.TORCH -> Icons.Outlined.FlashlightOn
            }
            Icon(icon, contentDescription = "Flash ${state.flash.label}", tint = if (state.flash == FlashSetting.OFF) CoolSlate else TitaniumWhite, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onHdr, modifier = Modifier.testTag("top_hdr_btn")) {
            Icon(Icons.Outlined.HdrOn, contentDescription = "HDR", tint = if (state.settings.hdrEnabled) TitaniumWhite else CoolSlate, modifier = Modifier.size(21.dp))
        }
        IconButton(onClick = onAi, modifier = Modifier.testTag("top_ai_btn")) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = "AI Optimization", tint = if (state.settings.aiOptimization) TitaniumWhite else CoolSlate, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onMotion, modifier = Modifier.testTag("top_motion_btn")) {
            Icon(Icons.Outlined.MotionPhotosOn, contentDescription = "Motion Photo", tint = if (state.settings.motionPhotoEnabled) TitaniumWhite else CoolSlate, modifier = Modifier.size(19.dp))
        }
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onAspect() }
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("top_aspect_btn"),
            contentAlignment = Alignment.Center
        ) {
            Text(state.settings.aspectRatio.label, fontFamily = MonoFontFamily, fontSize = 11.sp, color = TitaniumWhite)
        }
        IconButton(onClick = onTimer, modifier = Modifier.testTag("top_timer_btn")) {
            Icon(Icons.Outlined.Timer, contentDescription = "Timer", tint = if (state.settings.timer != TimerSetting.OFF) TitaniumWhite else CoolSlate, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onSettings, modifier = Modifier.testTag("top_settings_btn")) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = TitaniumWhite, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onMore, modifier = Modifier.testTag("top_more_btn")) {
            Icon(Icons.Outlined.MoreHoriz, contentDescription = "More modes", tint = TitaniumSilver, modifier = Modifier.size(20.dp))
        }
    }
}
