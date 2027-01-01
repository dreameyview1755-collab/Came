package com.example.hardware

import android.app.ActivityManager
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.CamcorderProfile
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import android.util.Range
import android.util.Size
import com.example.core.CameraCapabilityDetail
import com.example.core.CameraHardwareReport
import com.example.core.CameraLensFacing
import com.example.core.StabilizationStatus
import com.example.core.VideoProfile
import java.util.Locale

class DeviceCompatibilityAuditor(private val context: Context) {

    fun runAudit(): CameraHardwareReport {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)

        val hasGyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
        val hasAccel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        val hasRotVec = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null
        val stabStatus = when {
            hasGyro && hasAccel -> StabilizationStatus.ACTIVE
            hasAccel -> StabilizationStatus.PARTIALLY_ACTIVE
            else -> StabilizationStatus.UNAVAILABLE
        }

        val encoders = detectVideoEncoders()
        val hasHevc = encoders.any { it.contains("hevc", ignoreCase = true) || it.contains("h265", ignoreCase = true) }

        val cameraIds = runCatching { cm.cameraIdList }.getOrDefault(emptyArray())
        val notes = mutableListOf<String>()

        // Find maximum focal length among rear cameras so ultrawide check is genuinely ratio-based
        var maxRearFocal = 0f
        cameraIds.forEach { id ->
            runCatching {
                val chars = cm.getCameraCharacteristics(id)
                if (chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                    val f = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
                    if (f > maxRearFocal) maxRearFocal = f
                }
            }
        }

        val details = cameraIds.mapNotNull { id ->
            runCatching { inspectCamera(cm, id, maxRearFocal, encoders) }.getOrNull()
        }

        val bestRear = details
            .filter { it.lensFacing == CameraLensFacing.REAR }
            .maxByOrNull { it.supportedPhotoSizes.size }?.cameraId
            ?: details.firstOrNull()?.cameraId ?: "0"
        val bestFront = details.firstOrNull { it.lensFacing == CameraLensFacing.FRONT }?.cameraId

        if (details.none { it.hasTrueUltrawide }) {
            notes.add("No dedicated ultrawide rear lens detected; 0.6x zoom pill is hidden honestly.")
        }
        val rearDetail = details.firstOrNull { it.cameraId == bestRear }
        if (rearDetail != null && !rearDetail.supportsHardwareEis && !rearDetail.supportsHardwareOis) {
            notes.add("No hardware EIS/OIS reported by Camera2; optional lightweight software sensor stabilization is enabled (${stabStatus.label}).")
        }
        if (rearDetail != null && !rearDetail.supportsRaw) {
            notes.add("RAW DNG sensor output not supported on primary rear camera.")
        }
        if (rearDetail != null && rearDetail.maxHardwareZoomRatio <= 1.05f) {
            notes.add("Hardware optical zoom not reported; zoom up to ${String.format(Locale.ENGLISH, "%.0fx", rearDetail.maxDigitalZoomRatio)} uses digital crop.")
        }
        if (rearDetail != null) {
            val missing = rearDetail.unsupportedVideoReasons.entries.joinToString("; ") { "${it.key.id}: ${it.value}" }
            if (missing.isNotEmpty()) {
                notes.add("Unsupported video profiles: $missing")
            }
        }

        return CameraHardwareReport(
            deviceModel = Build.MODEL ?: "Unknown",
            manufacturer = Build.MANUFACTURER ?: "Unknown",
            socHardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Build.SOC_MODEL.ifBlank { Build.HARDWARE }
            } else {
                Build.HARDWARE
            },
            androidVersion = Build.VERSION.RELEASE ?: "?",
            apiLevel = Build.VERSION.SDK_INT,
            cameras = details,
            hasGyroscope = hasGyro,
            hasAccelerometer = hasAccel,
            hasRotationVector = hasRotVec,
            stabilizationStatus = stabStatus,
            availableEncoders = encoders,
            hasHevcEncoder = hasHevc,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = totalRamMb,
            recommendedRearCameraId = bestRear,
            recommendedFrontCameraId = bestFront,
            auditNotes = notes
        )
    }

    private fun inspectCamera(
        cm: CameraManager,
        cameraId: String,
        maxRearFocal: Float,
        encoders: List<String>
    ): CameraCapabilityDetail {
        val c = cm.getCameraCharacteristics(cameraId)
        val facing = when (c.get(CameraCharacteristics.LENS_FACING)) {
            CameraCharacteristics.LENS_FACING_FRONT -> CameraLensFacing.FRONT
            else -> CameraLensFacing.REAR
        }

        val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val isLogicalMulti = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
        val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)

        val hwLevel = when (c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "UNKNOWN"
        }

        val pixelArray = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val sensorPixelStr = if (pixelArray != null) {
            val mp = (pixelArray.width.toLong() * pixelArray.height.toLong()) / 1_000_000.0
            "${pixelArray.width} × ${pixelArray.height} (${String.format(Locale.ENGLISH, "%.1f", mp)} MP)"
        } else "Unknown"

        val physSize = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val physStr = if (physSize != null) {
            String.format(Locale.ENGLISH, "%.2f × %.2f mm", physSize.width, physSize.height)
        } else "Unknown"

        val orientation = c.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val focals = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList() ?: emptyList()
        val hasUltrawide = facing == CameraLensFacing.REAR &&
            maxRearFocal > 0f &&
            focals.any { it > 0f && (it / maxRearFocal) <= 0.68f }

        val minFocusDist = c.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val supportsManualFocus = minFocusDist > 0f && caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val supportsFlash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

        val oisModes = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
        val eisModes = c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val supportsOis = oisModes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)
        val supportsEis = eisModes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)

        val faceModes = c.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES) ?: IntArray(0)
        val supportsFace = faceModes.any { it != CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF }

        val supportsAeLock = c.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true
        val supportsAwbLock = c.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) == true

        val maxDigZoom = (c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f).coerceAtLeast(1f)
        val zoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
        } else null
        val minZoom = (zoomRange?.lower ?: 1f).coerceAtLeast(if (hasUltrawide) 0.5f else 1f)
        val maxHwZoom = if (zoomRange != null) zoomRange.upper else maxDigZoom

        val isoRange = c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val minIso = isoRange?.lower ?: 100
        val maxIso = isoRange?.upper ?: 1600
        val isoLabel = "ISO $minIso–$maxIso"

        val expRange = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val minExpNs = expRange?.lower ?: 100_000L
        val maxExpNs = expRange?.upper ?: 33_333_333L

        val evRange = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val evStep = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 0.333f

        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val photoSizes = map?.getOutputSizes(ImageFormat.JPEG)
            ?.sortedByDescending { it.width.toLong() * it.height.toLong() }
            ?.take(8)
            ?.map { "${it.width}×${it.height}" }
            ?: emptyList()

        val recorderSizes = map?.getOutputSizes(MediaRecorder::class.java)?.toList() ?: emptyList()
        val fpsRanges: Array<Range<Int>> = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: emptyArray()
        val fpsLabels = fpsRanges.map { "[${it.lower}, ${it.upper}]" }

        val highSpeed60 = runCatching {
            map?.getHighSpeedVideoSizesFor(Range(60, 60))?.toList() ?: emptyList()
        }.getOrDefault(emptyList())
        val highSpeedLabels = highSpeed60.map { "${it.width}×${it.height}@60" }

        val camIdInt = cameraId.toIntOrNull()
        val supportedProfiles = mutableListOf<VideoProfile>()
        val unsupportedReasons = mutableMapOf<VideoProfile, String>()

        val hasH264 = encoders.any { it.contains("avc", ignoreCase = true) || it.contains("h264", ignoreCase = true) }

        VideoProfile.entries.forEach { profile ->
            val targetSize = Size(profile.width, profile.height)
            val hasSize = recorderSizes.any { it.width == targetSize.width && it.height == targetSize.height }
            val hasCamcorder = camIdInt != null && when (profile) {
                VideoProfile.P720_30, VideoProfile.P720_60 -> CamcorderProfile.hasProfile(camIdInt, CamcorderProfile.QUALITY_720P)
                VideoProfile.P1080_30, VideoProfile.P1080_60 -> CamcorderProfile.hasProfile(camIdInt, CamcorderProfile.QUALITY_1080P)
                VideoProfile.P2K_30 -> CamcorderProfile.hasProfile(camIdInt, CamcorderProfile.QUALITY_2K) ||
                    CamcorderProfile.hasProfile(camIdInt, CamcorderProfile.QUALITY_QHD) ||
                    hasSize
            }
            val fpsSupported = if (profile.fps == 60) {
                fpsRanges.any { it.upper >= 60 } ||
                    highSpeed60.any { it.width >= profile.width && it.height >= profile.height }
            } else {
                fpsRanges.any { it.upper >= profile.fps }
            }
            val minDurationNs = runCatching {
                map?.getOutputMinFrameDuration(MediaRecorder::class.java, targetSize) ?: 0L
            }.getOrDefault(0L)
            val minDurationOk = minDurationNs <= 0L || (1_000_000_000.0 / minDurationNs) >= (profile.fps - 2)

            when {
                !hasH264 -> unsupportedReasons[profile] = "No H.264 encoder available"
                !hasSize && !hasCamcorder -> unsupportedReasons[profile] = "Stream size ${profile.width}×${profile.height} not reported"
                !fpsSupported -> unsupportedReasons[profile] = "AE target ${profile.fps}fps not exposed by sensor"
                !minDurationOk -> unsupportedReasons[profile] = "Min frame duration too slow for ${profile.fps}fps"
                else -> supportedProfiles.add(profile)
            }
        }

        return CameraCapabilityDetail(
            cameraId = cameraId,
            lensFacing = facing,
            isLogicalMultiCamera = isLogicalMulti,
            hardwareLevel = hwLevel,
            sensorPixelArray = sensorPixelStr,
            sensorPhysicalSizeMm = physStr,
            sensorOrientationDeg = orientation,
            focalLengthsMm = focals,
            hasTrueUltrawide = hasUltrawide,
            minFocusDistanceDiopters = minFocusDist,
            supportsManualFocus = supportsManualFocus,
            supportsFlash = supportsFlash,
            supportsRaw = supportsRaw,
            supportsHardwareOis = supportsOis,
            supportsHardwareEis = supportsEis,
            supportsFaceDetection = supportsFace,
            supportsAeLock = supportsAeLock,
            supportsAwbLock = supportsAwbLock,
            minZoomRatio = minZoom,
            maxHardwareZoomRatio = maxHwZoom,
            maxDigitalZoomRatio = maxOf(maxDigZoom, 20f).coerceAtMost(maxOf(maxDigZoom, 20f)),
            isoRangeLabel = isoLabel,
            minIso = minIso,
            maxIso = maxIso,
            minExposureNs = minExpNs,
            maxExposureNs = maxExpNs,
            evMinIndex = evRange?.lower ?: -6,
            evMaxIndex = evRange?.upper ?: 6,
            evStepFloat = evStep,
            supportedPhotoSizes = photoSizes,
            supportedFpsRanges = fpsLabels,
            supportedVideoProfiles = supportedProfiles,
            unsupportedVideoReasons = unsupportedReasons,
            supportedHighSpeedSizes = highSpeedLabels
        )
    }

    private fun detectVideoEncoders(): List<String> {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val out = mutableSetOf<String>()
        list.codecInfos.filter { it.isEncoder }.forEach { info ->
            info.supportedTypes.forEach { mime ->
                if (mime.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) ||
                    mime.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)
                ) {
                    val shortMime = if (mime.contains("hevc", true)) "HEVC/H265" else "AVC/H264"
                    val kind = if (info.name.contains("c2.mtk", true) || info.name.contains("OMX.MTK", true)) "HW-MTK" else if (info.isHardwareAccelerated) "HW" else "SW"
                    out.add("${info.name} ($shortMime · $kind)")
                }
            }
        }
        return out.toList().sorted()
    }
}
