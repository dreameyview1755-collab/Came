package com.example.core

import android.net.Uri

enum class AppScreen {
    CAMERA,
    SETTINGS,
    GALLERY,
    DIAGNOSTICS
}

enum class CameraLensFacing {
    REAR,
    FRONT
}

enum class CameraMode(
    val label: String,
    val isPrimary: Boolean,
    val isVideoBased: Boolean,
    val isPortraitPipeline: Boolean,
    val description: String
) {
    NIGHT("NIGHT", true, false, false, "Multi-frame aligned low-light capture with noise suppression"),
    PORTRAIT("PORTRAIT", true, false, true, "Full-body offline AI segmentation with optical bokeh engine"),
    PHOTO("PHOTO", true, false, false, "Full-pipeline still photography with HDR and scene tone"),
    VIDEO("VIDEO", true, true, false, "Multi-profile video studio with honest software stabilization"),
    PRO("PRO", true, false, false, "Manual ISO, shutter speed, EV, focus, Kelvin WB, and metering"),

    // MORE modes (every mode connects to a real capture/processing pipeline)
    PANORAMA("Panorama", false, false, false, "Multi-frame horizontal sweep stitcher"),
    MACRO("Macro", false, false, false, "Minimum focus distance close-up using main lens"),
    SUPER_MOON("Super Moon", false, false, false, "High-zoom highlight-protected dark-sky capture"),
    SLOW_MOTION("Slow Motion", false, true, false, "High-FPS capture when hardware supports >= 60fps"),
    TIME_LAPSE("Time Lapse", false, false, false, "Interval capture encoded to H.264 MP4"),
    PRO_VIDEO("Pro Video", false, true, false, "Manual WB, EV lock, metering, and color profiles"),
    FOOD("Food", false, false, false, "Warm micro-contrast color profile for tabletop subjects"),
    DOCUMENT_SCANNER("Document Scanner", false, false, false, "High-contrast crisp page enhancement"),
    QR_SCANNER("QR Scanner", false, false, false, "Real-time bundled offline ML Kit barcode scanner"),
    LONG_EXPOSURE("Long Exposure", false, false, false, "Multi-frame light-trail & motion smoothing stack"),
    GROUP_PORTRAIT("Group Portrait", false, false, true, "Multi-person protected mask with moderate f/2.8 depth"),
    CINEMATIC_VIDEO("Cinematic Video", false, true, true, "Temporal full-body background blur for video"),
    PORTRAIT_VIDEO("Portrait Video", false, true, true, "Balanced portrait depth video with natural skin tones");

    companion object {
        val primaryCarousel = listOf(NIGHT, PORTRAIT, PHOTO, VIDEO, PRO)
        val moreModes = entries.filter { !it.isPrimary }
    }
}

enum class FlashSetting(val label: String) {
    OFF("OFF"),
    AUTO("AUTO"),
    ON("ON"),
    TORCH("TORCH")
}

enum class AspectRatioOption(val label: String, val ratioWidth: Int, val ratioHeight: Int) {
    RATIO_4_3("4:3", 4, 3),
    RATIO_16_9("16:9", 16, 9),
    RATIO_1_1("1:1", 1, 1),
    RATIO_9_16("9:16", 9, 16),
    FULL("FULL", 0, 0)
}

enum class TimerSetting(val seconds: Int, val label: String) {
    OFF(0, "OFF"),
    S3(3, "3s"),
    S5(5, "5s"),
    S10(10, "10s")
}

enum class BokehStrengthLevel(val label: String, val factor: Float) {
    OFF("OFF", 0f),
    LOW("LOW", 0.35f),
    MEDIUM("MEDIUM", 0.68f),
    HIGH("HIGH", 1.0f)
}

enum class BokehStyle(val label: String, val subtitle: String) {
    NATURAL("Natural Bokeh", "Balanced circular optical disc"),
    BIOTAR_SWIRL("Biotar-inspired Swirl", "Tangential astigmatic swirl"),
    PLANAR("Planar-inspired", "Crisp plane, neutral blur"),
    SONNAR("Sonnar-inspired", "Creamy mid-ground falloff"),
    DISTAGON("Distagon-inspired", "Wide depth, smooth edge fade"),
    CINEMATIC_OVAL("Cinematic Oval", "Anamorphic oval disc + flare"),
    CREAMY("Creamy Bokeh", "Silky wide multi-pass Gaussian"),
    SOFT_CIRCULAR("Soft Circular", "Feathered 7-blade circular"),
    DREAMY_GLOW("Dreamy Glow", "Orton highlight bloom"),
    VINTAGE_PORTRAIT("Vintage Portrait", "Warm vignette & soft fringe"),
    CLASSIC_PORTRAIT("Classic Portrait", "Progressive distance falloff")
}

enum class ApertureStop(val label: String, val fNumber: Float, val blurMultiplier: Float) {
    F0_95("f/0.95", 0.95f, 1.00f),
    F1_2("f/1.2", 1.2f, 0.90f),
    F1_4("f/1.4", 1.4f, 0.80f),
    F1_8("f/1.8", 1.8f, 0.69f),
    F2_0("f/2.0", 2.0f, 0.62f),
    F2_8("f/2.8", 2.8f, 0.48f),
    F4_0("f/4", 4.0f, 0.35f),
    F5_6("f/5.6", 5.6f, 0.25f),
    F8_0("f/8", 8.0f, 0.16f),
    F11("f/11", 11.0f, 0.09f),
    F16("f/16", 16.0f, 0.03f)
}

enum class PortraitTab(val label: String) {
    BOKEH("BOKEH"),
    APERTURE("APERTURE"),
    BEAUTY("BEAUTY"),
    SKIN("SKIN"),
    LIGHTING("LIGHTING"),
    FOCUS("FOCUS")
}

enum class SkinToneMode(val label: String) {
    NATURAL("Natural"),
    WARM("Warm"),
    NEUTRAL("Neutral"),
    COOL("Cool")
}

enum class PortraitLighting(val label: String) {
    NONE("Natural"),
    STUDIO("Studio"),
    REMBRANDT("Rembrandt"),
    RIM("Rim Light"),
    SOFTBOX("Softbox"),
    NATURAL_GLOW("Warm Glow")
}

enum class PortraitDiagnosticView(val label: String) {
    OFF("OFF"),
    MASK_OVERLAY("MASK"),
    CLASS_MAP("CLASSES")
}

enum class PortraitQuality(val label: String, val useHairRefinement: Boolean, val previewIntervalMs: Long) {
    FAST("Fast (Low-Res Live)", false, 180L),
    BALANCED("Balanced", false, 130L),
    HIGH("High (Hair+Edge Refine)", true, 220L)
}

enum class VideoProfile(val id: String, val label: String, val width: Int, val height: Int, val fps: Int) {
    P720_30("720p30", "720p 30fps", 1280, 720, 30),
    P720_60("720p60", "720p 60fps", 1280, 720, 60),
    P1080_30("1080p30", "1080p 30fps", 1920, 1080, 30),
    P1080_60("1080p60", "1080p 60fps", 1920, 1080, 60),
    P2K_30("2K30", "2K 30fps", 2560, 1440, 30)
}

enum class VideoBitrateQuality(val label: String, val bitrateScale: Float) {
    STANDARD("Standard", 1.0f),
    HIGH("High", 1.4f),
    CINEMA("Cinema", 1.85f)
}

enum class StabilizationMode(val label: String, val cropMargin: Float, val smoothingAlpha: Float) {
    OFF("OFF", 0f, 1.0f),
    LIGHT("LIGHT", 0.045f, 0.28f),
    STANDARD("STANDARD", 0.08f, 0.16f)
}

enum class StabilizationStatus(val label: String) {
    ACTIVE("Active (Gyro + Accel)"),
    PARTIALLY_ACTIVE("Partially Active (Accel Only)"),
    UNAVAILABLE("Unavailable (No Motion Sensors)")
}

enum class WhiteBalanceMode(val label: String, val defaultKelvin: Int) {
    AUTO("Auto", 5500),
    DAYLIGHT("Daylight", 5600),
    CLOUDY("Cloudy", 6500),
    SHADE("Shade", 7500),
    TUNGSTEN("Tungsten", 3200),
    FLUORESCENT("Fluorescent", 4100),
    KELVIN("Kelvin", 5200),
    LOCK("WB Lock", 5500)
}

enum class MeteringMode(val label: String) {
    MATRIX("Matrix"),
    CENTER("Center"),
    SPOT("Spot")
}

enum class ColorProfile(val label: String) {
    NATURAL("Natural"),
    VIVID("Vivid"),
    CINEMATIC("Cinematic"),
    MONO("Monochrome")
}

enum class NoiseReductionLevel(val label: String) {
    OFF("OFF"),
    LOW("LOW"),
    HIGH("HIGH")
}

enum class ProTab(val label: String) {
    ISO("ISO"),
    SHUTTER("SHUTTER"),
    EV("EV"),
    FOCUS("FOCUS"),
    WB("WB"),
    METERING("METER")
}

enum class VideoStudioTab(val label: String) {
    FORMAT("FORMAT"),
    STAB("STAB"),
    EXPOSURE("EV"),
    WB("WB"),
    FOCUS("FOCUS"),
    COLOR("COLOR"),
    FX("FX")
}

enum class GalleryAlbum(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    PORTRAITS("Portraits"),
    CINEMATIC("Cinematic"),
    NIGHT("Night"),
    FAVORITES("Favorites")
}

data class SharpScanSettings(
    // General
    val showGrid: Boolean = true,
    val showLevel: Boolean = true,
    val timer: TimerSetting = TimerSetting.OFF,
    val shutterSound: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val geotagEnabled: Boolean = false,
    val saveSubfolder: String = "SharpScan",
    val quickLaunchEnabled: Boolean = true,
    val volumeShutter: Boolean = true,

    // Photo (independent from Video!)
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val jpegQuality: Int = 95,
    val hdrEnabled: Boolean = true,
    val aiOptimization: Boolean = true,
    val motionPhotoEnabled: Boolean = false,
    val rawEnabled: Boolean = false,
    val photoNoiseReduction: NoiseReductionLevel = NoiseReductionLevel.LOW,
    val photoColorProfile: ColorProfile = ColorProfile.NATURAL,
    val photoWbMode: WhiteBalanceMode = WhiteBalanceMode.AUTO,
    val photoKelvin: Int = 5500,
    val photoEvIndex: Int = 0,
    val photoMetering: MeteringMode = MeteringMode.MATRIX,
    val watermarkEnabled: Boolean = false,

    // Portrait Studio
    val bokehStrength: BokehStrengthLevel = BokehStrengthLevel.MEDIUM,
    val bokehStyle: BokehStyle = BokehStyle.NATURAL,
    val apertureStop: ApertureStop = ApertureStop.F1_8,
    val livePortraitPreview: Boolean = true,
    val skinTexture: Float = 0.72f,       // preserves authentic skin pores
    val skinSmoothness: Float = 0.16f,    // subtle, never plastic
    val faceLight: Float = 0.12f,
    val skinToneMode: SkinToneMode = SkinToneMode.NATURAL,
    val highlightAdjust: Float = 0.0f,
    val shadowAdjust: Float = 0.08f,
    val naturalRetouch: Float = 0.14f,
    val portraitLighting: PortraitLighting = PortraitLighting.NONE,
    val portraitQuality: PortraitQuality = PortraitQuality.BALANCED,
    val portraitDiagnosticView: PortraitDiagnosticView = PortraitDiagnosticView.OFF,

    // Video Studio (independent from Photo!)
    val videoProfile: VideoProfile = VideoProfile.P1080_30,
    val videoBitrateQuality: VideoBitrateQuality = VideoBitrateQuality.HIGH,
    val videoStabilization: StabilizationMode = StabilizationMode.LIGHT,
    val videoAudioEnabled: Boolean = true,
    val videoNoiseReduction: NoiseReductionLevel = NoiseReductionLevel.LOW,
    val videoColorProfile: ColorProfile = ColorProfile.NATURAL,
    val videoWbMode: WhiteBalanceMode = WhiteBalanceMode.AUTO,
    val videoKelvin: Int = 5500,
    val videoEvIndex: Int = 0,
    val videoSubjectTracking: Boolean = true,
    val videoCinematicBokeh: Boolean = false,
    val videoFocusPullTarget: Float = 0.5f,
    val useHevcIfSupported: Boolean = false,

    // AI / Diagnostics
    val preferGpuAcceleration: Boolean = true
)

data class CameraCapabilityDetail(
    val cameraId: String,
    val lensFacing: CameraLensFacing,
    val isLogicalMultiCamera: Boolean,
    val hardwareLevel: String,
    val sensorPixelArray: String,
    val sensorPhysicalSizeMm: String,
    val sensorOrientationDeg: Int,
    val focalLengthsMm: List<Float>,
    val hasTrueUltrawide: Boolean,
    val minFocusDistanceDiopters: Float,
    val supportsManualFocus: Boolean,
    val supportsFlash: Boolean,
    val supportsRaw: Boolean,
    val supportsHardwareOis: Boolean,
    val supportsHardwareEis: Boolean,
    val supportsFaceDetection: Boolean,
    val supportsAeLock: Boolean,
    val supportsAwbLock: Boolean,
    val minZoomRatio: Float,
    val maxHardwareZoomRatio: Float,
    val maxDigitalZoomRatio: Float,
    val isoRangeLabel: String,
    val minIso: Int,
    val maxIso: Int,
    val minExposureNs: Long,
    val maxExposureNs: Long,
    val evMinIndex: Int,
    val evMaxIndex: Int,
    val evStepFloat: Float,
    val supportedPhotoSizes: List<String>,
    val supportedFpsRanges: List<String>,
    val supportedVideoProfiles: List<VideoProfile>,
    val unsupportedVideoReasons: Map<VideoProfile, String>,
    val supportedHighSpeedSizes: List<String>
)

data class CameraHardwareReport(
    val deviceModel: String,
    val manufacturer: String,
    val socHardware: String,
    val androidVersion: String,
    val apiLevel: Int,
    val cameras: List<CameraCapabilityDetail>,
    val hasGyroscope: Boolean,
    val hasAccelerometer: Boolean,
    val hasRotationVector: Boolean,
    val stabilizationStatus: StabilizationStatus,
    val availableEncoders: List<String>,
    val hasHevcEncoder: Boolean,
    val cpuCores: Int,
    val totalRamMb: Long,
    val recommendedRearCameraId: String,
    val recommendedFrontCameraId: String?,
    val auditNotes: List<String>
)

data class OfflineModelInfo(
    val id: String,
    val displayName: String,
    val assetPath: String,
    val version: String,
    val purpose: String,
    val existsInAssets: Boolean,
    val sizeBytes: Long,
    val sha256Short: String,
    val loadedOk: Boolean,
    val delegateActive: String,
    val lastInferenceMs: Long,
    val statusNote: String
)

data class QrScanResult(
    val rawValue: String,
    val formatLabel: String,
    val isUrl: Boolean,
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float
)

data class MediaEntry(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val relativePath: String,
    val isFavorite: Boolean = false
)

data class MediaMetadataDetails(
    val resolution: String,
    val fileSize: String,
    val capturedDate: String,
    val cameraModel: String = "Unknown",
    val focalLength: String = "—",
    val exposure: String = "—",
    val iso: String = "—",
    val duration: String = "—"
)

data class StabilizationOffset(
    val shiftXRatio: Float = 0f,
    val shiftYRatio: Float = 0f,
    val rotationDeg: Float = 0f,
    val status: StabilizationStatus = StabilizationStatus.UNAVAILABLE
)
