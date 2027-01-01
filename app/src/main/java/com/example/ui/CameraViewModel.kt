package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.media.MediaActionSound
import android.view.TextureView
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BokehOpticalRenderer
import com.example.ai.ComputationalPhotoPipeline
import com.example.ai.OfflineModelRegistry
import com.example.ai.PortraitRenderConfig
import com.example.ai.PortraitSegmentationPipeline
import com.example.ai.QrCodeScannerEngine
import com.example.core.ApertureStop
import com.example.core.AppScreen
import com.example.core.AspectRatioOption
import com.example.core.BokehStrengthLevel
import com.example.core.BokehStyle
import com.example.core.CameraCapabilityDetail
import com.example.core.CameraHardwareReport
import com.example.core.CameraLensFacing
import com.example.core.CameraMode
import com.example.core.ColorProfile
import com.example.core.FlashSetting
import com.example.core.GalleryAlbum
import com.example.core.MediaEntry
import com.example.core.MediaGalleryStore
import com.example.core.MediaMetadataDetails
import com.example.core.MeteringMode
import com.example.core.NoiseReductionLevel
import com.example.core.OfflineModelInfo
import com.example.core.PortraitDiagnosticView
import com.example.core.PortraitLighting
import com.example.core.PortraitQuality
import com.example.core.PortraitTab
import com.example.core.ProTab
import com.example.core.QrScanResult
import com.example.core.SharpScanPreferences
import com.example.core.SharpScanSettings
import com.example.core.SkinToneMode
import com.example.core.StabilizationMode
import com.example.core.StabilizationOffset
import com.example.core.TimerSetting
import com.example.core.VideoBitrateQuality
import com.example.core.VideoProfile
import com.example.core.VideoStudioTab
import com.example.core.WhiteBalanceMode
import com.example.hardware.CameraSessionController
import com.example.hardware.DeviceCompatibilityAuditor
import com.example.hardware.MotionStabilizerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SharpScanUiState(
    val screen: AppScreen = AppScreen.CAMERA,
    val hasCameraPermission: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val mode: CameraMode = CameraMode.PHOTO,
    val lensFacing: CameraLensFacing = CameraLensFacing.REAR,
    val settings: SharpScanSettings = SharpScanSettings(),
    val flash: FlashSetting = FlashSetting.OFF,

    // Independent Photo & Video runtime zoom + focus
    val photoZoom: Float = 1.0f,
    val videoZoom: Float = 1.0f,
    val manualIso: Int? = null,
    val manualShutterNs: Long? = null,
    val manualFocusDiopters: Float? = null,

    // Live UI state
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val recordingSeconds: Int = 0,
    val isCapturing: Boolean = false,
    val countdownSeconds: Int = 0,
    val statusBanner: String? = null,
    val errorBanner: String? = null,
    val showShutterFlash: Boolean = false,

    // Tap to focus & AE/AF Lock
    val focusPoint: Offset? = null,
    val aeAfLocked: Boolean = false,
    val focusSucceeded: Boolean? = null,

    // Panels & sheets
    val portraitPanelExpanded: Boolean = false,
    val activePortraitTab: PortraitTab = PortraitTab.BOKEH,
    val videoPanelExpanded: Boolean = false,
    val activeVideoTab: VideoStudioTab = VideoStudioTab.FORMAT,
    val activeProTab: ProTab = ProTab.ISO,
    val showMoreModesSheet: Boolean = false,
    val showTimerMenu: Boolean = false,
    val showAspectMenu: Boolean = false,

    // Live preview overlays
    val livePortraitBitmap: Bitmap? = null,
    val lastMaskModelUsed: String = "—",
    val lastMaskInferenceMs: Long = 0L,
    val lastSubjectCoverage: Float = 0f,
    val histogramBins: IntArray = IntArray(32),
    val liveIso: Int = 100,
    val liveExposureNs: Long = 16_666_666L,
    val liveEvIndex: Int = 0,
    val levelRollDeg: Float = 0f,
    val stabilizationOffset: StabilizationOffset = StabilizationOffset(),
    val qrResult: QrScanResult? = null,

    // Panorama & Time-lapse progress
    val panoramaFrameCount: Int = 0,
    val isCapturingTimeLapse: Boolean = false,
    val timeLapseFrameCount: Int = 0,

    // Diagnostics & Offline AI
    val hardwareReport: CameraHardwareReport? = null,
    val offlineModels: List<OfflineModelInfo> = emptyList(),

    // Gallery
    val mediaEntries: List<MediaEntry> = emptyList(),
    val selectedAlbum: GalleryAlbum = GalleryAlbum.ALL,
    val selectedMedia: MediaEntry? = null,
    val selectedMetadata: MediaMetadataDetails? = null,
    val favoriteIds: Set<String> = emptySet()
) {
    val activeZoom: Float get() = if (mode.isVideoBased) videoZoom else photoZoom
    val activeCameraCapability: CameraCapabilityDetail?
        get() = hardwareReport?.cameras?.firstOrNull {
            it.lensFacing == lensFacing
        } ?: hardwareReport?.cameras?.firstOrNull()
    val hasTrueUltrawide: Boolean get() = activeCameraCapability?.hasTrueUltrawide == true
    val minZoom: Float get() = if (hasTrueUltrawide) 0.6f else 1.0f
    val maxZoom: Float get() = (activeCameraCapability?.maxDigitalZoomRatio ?: 20f).coerceAtLeast(20f)
    val latestThumbnail: MediaEntry? get() = mediaEntries.firstOrNull()
}

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = SharpScanPreferences(application)
    private val galleryStore = MediaGalleryStore(application)
    private val auditor = DeviceCompatibilityAuditor(application)
    private val stabilizer = MotionStabilizerEngine(application)
    private val cameraController = CameraSessionController(application)
    private val modelRegistry = OfflineModelRegistry(application)
    private val portraitPipeline = PortraitSegmentationPipeline(modelRegistry)
    private val qrEngine = QrCodeScannerEngine()
    private val shutterSound = runCatching { MediaActionSound() }.getOrNull()

    private val _uiState = MutableStateFlow(SharpScanUiState())
    val uiState: StateFlow<SharpScanUiState> = _uiState.asStateFlow()

    private var activeTextureView: TextureView? = null
    private var liveFrameLoopJob: Job? = null
    private var recordTimerJob: Job? = null
    private var focusHideJob: Job? = null
    private var bannerHideJob: Job? = null
    private var timeLapseJob: Job? = null

    private val panoramaFrames = mutableListOf<Bitmap>()
    private val timeLapseFrames = mutableListOf<Bitmap>()

    init {
        viewModelScope.launch {
            val saved = prefs.settingsFlow.first()
            val favs = prefs.favoritesFlow.first()
            _uiState.update { it.copy(settings = saved, favoriteIds = favs) }
            stabilizer.setMode(saved.videoStabilization)
            runHardwareAudit()
            modelRegistry.initializeModels(saved.preferGpuAcceleration)
            refreshGallery()
        }

        viewModelScope.launch {
            modelRegistry.models.collect { list ->
                _uiState.update { it.copy(offlineModels = list) }
            }
        }
        viewModelScope.launch {
            stabilizer.offset.collect { off ->
                _uiState.update { it.copy(stabilizationOffset = off) }
            }
        }
        viewModelScope.launch {
            stabilizer.levelRollDeg.collect { roll ->
                _uiState.update { it.copy(levelRollDeg = roll) }
            }
        }

        cameraController.onError = { msg -> showError(msg) }
        cameraController.onFocusResult = { ok ->
            _uiState.update { it.copy(focusSucceeded = ok) }
        }
        cameraController.onExposureStats = { iso, exp, ev ->
            _uiState.update { it.copy(liveIso = iso, liveExposureNs = exp, liveEvIndex = ev) }
        }
        cameraController.onRecordingStateChanged = { rec, paused ->
            _uiState.update { it.copy(isRecording = rec, isPaused = paused) }
            if (rec) startRecordTimer() else stopRecordTimer()
        }
    }

    fun runHardwareAudit() {
        viewModelScope.launch(Dispatchers.IO) {
            val report = auditor.runAudit()
            _uiState.update { state ->
                val safeProfile = if (report.cameras.firstOrNull { it.cameraId == report.recommendedRearCameraId }
                        ?.supportedVideoProfiles?.contains(state.settings.videoProfile) == true
                ) {
                    state.settings.videoProfile
                } else {
                    report.cameras.firstOrNull { it.cameraId == report.recommendedRearCameraId }
                        ?.supportedVideoProfiles?.firstOrNull() ?: state.settings.videoProfile
                }
                state.copy(
                    hardwareReport = report,
                    settings = state.settings.copy(videoProfile = safeProfile)
                )
            }
        }
    }

    fun setPermissions(cameraGranted: Boolean, audioGranted: Boolean) {
        _uiState.update { it.copy(hasCameraPermission = cameraGranted, hasAudioPermission = audioGranted) }
        if (cameraGranted) {
            activeTextureView?.let { attachAndOpenCamera(it) }
        }
    }

    fun attachAndOpenCamera(textureView: TextureView) {
        activeTextureView = textureView
        if (!_uiState.value.hasCameraPermission) return
        val s = _uiState.value
        val camId = resolveCameraId(s.lensFacing)
        stabilizer.start()
        cameraController.openCamera(
            cameraId = camId,
            textureView = textureView,
            mode = s.mode,
            settings = s.settings,
            zoom = s.activeZoom,
            flash = s.flash
        )
        startLiveAnalyzerLoop()
    }

    fun onSurfaceSizeChanged(textureView: TextureView, width: Int, height: Int) {
        cameraController.applyCenterCropTransform(textureView, width, height)
    }

    fun onLifecyclePause() {
        stopLiveAnalyzerLoop()
        stabilizer.stop()
        cameraController.closeCamera()
    }

    fun onLifecycleResume() {
        if (_uiState.value.hasCameraPermission && _uiState.value.screen == AppScreen.CAMERA) {
            activeTextureView?.let { attachAndOpenCamera(it) }
        }
    }

    private fun resolveCameraId(facing: CameraLensFacing): String {
        val rep = _uiState.value.hardwareReport
        return when (facing) {
            CameraLensFacing.REAR -> rep?.recommendedRearCameraId ?: "0"
            CameraLensFacing.FRONT -> rep?.recommendedFrontCameraId ?: rep?.recommendedRearCameraId ?: "1"
        }
    }

    fun navigateTo(screen: AppScreen) {
        _uiState.update { it.copy(screen = screen) }
        if (screen == AppScreen.GALLERY) refreshGallery()
        if (screen == AppScreen.DIAGNOSTICS) runHardwareAudit()
        if (screen == AppScreen.CAMERA && _uiState.value.hasCameraPermission) {
            activeTextureView?.let { attachAndOpenCamera(it) }
        }
    }

    fun switchLens() {
        if (_uiState.value.isRecording) return
        val next = if (_uiState.value.lensFacing == CameraLensFacing.REAR) CameraLensFacing.FRONT else CameraLensFacing.REAR
        portraitPipeline.resetTemporalState()
        _uiState.update {
            it.copy(
                lensFacing = next,
                livePortraitBitmap = null,
                photoZoom = 1.0f,
                videoZoom = 1.0f,
                aeAfLocked = false
            )
        }
        activeTextureView?.let { attachAndOpenCamera(it) }
    }

    fun selectMode(mode: CameraMode) {
        if (_uiState.value.isRecording) return
        portraitPipeline.resetTemporalState()
        val autoAperture = if (mode == CameraMode.GROUP_PORTRAIT) ApertureStop.F2_8 else _uiState.value.settings.apertureStop
        val updatedSettings = _uiState.value.settings.copy(apertureStop = autoAperture)
        _uiState.update {
            it.copy(
                mode = mode,
                settings = updatedSettings,
                showMoreModesSheet = false,
                aeAfLocked = false,
                qrResult = null,
                livePortraitBitmap = if (mode.isPortraitPipeline) it.livePortraitBitmap else null,
                portraitPanelExpanded = false,
                videoPanelExpanded = false
            )
        }
        if (mode == CameraMode.SLOW_MOTION) {
            val cap = _uiState.value.activeCameraCapability
            val high60 = cap?.supportedVideoProfiles?.firstOrNull { it.fps >= 60 }
            if (high60 == null) {
                showBanner("Slow Motion: 60fps not exposed by this camera hardware.")
            } else {
                updateSettings { it.copy(videoProfile = high60) }
                showBanner("Slow Motion ready at ${high60.label}.")
            }
        } else if (mode == CameraMode.MACRO) {
            showBanner("Macro: Using main lens minimum focus distance (no dedicated macro lens).")
        }
        pushCameraParams()
    }

    fun cycleFlash() {
        val next = when (_uiState.value.flash) {
            FlashSetting.OFF -> FlashSetting.AUTO
            FlashSetting.AUTO -> FlashSetting.ON
            FlashSetting.ON -> FlashSetting.TORCH
            FlashSetting.TORCH -> FlashSetting.OFF
        }
        _uiState.update { it.copy(flash = next) }
        pushCameraParams()
    }

    fun toggleHdr() = updateSettings { it.copy(hdrEnabled = !it.hdrEnabled) }
    fun toggleAi() = updateSettings { it.copy(aiOptimization = !it.aiOptimization) }
    fun toggleMotionPhoto() = updateSettings { it.copy(motionPhotoEnabled = !it.motionPhotoEnabled) }
    fun toggleTimerMenu() = _uiState.update { it.copy(showTimerMenu = !it.showTimerMenu, showAspectMenu = false) }
    fun toggleAspectMenu() = _uiState.update { it.copy(showAspectMenu = !it.showAspectMenu, showTimerMenu = false) }
    fun toggleMoreModesSheet(open: Boolean) = _uiState.update { it.copy(showMoreModesSheet = open) }
    fun togglePortraitPanel() = _uiState.update { it.copy(portraitPanelExpanded = !it.portraitPanelExpanded) }
    fun selectPortraitTab(tab: PortraitTab) = _uiState.update { it.copy(activePortraitTab = tab) }
    fun toggleVideoPanel() = _uiState.update { it.copy(videoPanelExpanded = !it.videoPanelExpanded) }
    fun selectVideoTab(tab: VideoStudioTab) = _uiState.update { it.copy(activeVideoTab = tab) }
    fun selectProTab(tab: ProTab) = _uiState.update { it.copy(activeProTab = tab) }

    fun setTimer(timer: TimerSetting) {
        updateSettings { it.copy(timer = timer) }
        _uiState.update { it.copy(showTimerMenu = false) }
    }

    fun setAspectRatio(ratio: AspectRatioOption) {
        updateSettings { it.copy(aspectRatio = ratio) }
        _uiState.update { it.copy(showAspectMenu = false) }
        activeTextureView?.let { tex ->
            cameraController.applyCenterCropTransform(tex, tex.width, tex.height)
        }
    }

    fun setZoom(rawZoom: Float) {
        val s = _uiState.value
        val clamped = rawZoom.coerceIn(s.minZoom, s.maxZoom)
        if (s.mode.isVideoBased) {
            _uiState.update { it.copy(videoZoom = clamped) }
        } else {
            _uiState.update { it.copy(photoZoom = clamped) }
        }
        cameraController.setZoomSmooth(clamped)
    }

    fun onPreviewTap(offset: Offset, viewW: Float, viewH: Float, lockAeAf: Boolean) {
        _uiState.update { it.copy(focusPoint = offset, aeAfLocked = lockAeAf, focusSucceeded = null) }
        cameraController.triggerTapToFocus(offset.x, offset.y, viewW, viewH, lockAeAf)
        focusHideJob?.cancel()
        if (!lockAeAf) {
            focusHideJob = viewModelScope.launch {
                delay(2800)
                _uiState.update { if (!it.aeAfLocked) it.copy(focusPoint = null) else it }
            }
        }
    }

    fun clearAeAfLock() {
        _uiState.update { it.copy(aeAfLocked = false, focusPoint = null) }
        cameraController.clearAeAfLock()
    }

    fun setPhotoEv(evIndex: Int) = updateSettings { it.copy(photoEvIndex = evIndex) }
    fun setVideoEv(evIndex: Int) = updateSettings { it.copy(videoEvIndex = evIndex) }
    fun setPhotoWb(mode: WhiteBalanceMode) = updateSettings { it.copy(photoWbMode = mode) }
    fun setPhotoKelvin(k: Int) = updateSettings { it.copy(photoWbMode = WhiteBalanceMode.KELVIN, photoKelvin = k.coerceIn(2000, 10000)) }
    fun setVideoWb(mode: WhiteBalanceMode) = updateSettings { it.copy(videoWbMode = mode) }
    fun setVideoKelvin(k: Int) = updateSettings { it.copy(videoWbMode = WhiteBalanceMode.KELVIN, videoKelvin = k.coerceIn(2000, 10000)) }
    fun setMetering(m: MeteringMode) = updateSettings { it.copy(photoMetering = m) }
    fun setColorProfile(isVideo: Boolean, p: ColorProfile) = updateSettings {
        if (isVideo) it.copy(videoColorProfile = p) else it.copy(photoColorProfile = p)
    }
    fun setNoiseReduction(isVideo: Boolean, n: NoiseReductionLevel) = updateSettings {
        if (isVideo) it.copy(videoNoiseReduction = n) else it.copy(photoNoiseReduction = n)
    }

    fun setVideoProfile(profile: VideoProfile) {
        val cap = _uiState.value.activeCameraCapability
        val supported = cap?.supportedVideoProfiles?.contains(profile) ?: true
        if (!supported) {
            val reason = cap?.unsupportedVideoReasons?.get(profile) ?: "Unsupported by this sensor/encoder."
            showError("${profile.label} unavailable: $reason (not silently downgraded).")
            return
        }
        updateSettings { it.copy(videoProfile = profile) }
        showBanner("Selected ${profile.label}.")
    }

    fun setStabilization(mode: StabilizationMode) {
        stabilizer.setMode(mode)
        updateSettings { it.copy(videoStabilization = mode) }
    }

    fun setBokehStrength(s: BokehStrengthLevel) = updateSettings { it.copy(bokehStrength = s) }
    fun setBokehStyle(style: BokehStyle) = updateSettings { it.copy(bokehStyle = style) }
    fun setAperture(stop: ApertureStop) = updateSettings { it.copy(apertureStop = stop) }
    fun setSkinTone(mode: SkinToneMode) = updateSettings { it.copy(skinToneMode = mode) }
    fun setPortraitLighting(lighting: PortraitLighting) = updateSettings { it.copy(portraitLighting = lighting) }
    fun setPortraitQuality(q: PortraitQuality) = updateSettings { it.copy(portraitQuality = q) }
    fun setDiagnosticView(v: PortraitDiagnosticView) = _uiState.update { it.copy(settings = it.settings.copy(portraitDiagnosticView = v)) }

    fun setManualIso(iso: Int?) {
        _uiState.update { it.copy(manualIso = iso) }
        pushCameraParams()
    }

    fun setManualShutter(ns: Long?) {
        _uiState.update { it.copy(manualShutterNs = ns) }
        pushCameraParams()
    }

    fun setManualFocus(diopters: Float?) {
        _uiState.update { it.copy(manualFocusDiopters = diopters) }
        pushCameraParams()
    }

    fun updateSettings(transform: (SharpScanSettings) -> SharpScanSettings) {
        val next = transform(_uiState.value.settings)
        _uiState.update { it.copy(settings = next) }
        stabilizer.setMode(next.videoStabilization)
        viewModelScope.launch { prefs.saveSettings(next) }
        pushCameraParams()
    }

    private fun pushCameraParams() {
        val s = _uiState.value
        cameraController.updateParameters(
            mode = s.mode,
            settings = s.settings,
            zoom = s.activeZoom,
            flash = s.flash,
            iso = s.manualIso,
            shutterNs = s.manualShutterNs,
            focusDiopters = s.manualFocusDiopters
        )
    }

    fun onShutterPressed() {
        val s = _uiState.value
        if (s.mode.isVideoBased) {
            toggleVideoRecording()
            return
        }
        if (s.mode == CameraMode.TIME_LAPSE) {
            toggleTimeLapse()
            return
        }
        if (s.isCapturing || s.countdownSeconds > 0) return

        val timerSec = s.settings.timer.seconds
        if (timerSec > 0) {
            viewModelScope.launch {
                for (rem in timerSec downTo 1) {
                    _uiState.update { it.copy(countdownSeconds = rem) }
                    delay(1000)
                }
                _uiState.update { it.copy(countdownSeconds = 0) }
                executeStillCapture()
            }
        } else {
            executeStillCapture()
        }
    }

    private fun executeStillCapture() {
        val s = _uiState.value
        if (s.settings.shutterSound) {
            runCatching { shutterSound?.play(MediaActionSound.SHUTTER_CLICK) }
        }
        _uiState.update { it.copy(isCapturing = true, showShutterFlash = true) }
        viewModelScope.launch { delay(90); _uiState.update { it.copy(showShutterFlash = false) } }

        if (s.mode == CameraMode.PANORAMA) {
            cameraController.captureStill(onPhotoReady = { bmp, _, _ ->
                if (bmp != null) {
                    panoramaFrames.add(bmp)
                    _uiState.update { it.copy(isCapturing = false, panoramaFrameCount = panoramaFrames.size) }
                    showBanner("Panorama frame ${panoramaFrames.size} added. Tap Finish to stitch.")
                } else {
                    _uiState.update { it.copy(isCapturing = false) }
                }
            })
            return
        }

        if (s.mode == CameraMode.NIGHT || s.mode == CameraMode.LONG_EXPOSURE) {
            val framesToTake = if (s.mode == CameraMode.LONG_EXPOSURE) 4 else 3
            captureAndStackFrames(framesToTake, s)
            return
        }

        cameraController.captureStill(
            onPhotoReady = { rawBitmap, _, _ ->
                viewModelScope.launch(Dispatchers.Default) {
                    if (rawBitmap == null) {
                        _uiState.update { it.copy(isCapturing = false) }
                        showError("Capture failed — please try again.")
                        return@launch
                    }
                    val processed = processCapturedBitmap(rawBitmap, s)
                    val tag = when {
                        s.mode.isPortraitPipeline -> "PORTRAIT"
                        s.mode == CameraMode.NIGHT -> "NIGHT"
                        s.mode == CameraMode.FOOD -> "FOOD"
                        s.mode == CameraMode.DOCUMENT_SCANNER -> "DOC"
                        s.mode == CameraMode.SUPER_MOON -> "MOON"
                        else -> "PHOTO"
                    }
                    val uri = galleryStore.saveJpegBitmap(processed, tag, s.settings.jpegQuality, s.settings.saveSubfolder)
                    if (processed !== rawBitmap) processed.recycle()
                    rawBitmap.recycle()
                    _uiState.update { it.copy(isCapturing = false) }
                    if (uri != null) {
                        showBanner("$tag saved to Gallery.")
                        refreshGallery()
                    } else {
                        showError("Could not save image to MediaStore.")
                    }
                }
            },
            onRawReady = { dngBytes ->
                if (dngBytes != null) {
                    viewModelScope.launch {
                        galleryStore.saveRawBytes(dngBytes, "dng", "image/x-adobe-dng", "RAW", s.settings.saveSubfolder)
                        showBanner("RAW DNG saved alongside JPEG.")
                    }
                }
            }
        )
    }

    private fun captureAndStackFrames(count: Int, s: SharpScanUiState) {
        val frames = mutableListOf<Bitmap>()
        fun takeNext(index: Int) {
            if (index >= count) {
                viewModelScope.launch(Dispatchers.Default) {
                    val stacked = ComputationalPhotoPipeline.stackNightFrames(frames)
                    val cropped = ComputationalPhotoPipeline.cropToAspectRatio(stacked, s.settings.aspectRatio)
                    val graded = ComputationalPhotoPipeline.applyColorProfile(cropped, s.settings.photoColorProfile)
                    val tag = if (s.mode == CameraMode.LONG_EXPOSURE) "LONGEXP" else "NIGHT"
                    galleryStore.saveJpegBitmap(graded, tag, s.settings.jpegQuality, s.settings.saveSubfolder)
                    frames.forEach { it.recycle() }
                    _uiState.update { it.copy(isCapturing = false) }
                    showBanner("$tag (${count}-frame stack) saved.")
                    refreshGallery()
                }
                return
            }
            cameraController.captureStill(onPhotoReady = { bmp, _, _ ->
                if (bmp != null) frames.add(bmp)
                takeNext(index + 1)
            })
        }
        takeNext(0)
    }

    fun finishPanorama() {
        if (panoramaFrames.size < 2) {
            panoramaFrames.forEach { it.recycle() }
            panoramaFrames.clear()
            _uiState.update { it.copy(panoramaFrameCount = 0) }
            showBanner("Capture at least 2 overlapping frames for a panorama.")
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            val copy = panoramaFrames.toList()
            panoramaFrames.clear()
            val stitched = ComputationalPhotoPipeline.stitchPanorama(copy)
            galleryStore.saveJpegBitmap(stitched, "PANO", _uiState.value.settings.jpegQuality, _uiState.value.settings.saveSubfolder)
            copy.forEach { it.recycle() }
            stitched.recycle()
            _uiState.update { it.copy(panoramaFrameCount = 0) }
            showBanner("Panorama stitched and saved.")
            refreshGallery()
        }
    }

    private fun toggleTimeLapse() {
        if (_uiState.value.isCapturingTimeLapse) {
            timeLapseJob?.cancel()
            val frames = timeLapseFrames.toList()
            timeLapseFrames.clear()
            _uiState.update { it.copy(isCapturingTimeLapse = false, timeLapseFrameCount = 0) }
            if (frames.size >= 2) {
                viewModelScope.launch(Dispatchers.IO) {
                    val out = File(getApplication<Application>().cacheDir, "tl_${System.currentTimeMillis()}.mp4")
                    val ok = ComputationalPhotoPipeline.encodeTimeLapseMp4(frames, out, fps = 24)
                    frames.forEach { it.recycle() }
                    if (ok) {
                        galleryStore.publishVideoFile(out, "TIMELAPSE", _uiState.value.settings.saveSubfolder)
                        showBanner("Time-Lapse MP4 saved.")
                        refreshGallery()
                    } else {
                        showError("Time-Lapse encoding failed.")
                    }
                }
            }
            return
        }

        _uiState.update { it.copy(isCapturingTimeLapse = true, timeLapseFrameCount = 0) }
        timeLapseFrames.clear()
        timeLapseJob = viewModelScope.launch {
            while (true) {
                val snap = activeTextureView?.getBitmap(960, 540)
                if (snap != null) {
                    timeLapseFrames.add(snap)
                    _uiState.update { it.copy(timeLapseFrameCount = timeLapseFrames.size) }
                }
                delay(1000L)
            }
        }
    }

    private fun processCapturedBitmap(raw: Bitmap, s: SharpScanUiState): Bitmap {
        val cropped = ComputationalPhotoPipeline.cropToAspectRatio(raw, s.settings.aspectRatio)
        val staged = when {
            s.mode.isPortraitPipeline && s.settings.bokehStrength != BokehStrengthLevel.OFF -> {
                val mask = portraitPipeline.segment(
                    source = cropped,
                    highQualityHairRefine = s.settings.portraitQuality.useHairRefinement,
                    isLivePreview = false,
                    maskLongSide = if (s.settings.portraitQuality == PortraitQuality.HIGH) 448 else 352
                )
                if (mask != null) {
                    _uiState.update {
                        it.copy(
                            lastMaskModelUsed = mask.usedModelId,
                            lastMaskInferenceMs = mask.inferenceMs,
                            lastSubjectCoverage = mask.subjectCoverage
                        )
                    }
                    BokehOpticalRenderer.render(
                        source = cropped,
                        mask = mask,
                        config = PortraitRenderConfig(
                            style = s.settings.bokehStyle,
                            aperture = s.settings.apertureStop,
                            strength = s.settings.bokehStrength,
                            skinTexture = s.settings.skinTexture,
                            skinSmoothness = s.settings.skinSmoothness,
                            faceLight = s.settings.faceLight,
                            skinToneMode = s.settings.skinToneMode,
                            highlightAdjust = s.settings.highlightAdjust,
                            shadowAdjust = s.settings.shadowAdjust,
                            naturalRetouch = s.settings.naturalRetouch,
                            lighting = s.settings.portraitLighting,
                            isLivePreview = false
                        )
                    )
                } else {
                    showError("Offline Portrait AI model unavailable; saved unblurred original.")
                    cropped
                }
            }
            s.mode == CameraMode.DOCUMENT_SCANNER -> ComputationalPhotoPipeline.enhanceDocument(cropped)
            s.mode == CameraMode.FOOD -> ComputationalPhotoPipeline.enhanceFood(cropped)
            s.mode == CameraMode.SUPER_MOON -> ComputationalPhotoPipeline.balanceMoonHighlights(cropped)
            else -> cropped
        }
        return ComputationalPhotoPipeline.applyColorProfile(staged, s.settings.photoColorProfile)
    }

    private fun toggleVideoRecording() {
        val s = _uiState.value
        if (s.isRecording) {
            val file = cameraController.stopRecording()
            if (file != null) {
                viewModelScope.launch {
                    val tag = if (s.mode == CameraMode.CINEMATIC_VIDEO || s.settings.videoCinematicBokeh) "CINEMATIC" else "VIDEO"
                    val uri = galleryStore.publishVideoFile(file, tag, s.settings.saveSubfolder)
                    if (uri != null) {
                        showBanner("$tag (${s.settings.videoProfile.label}) saved.")
                        refreshGallery()
                    } else {
                        showError("Failed to save recorded video.")
                    }
                }
            }
        } else {
            val profile = s.settings.videoProfile
            val cap = s.activeCameraCapability
            if (cap != null && !cap.supportedVideoProfiles.contains(profile)) {
                val reason = cap.unsupportedVideoReasons[profile] ?: "Unsupported profile"
                showError("Cannot record ${profile.label}: $reason")
                return
            }
            val tmp = File(getApplication<Application>().cacheDir, "rec_${System.currentTimeMillis()}.mp4")
            cameraController.startRecording(profile, tmp)
        }
    }

    fun togglePauseRecording() {
        cameraController.togglePauseRecording()
    }

    fun captureVideoSnapshot() {
        if (!_uiState.value.isRecording) return
        cameraController.captureStill(onPhotoReady = { bmp, _, _ ->
            if (bmp != null) {
                viewModelScope.launch {
                    galleryStore.saveJpegBitmap(bmp, "SNAP", 95, _uiState.value.settings.saveSubfolder)
                    bmp.recycle()
                    showBanner("Snapshot saved during recording.")
                    refreshGallery()
                }
            }
        })
    }

    /**
     * Real-time preview analysis loop:
     * - Portrait AI live preview blur + mask diagnostic overlay (never freezes preview!)
     * - Offline bundled ML Kit QR code detection
     * - Live luminance histogram for Pro mode
     */
    private fun startLiveAnalyzerLoop() {
        liveFrameLoopJob?.cancel()
        liveFrameLoopJob = viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                val s = _uiState.value
                val tex = activeTextureView
                if (tex != null && tex.isAvailable && s.screen == AppScreen.CAMERA && s.hasCameraPermission) {
                    when {
                        s.mode == CameraMode.QR_SCANNER -> {
                            val frame = withContext(Dispatchers.Main) {
                                runCatching { tex.getBitmap(480, 640) }.getOrNull()
                            }
                            if (frame != null) {
                                val res = qrEngine.scanBitmap(frame)
                                frame.recycle()
                                _uiState.update { it.copy(qrResult = res) }
                            }
                            delay(240L)
                        }

                        s.mode.isPortraitPipeline && s.settings.livePortraitPreview &&
                            (s.settings.bokehStrength != BokehStrengthLevel.OFF || s.settings.portraitDiagnosticView != PortraitDiagnosticView.OFF) -> {
                            val frame = withContext(Dispatchers.Main) {
                                runCatching { tex.getBitmap(288, 384) }.getOrNull()
                            }
                            if (frame != null) {
                                val mask = portraitPipeline.segment(
                                    source = frame,
                                    highQualityHairRefine = false,
                                    isLivePreview = true,
                                    maskLongSide = if (s.settings.portraitQuality == PortraitQuality.FAST) 160 else 208
                                )
                                if (mask != null) {
                                    val displayBmp = if (s.settings.portraitDiagnosticView != PortraitDiagnosticView.OFF) {
                                        portraitPipeline.renderDiagnosticOverlay(mask, s.settings.portraitDiagnosticView)
                                    } else {
                                        BokehOpticalRenderer.render(
                                            source = frame,
                                            mask = mask,
                                            config = PortraitRenderConfig(
                                                style = s.settings.bokehStyle,
                                                aperture = s.settings.apertureStop,
                                                strength = s.settings.bokehStrength,
                                                skinTexture = s.settings.skinTexture,
                                                skinSmoothness = s.settings.skinSmoothness,
                                                faceLight = s.settings.faceLight,
                                                skinToneMode = s.settings.skinToneMode,
                                                highlightAdjust = s.settings.highlightAdjust,
                                                shadowAdjust = s.settings.shadowAdjust,
                                                naturalRetouch = s.settings.naturalRetouch,
                                                lighting = s.settings.portraitLighting,
                                                isLivePreview = true
                                            )
                                        )
                                    }
                                    frame.recycle()
                                    _uiState.update {
                                        it.copy(
                                            livePortraitBitmap = displayBmp,
                                            lastMaskModelUsed = mask.usedModelId,
                                            lastMaskInferenceMs = mask.inferenceMs,
                                            lastSubjectCoverage = mask.subjectCoverage
                                        )
                                    }
                                } else {
                                    frame.recycle()
                                }
                            }
                            delay(s.settings.portraitQuality.previewIntervalMs)
                        }

                        s.mode == CameraMode.PRO || s.mode == CameraMode.PRO_VIDEO -> {
                            val frame = withContext(Dispatchers.Main) {
                                runCatching { tex.getBitmap(160, 120) }.getOrNull()
                            }
                            if (frame != null) {
                                val bins = ComputationalPhotoPipeline.computeLuminanceHistogram(frame)
                                frame.recycle()
                                _uiState.update { it.copy(histogramBins = bins) }
                            }
                            delay(260L)
                        }

                        else -> {
                            if (_uiState.value.livePortraitBitmap != null) {
                                _uiState.update { it.copy(livePortraitBitmap = null) }
                            }
                            delay(350L)
                        }
                    }
                } else {
                    delay(350L)
                }
            }
        }
    }

    private fun stopLiveAnalyzerLoop() {
        liveFrameLoopJob?.cancel()
        liveFrameLoopJob = null
    }

    private fun startRecordTimer() {
        recordTimerJob?.cancel()
        _uiState.update { it.copy(recordingSeconds = 0) }
        recordTimerJob = viewModelScope.launch {
            while (_uiState.value.isRecording) {
                delay(1000L)
                if (!_uiState.value.isPaused) {
                    _uiState.update { it.copy(recordingSeconds = it.recordingSeconds + 1) }
                }
            }
        }
    }

    private fun stopRecordTimer() {
        recordTimerJob?.cancel()
        recordTimerJob = null
        _uiState.update { it.copy(recordingSeconds = 0) }
    }

    // Gallery
    fun refreshGallery() {
        viewModelScope.launch {
            val favs = prefs.favoritesFlow.first()
            val entries = galleryStore.loadRecentMedia(favs)
            _uiState.update { it.copy(mediaEntries = entries, favoriteIds = favs) }
        }
    }

    fun selectAlbum(album: GalleryAlbum) = _uiState.update { it.copy(selectedAlbum = album) }

    fun openMediaDetail(entry: MediaEntry?) {
        _uiState.update { it.copy(selectedMedia = entry, selectedMetadata = null) }
        if (entry != null) {
            viewModelScope.launch {
                val meta = galleryStore.loadMetadata(entry)
                _uiState.update { it.copy(selectedMetadata = meta) }
            }
        }
    }

    fun toggleFavorite(entry: MediaEntry) {
        viewModelScope.launch {
            prefs.toggleFavorite(entry.id)
            refreshGallery()
            _uiState.update { s ->
                val sel = if (s.selectedMedia?.id == entry.id) s.selectedMedia.copy(isFavorite = !s.selectedMedia.isFavorite) else s.selectedMedia
                s.copy(selectedMedia = sel)
            }
        }
    }

    fun shareMedia(entry: MediaEntry) = galleryStore.shareMedia(entry)

    fun deleteMedia(entry: MediaEntry) {
        viewModelScope.launch {
            galleryStore.deleteMedia(entry)
            _uiState.update { it.copy(selectedMedia = null, selectedMetadata = null) }
            refreshGallery()
            showBanner("Deleted from Gallery.")
        }
    }

    fun dismissBanner() = _uiState.update { it.copy(statusBanner = null, errorBanner = null) }

    private fun showBanner(msg: String) {
        _uiState.update { it.copy(statusBanner = msg, errorBanner = null) }
        bannerHideJob?.cancel()
        bannerHideJob = viewModelScope.launch {
            delay(3200L)
            _uiState.update { it.copy(statusBanner = null) }
        }
    }

    private fun showError(msg: String) {
        _uiState.update { it.copy(errorBanner = msg, statusBanner = null) }
        bannerHideJob?.cancel()
        bannerHideJob = viewModelScope.launch {
            delay(4800L)
            _uiState.update { it.copy(errorBanner = null) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopLiveAnalyzerLoop()
        timeLapseJob?.cancel()
        stabilizer.stop()
        cameraController.stopThread()
        modelRegistry.release()
        qrEngine.close()
        shutterSound?.release()
    }
}
