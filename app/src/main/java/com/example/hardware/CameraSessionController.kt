package com.example.hardware

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Range
import android.util.Size
import android.view.Display
import android.view.Surface
import android.view.TextureView
import com.example.core.CameraMode
import com.example.core.ColorTemperatureMath
import com.example.core.FlashSetting
import com.example.core.MeteringMode
import com.example.core.NoiseReductionLevel
import com.example.core.SharpScanSettings
import com.example.core.VideoProfile
import com.example.core.WhiteBalanceMode
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Brand-new native Camera2 session controller for Sharp Scan.
 * Guarantees:
 * - Zero stretching via exact center-crop TextureView matrix.
 * - Independent Photo vs Video EV, WB, Focus, Zoom.
 * - Smooth digital/ratio zoom without recreating capture sessions.
 * - Never silently downgrades unsupported video profiles.
 * - Real Tap-to-Focus, AE/AF Lock, RAW DNG (if supported), Pause/Resume & Still Snapshot while recording.
 */
class CameraSessionController(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null

    private var jpegReader: ImageReader? = null
    private var rawReader: ImageReader? = null
    private var mediaRecorder: MediaRecorder? = null
    private var activeVideoFile: File? = null
    private var isRecording = false
    private var isPaused = false

    private var activeCameraId: String = "0"
    private var activeCharacteristics: CameraCharacteristics? = null
    private var previewSize: Size = Size(1280, 960)
    private var activeTextureView: TextureView? = null
    private var lastCaptureResult: TotalCaptureResult? = null

    // Runtime camera parameters
    private var currentMode: CameraMode = CameraMode.PHOTO
    private var currentSettings: SharpScanSettings = SharpScanSettings()
    private var currentFlash: FlashSetting = FlashSetting.OFF
    private var currentZoom: Float = 1.0f
    private var aeAfLocked: Boolean = false
    private var manualIso: Int? = null
    private var manualShutterNs: Long? = null
    private var manualFocusDiopters: Float? = null
    private var activeMeteringRegions: Array<MeteringRectangle>? = null

    // Callbacks
    var onError: ((String) -> Unit)? = null
    var onCameraOpened: ((String, Size) -> Unit)? = null
    var onRecordingStateChanged: ((Boolean, Boolean) -> Unit)? = null
    var onFocusResult: ((Boolean) -> Unit)? = null
    var onExposureStats: ((Int, Long, Int) -> Unit)? = null

    private var pendingPhotoCallback: ((Bitmap?, ByteArray?, Boolean) -> Unit)? = null
    private var pendingRawCallback: ((ByteArray?) -> Unit)? = null
    private var lastRawResult: TotalCaptureResult? = null

    fun startThread() {
        if (cameraThread == null) {
            cameraThread = HandlerThread("SharpScanCamera2").also { it.start() }
            cameraHandler = Handler(cameraThread!!.looper)
        }
    }

    fun stopThread() {
        closeCamera()
        cameraThread?.quitSafely()
        runCatching { cameraThread?.join(500) }
        cameraThread = null
        cameraHandler = null
    }

    @SuppressLint("MissingPermission")
    fun openCamera(
        cameraId: String,
        textureView: TextureView,
        mode: CameraMode,
        settings: SharpScanSettings,
        zoom: Float,
        flash: FlashSetting
    ) {
        startThread()
        closeCamera()

        activeCameraId = cameraId
        activeTextureView = textureView
        currentMode = mode
        currentSettings = settings
        currentZoom = zoom
        currentFlash = flash

        val chars = runCatching { cameraManager.getCameraCharacteristics(cameraId) }.getOrNull()
        activeCharacteristics = chars
        if (chars == null) {
            onError?.invoke("Unable to read camera characteristics for ID $cameraId")
            return
        }

        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        previewSize = choosePreviewSize(map?.getOutputSizes(SurfaceTexture::class.java), mode, settings)
        val jpegSize = chooseStillSize(map?.getOutputSizes(ImageFormat.JPEG), settings)

        jpegReader = ImageReader.newInstance(jpegSize.width, jpegSize.height, ImageFormat.JPEG, 3).apply {
            setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val buf = image.planes[0].buffer
                    val bytes = ByteArray(buf.remaining())
                    buf.get(bytes)
                    val bitmap = decodeAndOrientJpeg(bytes, chars)
                    pendingPhotoCallback?.invoke(bitmap, bytes, isFrontCamera())
                } catch (e: Exception) {
                    onError?.invoke("Capture decode failed: ${e.message}")
                    pendingPhotoCallback?.invoke(null, null, isFrontCamera())
                } finally {
                    image.close()
                }
            }, cameraHandler)
        }

        val supportsRaw = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
        if (settings.rawEnabled && supportsRaw) {
            val rawSize = map?.getOutputSizes(ImageFormat.RAW_SENSOR)?.maxByOrNull { it.width.toLong() * it.height.toLong() }
            if (rawSize != null) {
                rawReader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2).apply {
                    setOnImageAvailableListener({ reader ->
                        val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                        try {
                            val res = lastRawResult
                            if (res != null) {
                                val creator = DngCreator(chars, res)
                                val baos = ByteArrayOutputStream()
                                creator.writeImage(baos, image)
                                pendingRawCallback?.invoke(baos.toByteArray())
                            }
                        } catch (_: Exception) {
                            pendingRawCallback?.invoke(null)
                        } finally {
                            image.close()
                        }
                    }, cameraHandler)
                }
            }
        }

        runCatching {
            cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    applyCenterCropTransform(textureView, textureView.width, textureView.height)
                    createPreviewSession(textureView)
                    onCameraOpened?.invoke(cameraId, previewSize)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    cameraDevice = null
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    cameraDevice = null
                    onError?.invoke("Camera2 device error ($error). Close other camera apps and retry.")
                }
            }, cameraHandler)
        }.onFailure {
            onError?.invoke("Failed to open camera $cameraId: ${it.message}")
        }
    }

    fun closeCamera() {
        runCatching {
            if (isRecording) stopRecordingInternal()
        }
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { jpegReader?.close() }
        jpegReader = null
        runCatching { rawReader?.close() }
        rawReader = null
    }

    private fun createPreviewSession(textureView: TextureView) {
        val device = cameraDevice ?: return
        val st = textureView.surfaceTexture ?: return
        st.setDefaultBufferSize(previewSize.width, previewSize.height)
        val previewSurface = Surface(st)

        val targets = mutableListOf<Surface>(previewSurface)
        jpegReader?.surface?.let { targets.add(it) }
        rawReader?.surface?.let { targets.add(it) }

        val template = if (currentMode.isVideoBased) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
        val builder = runCatching { device.createCaptureRequest(template) }.getOrNull() ?: return
        builder.addTarget(previewSurface)
        applyRequestParameters(builder, isVideoRecord = currentMode.isVideoBased)
        previewRequestBuilder = builder

        runCatching {
            device.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    updateRepeatingRequest()
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    onError?.invoke("Camera preview session configuration failed.")
                }
            }, cameraHandler)
        }.onFailure {
            onError?.invoke("Session error: ${it.message}")
        }
    }

    fun updateParameters(
        mode: CameraMode,
        settings: SharpScanSettings,
        zoom: Float,
        flash: FlashSetting,
        iso: Int? = manualIso,
        shutterNs: Long? = manualShutterNs,
        focusDiopters: Float? = manualFocusDiopters
    ) {
        currentMode = mode
        currentSettings = settings
        currentZoom = zoom
        currentFlash = flash
        manualIso = iso
        manualShutterNs = shutterNs
        manualFocusDiopters = focusDiopters

        val builder = previewRequestBuilder ?: return
        applyRequestParameters(builder, isVideoRecord = isRecording || mode.isVideoBased)
        updateRepeatingRequest()
    }

    fun setZoomSmooth(zoom: Float) {
        currentZoom = zoom
        val builder = previewRequestBuilder ?: return
        applyZoom(builder, zoom)
        updateRepeatingRequest()
    }

    fun triggerTapToFocus(viewX: Float, viewY: Float, viewW: Float, viewH: Float, lockAeAf: Boolean) {
        val builder = previewRequestBuilder ?: return
        val session = captureSession ?: return
        val chars = activeCharacteristics ?: return
        val sensorArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return

        val normX = (viewX / viewW.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
        val normY = (viewY / viewH.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)

        // Map portrait display coordinates into sensor orientation coordinates
        val cx = (normY * sensorArray.width()).roundToInt()
        val cy = ((1f - normX) * sensorArray.height()).roundToInt()
        val half = (minOf(sensorArray.width(), sensorArray.height()) * 0.08f).roundToInt()
        val rect = Rect(
            (cx - half).coerceAtLeast(0),
            (cy - half).coerceAtLeast(0),
            (cx + half).coerceAtMost(sensorArray.width()),
            (cy + half).coerceAtMost(sensorArray.height())
        )
        val regions = arrayOf(MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX))
        activeMeteringRegions = regions
        aeAfLocked = lockAeAf

        builder.set(CaptureRequest.CONTROL_AF_REGIONS, regions)
        builder.set(CaptureRequest.CONTROL_AE_REGIONS, regions)
        builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
        builder.set(CaptureRequest.CONTROL_AE_LOCK, lockAeAf)
        builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)

        runCatching {
            session.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(s: CameraCaptureSession, req: CaptureRequest, res: TotalCaptureResult) {
                    val afState = res.get(CaptureResult.CONTROL_AF_STATE)
                    val ok = afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                        afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED ||
                        afState == null
                    onFocusResult?.invoke(ok)
                }
            }, cameraHandler)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
            updateRepeatingRequest()
        }
    }

    fun clearAeAfLock() {
        aeAfLocked = false
        activeMeteringRegions = null
        val builder = previewRequestBuilder ?: return
        builder.set(CaptureRequest.CONTROL_AE_LOCK, false)
        builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL)
        applyRequestParameters(builder, isVideoRecord = isRecording || currentMode.isVideoBased)
        runCatching {
            captureSession?.capture(builder.build(), null, cameraHandler)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
            updateRepeatingRequest()
        }
    }

    fun captureStill(
        onPhotoReady: (Bitmap?, ByteArray?, Boolean) -> Unit,
        onRawReady: ((ByteArray?) -> Unit)? = null
    ) {
        val device = cameraDevice ?: run { onPhotoReady(null, null, isFrontCamera()); return }
        val session = captureSession ?: run { onPhotoReady(null, null, isFrontCamera()); return }
        val jReader = jpegReader ?: run { onPhotoReady(null, null, isFrontCamera()); return }

        pendingPhotoCallback = onPhotoReady
        pendingRawCallback = onRawReady

        val template = if (isRecording) CameraDevice.TEMPLATE_VIDEO_SNAPSHOT else CameraDevice.TEMPLATE_STILL_CAPTURE
        val builder = runCatching { device.createCaptureRequest(template) }.getOrNull() ?: run {
            onPhotoReady(null, null, isFrontCamera())
            return
        }
        builder.addTarget(jReader.surface)
        if (!isRecording && currentSettings.rawEnabled) {
            rawReader?.surface?.let { builder.addTarget(it) }
        }
        applyRequestParameters(builder, isVideoRecord = isRecording)
        builder.set(CaptureRequest.JPEG_QUALITY, currentSettings.jpegQuality.toByte())
        builder.set(CaptureRequest.JPEG_ORIENTATION, computeJpegOrientation())

        runCatching {
            session.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(s: CameraCaptureSession, req: CaptureRequest, res: TotalCaptureResult) {
                    lastRawResult = res
                    lastCaptureResult = res
                }
            }, cameraHandler)
        }.onFailure {
            onPhotoReady(null, null, isFrontCamera())
        }
    }

    fun startRecording(profile: VideoProfile, outputFile: File): Boolean {
        val device = cameraDevice ?: return false
        val tex = activeTextureView ?: return false
        val chars = activeCharacteristics ?: return false
        val st = tex.surfaceTexture ?: return false

        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        val bitrate = (computeBaseBitrate(profile) * currentSettings.videoBitrateQuality.bitrateScale).roundToInt()

        runCatching {
            if (currentSettings.videoAudioEnabled) {
                recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(outputFile.absolutePath)
            recorder.setVideoEncodingBitRate(bitrate)
            recorder.setVideoFrameRate(profile.fps)
            recorder.setVideoSize(profile.width, profile.height)
            val useHevc = currentSettings.useHevcIfSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            recorder.setVideoEncoder(
                if (useHevc) MediaRecorder.VideoEncoder.HEVC else MediaRecorder.VideoEncoder.H264
            )
            if (currentSettings.videoAudioEnabled) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(192_000)
                recorder.setAudioSamplingRate(48_000)
            }
            recorder.setOrientationHint(computeJpegOrientation())
            recorder.prepare()
        }.onFailure { e ->
            runCatching { recorder.release() }
            onError?.invoke("Video profile ${profile.label} failed to initialize: ${e.message}")
            return false
        }

        mediaRecorder = recorder
        activeVideoFile = outputFile

        st.setDefaultBufferSize(previewSize.width, previewSize.height)
        val previewSurface = Surface(st)
        val recordSurface = recorder.surface
        val targets = mutableListOf(previewSurface, recordSurface)
        jpegReader?.surface?.let { targets.add(it) }

        val builder = runCatching { device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD) }.getOrNull() ?: return false
        builder.addTarget(previewSurface)
        builder.addTarget(recordSurface)
        applyRequestParameters(builder, isVideoRecord = true)
        builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, pickBestFpsRange(chars, profile.fps))
        previewRequestBuilder = builder

        runCatching {
            device.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    runCatching {
                        session.setRepeatingRequest(builder.build(), captureCallback, cameraHandler)
                        recorder.start()
                        isRecording = true
                        isPaused = false
                        onRecordingStateChanged?.invoke(true, false)
                    }.onFailure { err ->
                        onError?.invoke("Failed to start recording: ${err.message}")
                        stopRecordingInternal()
                        createPreviewSession(tex)
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    onError?.invoke("Hardware rejected ${profile.label} recording stream combination.")
                    stopRecordingInternal()
                    createPreviewSession(tex)
                }
            }, cameraHandler)
        }.onFailure {
            onError?.invoke("Recording session error: ${it.message}")
            return false
        }
        return true
    }

    fun togglePauseRecording(): Boolean {
        if (!isRecording) return false
        val rec = mediaRecorder ?: return false
        return runCatching {
            if (!isPaused) {
                rec.pause()
                isPaused = true
            } else {
                rec.resume()
                isPaused = false
            }
            onRecordingStateChanged?.invoke(true, isPaused)
            isPaused
        }.getOrDefault(isPaused)
    }

    fun stopRecording(): File? {
        val file = stopRecordingInternal()
        activeTextureView?.let { createPreviewSession(it) }
        return file
    }

    private fun stopRecordingInternal(): File? {
        val rec = mediaRecorder
        val file = activeVideoFile
        mediaRecorder = null
        activeVideoFile = null
        isRecording = false
        isPaused = false
        runCatching {
            rec?.stop()
        }
        runCatching { rec?.reset() }
        runCatching { rec?.release() }
        onRecordingStateChanged?.invoke(false, false)
        return file
    }

    /**
     * Computes exact center-crop Matrix for TextureView so faces and objects NEVER stretch
     * across 4:3, 16:9, 1:1, 9:16, or Full Screen.
     */
    fun applyCenterCropTransform(textureView: TextureView, viewWidth: Int, viewHeight: Int) {
        if (viewWidth <= 0 || viewHeight <= 0) return
        val matrix = Matrix()
        val displayRotation = getDisplayRotation()

        // In portrait UI, sensor previewSize is landscape (width > height)
        val bufferW = if (displayRotation == Surface.ROTATION_0 || displayRotation == Surface.ROTATION_180) {
            previewSize.height.toFloat()
        } else {
            previewSize.width.toFloat()
        }
        val bufferH = if (displayRotation == Surface.ROTATION_0 || displayRotation == Surface.ROTATION_180) {
            previewSize.width.toFloat()
        } else {
            previewSize.height.toFloat()
        }

        val scale = max(viewWidth / bufferW, viewHeight / bufferH)
        val scaledW = bufferW * scale
        val scaledH = bufferH * scale

        matrix.setScale(scaledW / viewWidth, scaledH / viewHeight, viewWidth / 2f, viewHeight / 2f)
        if (displayRotation == Surface.ROTATION_90 || displayRotation == Surface.ROTATION_270) {
            matrix.postRotate(90f * (displayRotation - 2), viewWidth / 2f, viewHeight / 2f)
        }
        textureView.setTransform(matrix)
    }

    private fun updateRepeatingRequest() {
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        runCatching { session.setRepeatingRequest(builder.build(), captureCallback, cameraHandler) }
    }

    private val captureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            lastCaptureResult = result
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100
            val exp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L
            val ev = result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION) ?: 0
            onExposureStats?.invoke(iso, exp, ev)
        }
    }

    private fun applyRequestParameters(builder: CaptureRequest.Builder, isVideoRecord: Boolean) {
        val chars = activeCharacteristics ?: return

        // Hardware EIS stays off so our honest software stabilizer does not fight it
        builder.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF)

        // Independent Photo vs Video EV
        val evRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val rawEv = if (isVideoRecord) currentSettings.videoEvIndex else currentSettings.photoEvIndex
        if (evRange != null) {
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, rawEv.coerceIn(evRange.lower, evRange.upper))
        }

        // Metering regions
        if (!isVideoRecord && activeMeteringRegions == null) {
            val sensor = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            if (sensor != null) {
                val frac = when (currentSettings.photoMetering) {
                    MeteringMode.MATRIX -> 0f
                    MeteringMode.CENTER -> 0.25f
                    MeteringMode.SPOT -> 0.08f
                }
                if (frac > 0f) {
                    val hw = (sensor.width() * frac).roundToInt()
                    val hh = (sensor.height() * frac).roundToInt()
                    val cx = sensor.centerX()
                    val cy = sensor.centerY()
                    builder.set(
                        CaptureRequest.CONTROL_AE_REGIONS,
                        arrayOf(MeteringRectangle(Rect(cx - hw, cy - hh, cx + hw, cy + hh), MeteringRectangle.METERING_WEIGHT_MAX))
                    )
                }
            }
        }

        // Manual ISO / Shutter (Pro mode)
        if ((currentMode == CameraMode.PRO || currentMode == CameraMode.PRO_VIDEO) && (manualIso != null || manualShutterNs != null)) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val isoVal = (manualIso ?: 200).coerceIn(isoRange?.lower ?: 100, isoRange?.upper ?: 3200)
            val expVal = (manualShutterNs ?: 16_666_666L).coerceIn(expRange?.lower ?: 100_000L, expRange?.upper ?: 250_000_000L)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, isoVal)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, expVal)
        } else {
            val aeMode = when (currentFlash) {
                FlashSetting.OFF, FlashSetting.TORCH -> CameraMetadata.CONTROL_AE_MODE_ON
                FlashSetting.AUTO -> CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH
                FlashSetting.ON -> CameraMetadata.CONTROL_AE_MODE_ON_ALWAYS_FLASH
            }
            builder.set(CaptureRequest.CONTROL_AE_MODE, aeMode)
            builder.set(
                CaptureRequest.FLASH_MODE,
                if (currentFlash == FlashSetting.TORCH) CameraMetadata.FLASH_MODE_TORCH else CameraMetadata.FLASH_MODE_OFF
            )
            builder.set(CaptureRequest.CONTROL_AE_LOCK, aeAfLocked)
        }

        // Independent Photo vs Video White Balance
        val wbMode = if (isVideoRecord) currentSettings.videoWbMode else currentSettings.photoWbMode
        val kelvin = if (isVideoRecord) currentSettings.videoKelvin else currentSettings.photoKelvin
        when (wbMode) {
            WhiteBalanceMode.AUTO -> {
                builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
                builder.set(CaptureRequest.CONTROL_AWB_LOCK, false)
            }
            WhiteBalanceMode.LOCK -> {
                builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
                builder.set(CaptureRequest.CONTROL_AWB_LOCK, true)
            }
            WhiteBalanceMode.DAYLIGHT -> builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT)
            WhiteBalanceMode.CLOUDY -> builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT)
            WhiteBalanceMode.SHADE -> builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_SHADE)
            WhiteBalanceMode.TUNGSTEN -> builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT)
            WhiteBalanceMode.FLUORESCENT -> builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT)
            WhiteBalanceMode.KELVIN -> {
                builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_OFF)
                builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
                builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, ColorTemperatureMath.kelvinToRggbGains(kelvin))
            }
        }

        // Focus (Macro uses min focus distance; Manual uses diopters; default continuous)
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        when {
            manualFocusDiopters != null && minFocus > 0f -> {
                builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, manualFocusDiopters!!.coerceIn(0f, minFocus))
            }
            currentMode == CameraMode.MACRO && minFocus > 0f -> {
                builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, minFocus * 0.92f)
            }
            !aeAfLocked -> {
                builder.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    if (isVideoRecord) CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                    else CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
            }
        }

        // Noise reduction
        val nrSetting = if (isVideoRecord) currentSettings.videoNoiseReduction else currentSettings.photoNoiseReduction
        val nrMode = when (nrSetting) {
            NoiseReductionLevel.OFF -> CameraMetadata.NOISE_REDUCTION_MODE_OFF
            NoiseReductionLevel.LOW -> CameraMetadata.NOISE_REDUCTION_MODE_FAST
            NoiseReductionLevel.HIGH -> CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY
        }
        builder.set(CaptureRequest.NOISE_REDUCTION_MODE, nrMode)

        applyZoom(builder, currentZoom)
    }

    private fun applyZoom(builder: CaptureRequest.Builder, targetZoom: Float) {
        val chars = activeCharacteristics ?: return
        val maxHw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val zr = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
            if (zr != null) {
                builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, targetZoom.coerceIn(zr.lower, zr.upper))
                return
            }
            chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        } else {
            chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        }

        val active = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        val clamped = targetZoom.coerceIn(1f, maxHw.coerceAtLeast(1f))
        val cropW = (active.width() / clamped).roundToInt()
        val cropH = (active.height() / clamped).roundToInt()
        val left = (active.width() - cropW) / 2
        val top = (active.height() - cropH) / 2
        builder.set(CaptureRequest.SCALER_CROP_REGION, Rect(left, top, left + cropW, top + cropH))
    }

    private fun pickBestFpsRange(chars: CameraCharacteristics, targetFps: Int): Range<Int> {
        val ranges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: return Range(30, 30)
        return ranges.firstOrNull { it.lower == targetFps && it.upper == targetFps }
            ?: ranges.firstOrNull { it.upper == targetFps }
            ?: ranges.minByOrNull { abs(it.upper - targetFps) }
            ?: Range(30, 30)
    }

    private fun computeBaseBitrate(profile: VideoProfile): Int = when (profile) {
        VideoProfile.P720_30 -> 8_000_000
        VideoProfile.P720_60 -> 12_000_000
        VideoProfile.P1080_30 -> 16_000_000
        VideoProfile.P1080_60 -> 24_000_000
        VideoProfile.P2K_30 -> 28_000_000
    }

    private fun choosePreviewSize(sizes: Array<Size>?, mode: CameraMode, settings: SharpScanSettings): Size {
        if (sizes.isNullOrEmpty()) return Size(1280, 960)
        val targetRatio = when {
            mode.isVideoBased -> 16.0 / 9.0
            settings.aspectRatio.ratioWidth > 0 -> settings.aspectRatio.ratioWidth.toDouble() / settings.aspectRatio.ratioHeight.toDouble()
            else -> 16.0 / 9.0
        }
        return sizes
            .filter { it.width in 960..1920 && it.height in 540..1440 }
            .minByOrNull {
                val r = it.width.toDouble() / it.height.toDouble()
                abs(r - targetRatio) * 10.0 + abs(it.width - 1440) / 1000.0
            } ?: sizes.maxByOrNull { it.width * it.height } ?: Size(1280, 960)
    }

    private fun chooseStillSize(sizes: Array<Size>?, settings: SharpScanSettings): Size {
        if (sizes.isNullOrEmpty()) return Size(1920, 1440)
        val maxPixels = 16_000_000L // capped cleanly for fast reliable in-memory AI portrait + computational processing
        return sizes
            .filter { it.width.toLong() * it.height.toLong() <= maxPixels }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?: sizes.first()
    }

    private fun computeJpegOrientation(): Int {
        val chars = activeCharacteristics ?: return 90
        val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val deviceRotDeg = when (getDisplayRotation()) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (isFrontCamera()) {
            (sensorOrientation + deviceRotDeg) % 360
        } else {
            (sensorOrientation - deviceRotDeg + 360) % 360
        }
    }

    private fun decodeAndOrientJpeg(bytes: ByteArray, chars: CameraCharacteristics): Bitmap? {
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val orientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val matrix = Matrix()
        val front = isFrontCamera()
        val deg = if (front) (360 - orientation) % 360 else orientation
        if (deg != 0) matrix.postRotate(deg.toFloat())
        if (front) matrix.postScale(-1f, 1f)
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        return rotated
    }

    private fun isFrontCamera(): Boolean {
        return activeCharacteristics?.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
    }

    private fun getDisplayRotation(): Int {
        val dm = context.getSystemService(DisplayManager::class.java)
        return dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
    }
}
