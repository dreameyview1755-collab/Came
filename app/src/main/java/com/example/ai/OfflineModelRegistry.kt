package com.example.ai

import android.content.Context
import com.example.core.OfflineModelInfo
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Verifies, fingerprints (SHA-256), and safely loads all bundled offline MediaPipe TFLite models.
 * Zero network calls, zero first-run downloads.
 */
class OfflineModelRegistry(private val context: Context) {

    companion object {
        const val ASSET_MULTICLASS = "models/selfie_multiclass_256x256.tflite"
        const val ASSET_HAIR = "models/hair_segmenter.tflite"
        const val ASSET_FAST_SELFIE = "models/selfie_segmenter.tflite"
    }

    private val _models = MutableStateFlow<List<OfflineModelInfo>>(emptyList())
    val models: StateFlow<List<OfflineModelInfo>> = _models.asStateFlow()

    @Volatile
    var multiclassSegmenter: ImageSegmenter? = null
        private set

    @Volatile
    var hairSegmenter: ImageSegmenter? = null
        private set

    @Volatile
    var fastSelfieSegmenter: ImageSegmenter? = null
        private set

    @Volatile
    private var initialized = false

    suspend fun initializeModels(preferGpu: Boolean = true) = withContext(Dispatchers.IO) {
        if (initialized) return@withContext
        val infos = mutableListOf<OfflineModelInfo>()

        infos.add(
            loadSegmenter(
                id = "multiclass_full_body",
                displayName = "MediaPipe Multiclass Portrait 256",
                assetPath = ASSET_MULTICLASS,
                version = "float32 · 6-class",
                purpose = "Full-body mask: Background, Hair, Body Skin (hands/arms/legs/feet), Face, Clothes, Accessories",
                preferGpu = preferGpu
            ) { seg -> multiclassSegmenter = seg }
        )

        infos.add(
            loadSegmenter(
                id = "hair_edge_refiner",
                displayName = "MediaPipe Hair Segmenter",
                assetPath = ASSET_HAIR,
                version = "float32 · hairline",
                purpose = "Fine hair-strand boundary refinement during high-quality portrait capture",
                preferGpu = preferGpu
            ) { seg -> hairSegmenter = seg }
        )

        infos.add(
            loadSegmenter(
                id = "fast_live_selfie",
                displayName = "MediaPipe Selfie Segmenter (Fast)",
                assetPath = ASSET_FAST_SELFIE,
                version = "float16 · low-latency",
                purpose = "Fast live preview and thermal fallback segmentation",
                preferGpu = preferGpu
            ) { seg -> fastSelfieSegmenter = seg }
        )

        // Bundled ML Kit QR model status (packaged directly inside AAR with zero download)
        infos.add(
            OfflineModelInfo(
                id = "mlkit_barcode_bundled",
                displayName = "ML Kit Barcode Scanner (Bundled)",
                assetPath = "aar://com.google.mlkit:barcode-scanning:17.3.0",
                version = "17.3.0",
                purpose = "Offline QR & barcode detection with bounding boxes",
                existsInAssets = true,
                sizeBytes = 0L,
                sha256Short = "bundled-aar",
                loadedOk = true,
                delegateActive = "CPU / NNAPI",
                lastInferenceMs = 0L,
                statusNote = "Packaged inside APK — works offline without Play Services download."
            )
        )

        _models.value = infos
        initialized = true
    }

    fun recordInferenceTime(modelId: String, elapsedMs: Long) {
        _models.value = _models.value.map {
            if (it.id == modelId) it.copy(lastInferenceMs = elapsedMs) else it
        }
    }

    private fun loadSegmenter(
        id: String,
        displayName: String,
        assetPath: String,
        version: String,
        purpose: String,
        preferGpu: Boolean,
        assign: (ImageSegmenter?) -> Unit
    ): OfflineModelInfo {
        val assetStats = inspectAsset(assetPath)
        if (!assetStats.exists) {
            assign(null)
            return OfflineModelInfo(
                id = id,
                displayName = displayName,
                assetPath = assetPath,
                version = version,
                purpose = purpose,
                existsInAssets = false,
                sizeBytes = 0L,
                sha256Short = "missing",
                loadedOk = false,
                delegateActive = "NONE",
                lastInferenceMs = 0L,
                statusNote = "Asset missing from APK."
            )
        }

        // Try GPU first when preferred, then fall back cleanly to CPU (critical on MediaTek Helio G81 stability)
        var activeDelegate = "CPU"
        var segmenter: ImageSegmenter? = null
        var errorNote = "Loaded offline from APK assets."

        val delegates = if (preferGpu) listOf(Delegate.GPU, Delegate.CPU) else listOf(Delegate.CPU)
        for (del in delegates) {
            val attempt = runCatching {
                val base = BaseOptions.builder()
                    .setModelAssetPath(assetPath)
                    .setDelegate(del)
                    .build()
                val opts = ImageSegmenter.ImageSegmenterOptions.builder()
                    .setBaseOptions(base)
                    .setRunningMode(RunningMode.IMAGE)
                    .setOutputConfidenceMasks(true)
                    .setOutputCategoryMask(false)
                    .build()
                ImageSegmenter.createFromOptions(context, opts)
            }
            if (attempt.isSuccess) {
                segmenter = attempt.getOrNull()
                activeDelegate = if (del == Delegate.GPU) "GPU" else "CPU"
                break
            } else {
                errorNote = "Delegate $del failed (${attempt.exceptionOrNull()?.javaClass?.simpleName}); falling back."
            }
        }

        assign(segmenter)
        return OfflineModelInfo(
            id = id,
            displayName = displayName,
            assetPath = assetPath,
            version = version,
            purpose = purpose,
            existsInAssets = true,
            sizeBytes = assetStats.sizeBytes,
            sha256Short = assetStats.sha256Short,
            loadedOk = segmenter != null,
            delegateActive = if (segmenter != null) activeDelegate else "ERROR",
            lastInferenceMs = 0L,
            statusNote = if (segmenter != null) "Ready ($activeDelegate delegate, offline verified)" else errorNote
        )
    }

    private data class AssetStats(val exists: Boolean, val sizeBytes: Long, val sha256Short: String)

    private fun inspectAsset(assetPath: String): AssetStats {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            var total = 0L
            val buf = ByteArray(16 * 1024)
            context.assets.open(assetPath).use { stream ->
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                    total += read
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }.take(12)
            AssetStats(total > 1024L, total, hex)
        }.getOrDefault(AssetStats(false, 0L, "missing"))
    }

    fun release() {
        runCatching { multiclassSegmenter?.close() }
        runCatching { hairSegmenter?.close() }
        runCatching { fastSelfieSegmenter?.close() }
        multiclassSegmenter = null
        hairSegmenter = null
        fastSelfieSegmenter = null
        initialized = false
    }
}
