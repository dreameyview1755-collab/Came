package com.example.ai

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import com.example.core.PortraitDiagnosticView
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Multi-stage full-body portrait segmentation & alpha-matte refinement pipeline.
 *
 * Uses bundled MediaPipe selfie_multiclass_256x256.tflite:
 *   Class 0 = Background
 *   Class 1 = Hair
 *   Class 2 = Body Skin (arms, hands, fingers, legs, feet)
 *   Class 3 = Face Skin
 *   Class 4 = Clothes
 *   Class 5 = Others / Accessories (shoes, bags, objects held)
 *
 * Optional secondary pass uses hair_segmenter.tflite for crisp hair edges.
 * Critical foreground protection rule: uncertain pixels ALWAYS bias toward sharp foreground
 * so hands, fingers, legs, shoes, hair tips, and clothing edges never blur accidentally.
 */
data class SegmentationMaskResult(
    val width: Int,
    val height: Int,
    /** Final refined foreground alpha matte in [0f..1f] where 1.0 = definitely sharp person */
    val alpha: FloatArray,
    /** Dominant class ID per pixel (0=bg, 1=hair, 2=body-skin, 3=face-skin, 4=clothes, 5=others) */
    val classIds: ByteArray,
    /** Skin probability per pixel [0..1] for non-whitening portrait beauty/skin tools */
    val skinMask: FloatArray,
    /** Face-skin probability per pixel [0..1] for subtle face lighting */
    val faceMask: FloatArray,
    val usedModelId: String,
    val inferenceMs: Long,
    val subjectCoverage: Float
)

class PortraitSegmentationPipeline(private val registry: OfflineModelRegistry) {

    private var prevLiveAlpha: FloatArray? = null
    private var prevLiveW = 0
    private var prevLiveH = 0

    fun resetTemporalState() {
        prevLiveAlpha = null
        prevLiveW = 0
        prevLiveH = 0
    }

    fun segment(
        source: Bitmap,
        highQualityHairRefine: Boolean,
        isLivePreview: Boolean,
        maskLongSide: Int = if (isLivePreview) 224 else 384
    ): SegmentationMaskResult? {
        val start = SystemClock.elapsedRealtime()
        val aspect = source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
        val mw: Int
        val mh: Int
        if (source.width >= source.height) {
            mw = maskLongSide
            mh = (maskLongSide / aspect).roundToInt().coerceAtLeast(64)
        } else {
            mh = maskLongSide
            mw = (maskLongSide * aspect).roundToInt().coerceAtLeast(64)
        }

        val scaled = Bitmap.createScaledBitmap(source, mw, mh, true)
        val n = mw * mh
        val rawFg = FloatArray(n)
        val classIds = ByteArray(n)
        val skinMask = FloatArray(n)
        val faceMask = FloatArray(n)

        val multiSeg = if (!isLivePreview || registry.multiclassSegmenter != null) registry.multiclassSegmenter else null
        var usedModel = "none"

        if (multiSeg != null && (!isLivePreview || !shouldPreferFast(maskLongSide))) {
            val res = runCatching {
                val mpImg = BitmapImageBuilder(scaled).build()
                multiSeg.segment(mpImg)
            }.getOrNull()
            val masksOpt = res?.confidenceMasks()
            if (masksOpt != null && masksOpt.isPresent && masksOpt.get().size >= 5) {
                val masks = masksOpt.get()
                val numClasses = masks.size
                val floatArrays = masks.map { extractFloatMask(it, mw, mh) }

                for (i in 0 until n) {
                    val pBg = floatArrays[0][i]
                    val pHair = if (numClasses > 1) floatArrays[1][i] else 0f
                    val pBodySkin = if (numClasses > 2) floatArrays[2][i] else 0f
                    val pFaceSkin = if (numClasses > 3) floatArrays[3][i] else 0f
                    val pClothes = if (numClasses > 4) floatArrays[4][i] else 0f
                    val pOthers = if (numClasses > 5) floatArrays[5][i] else 0f

                    // Full-body fusion: preserve EVERY non-background part generously
                    val sumFg = (pHair + pBodySkin * 1.18f + pFaceSkin * 1.15f + pClothes * 1.08f + pOthers * 1.12f)
                        .coerceIn(0f, 1f)
                    val invBg = (1f - pBg).coerceIn(0f, 1f)
                    rawFg[i] = max(invBg, sumFg)

                    skinMask[i] = (pBodySkin + pFaceSkin).coerceIn(0f, 1f)
                    faceMask[i] = pFaceSkin.coerceIn(0f, 1f)

                    var bestCls = 0
                    var bestVal = pBg
                    if (pHair > bestVal) { bestVal = pHair; bestCls = 1 }
                    if (pBodySkin > bestVal) { bestVal = pBodySkin; bestCls = 2 }
                    if (pFaceSkin > bestVal) { bestVal = pFaceSkin; bestCls = 3 }
                    if (pClothes > bestVal) { bestVal = pClothes; bestCls = 4 }
                    if (pOthers > bestVal) { bestVal = pOthers; bestCls = 5 }
                    classIds[i] = bestCls.toByte()
                }
                usedModel = "multiclass_full_body"
            }
        }

        // Fast selfie segmenter fallback (live preview thermal savings or if multiclass failed)
        if (usedModel == "none") {
            val fast = registry.fastSelfieSegmenter
            if (fast != null) {
                val res = runCatching {
                    val mpImg = BitmapImageBuilder(scaled).build()
                    fast.segment(mpImg)
                }.getOrNull()
                val masksOpt = res?.confidenceMasks()
                if (masksOpt != null && masksOpt.isPresent && masksOpt.get().isNotEmpty()) {
                    val fgArr = extractFloatMask(masksOpt.get()[0], mw, mh)
                    for (i in 0 until n) {
                        rawFg[i] = fgArr[i]
                        classIds[i] = if (fgArr[i] > 0.45f) 4 else 0
                    }
                    usedModel = "fast_live_selfie"
                }
            }
        }

        if (usedModel == "none") {
            if (scaled !== source) scaled.recycle()
            return null
        }

        // Stage 2: Optional Hair-Edge Refinement Pass (high quality capture)
        if (highQualityHairRefine) {
            val hairSeg = registry.hairSegmenter
            if (hairSeg != null) {
                val hRes = runCatching {
                    hairSeg.segment(BitmapImageBuilder(scaled).build())
                }.getOrNull()
                val hOpt = hRes?.confidenceMasks()
                if (hOpt != null && hOpt.isPresent && hOpt.get().size >= 2) {
                    val hProb = extractFloatMask(hOpt.get()[1], mw, mh)
                    for (i in 0 until n) {
                        if (hProb[i] > 0.25f) {
                            // Protect fine hair strands conservatively
                            rawFg[i] = max(rawFg[i], (hProb[i] * 1.15f).coerceIn(0f, 1f))
                            if (hProb[i] > 0.55f) classIds[i] = 1
                        }
                    }
                }
            }
        }

        // Stage 3: Critical Foreground Protection Rule + Extremity Safety Dilation
        // Uncertain band [0.16 .. 0.72] is conservatively lifted toward foreground so
        // fingers, hands, feet, shoes, and patterned clothing edges stay sharp.
        val protected = FloatArray(n)
        for (i in 0 until n) {
            val p = rawFg[i]
            val cls = classIds[i].toInt()
            val lifted = when {
                cls == 2 || cls == 3 -> smoothstep(0.08f, 0.46f, p) // hands, arms, legs, face strongly protected
                cls == 5 -> smoothstep(0.10f, 0.50f, p)             // shoes, accessories, held objects
                cls == 1 -> smoothstep(0.12f, 0.52f, p)             // hair strands
                else -> smoothstep(0.16f, 0.62f, p)                 // clothes & general boundary
            }
            protected[i] = lifted
        }

        val dilated = extremitySafetyDilate(protected, classIds, mw, mh)

        // Stage 4: Joint Bilateral / Edge-Aware Alpha Matte Refinement using source RGB edges
        val guidePixels = IntArray(n)
        scaled.getPixels(guidePixels, 0, mw, 0, 0, mw, mh)
        val refined = jointBilateralRefine(dilated, guidePixels, mw, mh, radius = if (isLivePreview) 1 else 2)

        // Stage 5: Temporal EMA smoothing for live preview / video (eliminates flicker)
        val finalAlpha = if (isLivePreview) {
            val prev = prevLiveAlpha
            if (prev != null && prevLiveW == mw && prevLiveH == mh) {
                val blended = FloatArray(n)
                for (i in 0 until n) {
                    val delta = abs(refined[i] - prev[i])
                    // Fast motion snaps quickly; static edges smooth strongly to stop flicker
                    val alphaWeight = if (delta > 0.35f) 0.72f else 0.36f
                    blended[i] = prev[i] * (1f - alphaWeight) + refined[i] * alphaWeight
                }
                prevLiveAlpha = blended
                blended
            } else {
                prevLiveAlpha = refined.copyOf()
                prevLiveW = mw
                prevLiveH = mh
                refined
            }
        } else {
            refined
        }

        if (scaled !== source) scaled.recycle()

        var fgCount = 0
        for (i in 0 until n) if (finalAlpha[i] > 0.45f) fgCount++
        val coverage = fgCount.toFloat() / n.coerceAtLeast(1)

        val elapsed = SystemClock.elapsedRealtime() - start
        registry.recordInferenceTime(usedModel, elapsed)

        return SegmentationMaskResult(
            width = mw,
            height = mh,
            alpha = finalAlpha,
            classIds = classIds,
            skinMask = skinMask,
            faceMask = faceMask,
            usedModelId = usedModel,
            inferenceMs = elapsed,
            subjectCoverage = coverage
        )
    }

    /**
     * Renders the internal Portrait Diagnostic Mask overlay so the user can directly verify
     * that hands, fingers, feet, hair, shoes, and clothing remain protected.
     */
    fun renderDiagnosticOverlay(mask: SegmentationMaskResult, mode: PortraitDiagnosticView): Bitmap {
        val out = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888)
        val n = mask.width * mask.height
        val px = IntArray(n)
        for (i in 0 until n) {
            val a = mask.alpha[i]
            px[i] = when (mode) {
                PortraitDiagnosticView.OFF -> Color.TRANSPARENT
                PortraitDiagnosticView.MASK_OVERLAY -> {
                    if (a >= 0.7f) Color.argb(95, 102, 217, 232) // protected sharp foreground (cyan)
                    else if (a >= 0.2f) Color.argb(120, 238, 210, 151) // uncertain transition (ivory)
                    else Color.argb(125, 229, 72, 77) // blurred background (muted red)
                }
                PortraitDiagnosticView.CLASS_MAP -> {
                    when (mask.classIds[i].toInt()) {
                        1 -> Color.argb(135, 255, 200, 90)  // Hair
                        2 -> Color.argb(145, 110, 235, 175) // Body skin (arms/hands/legs/feet)
                        3 -> Color.argb(145, 102, 217, 232) // Face skin
                        4 -> Color.argb(130, 180, 170, 240) // Clothes
                        5 -> Color.argb(140, 245, 165, 110) // Accessories / shoes
                        else -> Color.argb(115, 20, 22, 28) // Background
                    }
                }
            }
        }
        out.setPixels(px, 0, mask.width, 0, 0, mask.width, mask.height)
        return out
    }

    private fun shouldPreferFast(maskLongSide: Int): Boolean = maskLongSide <= 180

    private fun extractFloatMask(mpImage: com.google.mediapipe.framework.image.MPImage, targetW: Int, targetH: Int): FloatArray {
        val buf = ByteBufferExtractor.extract(mpImage).order(ByteOrder.nativeOrder())
        buf.rewind()
        val floatBuf = buf.asFloatBuffer()
        val srcW = mpImage.width
        val srcH = mpImage.height
        val raw = FloatArray(srcW * srcH)
        floatBuf.get(raw)
        if (srcW == targetW && srcH == targetH) return raw

        val out = FloatArray(targetW * targetH)
        for (y in 0 until targetH) {
            val sy = (y.toFloat() / targetH) * (srcH - 1)
            val y0 = sy.toInt().coerceIn(0, srcH - 1)
            val y1 = min(y0 + 1, srcH - 1)
            val fy = sy - y0
            for (x in 0 until targetW) {
                val sx = (x.toFloat() / targetW) * (srcW - 1)
                val x0 = sx.toInt().coerceIn(0, srcW - 1)
                val x1 = min(x0 + 1, srcW - 1)
                val fx = sx - x0
                val v00 = raw[y0 * srcW + x0]
                val v10 = raw[y0 * srcW + x1]
                val v01 = raw[y1 * srcW + x0]
                val v11 = raw[y1 * srcW + x1]
                out[y * targetW + x] = (v00 * (1 - fx) + v10 * fx) * (1 - fy) + (v01 * (1 - fx) + v11 * fx) * fy
            }
        }
        return out
    }

    private fun extremitySafetyDilate(alpha: FloatArray, classIds: ByteArray, w: Int, h: Int): FloatArray {
        val out = alpha.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val cls = classIds[idx].toInt()
                // Expand slightly only near skin, hair, shoes, or strong edge
                if (cls == 1 || cls == 2 || cls == 3 || cls == 5 || alpha[idx] in 0.12f..0.75f) {
                    var mx = alpha[idx]
                    mx = max(mx, alpha[idx - 1])
                    mx = max(mx, alpha[idx + 1])
                    mx = max(mx, alpha[idx - w])
                    mx = max(mx, alpha[idx + w])
                    out[idx] = max(alpha[idx], mx * 0.90f)
                }
            }
        }
        return out
    }

    private fun jointBilateralRefine(alpha: FloatArray, rgb: IntArray, w: Int, h: Int, radius: Int): FloatArray {
        val out = FloatArray(w * h)
        val sigmaColor = 28f * 28f * 2f
        val sigmaSpace = (radius * radius * 1.5f).coerceAtLeast(1f)
        for (y in 0 until h) {
            val yMin = max(0, y - radius)
            val yMax = min(h - 1, y + radius)
            for (x in 0 until w) {
                val cIdx = y * w + x
                val cPx = rgb[cIdx]
                val cr = (cPx shr 16) and 0xFF
                val cg = (cPx shr 8) and 0xFF
                val cb = cPx and 0xFF

                var sumW = 0f
                var sumA = 0f
                val xMin = max(0, x - radius)
                val xMax = min(w - 1, x + radius)
                for (ny in yMin..yMax) {
                    val dy = (ny - y).toFloat()
                    for (nx in xMin..xMax) {
                        val nIdx = ny * w + nx
                        val nPx = rgb[nIdx]
                        val dr = ((nPx shr 16) and 0xFF) - cr
                        val dg = ((nPx shr 8) and 0xFF) - cg
                        val db = (nPx and 0xFF) - cb
                        val cDist = (dr * dr + dg * dg + db * db).toFloat()
                        val sDist = dy * dy + (nx - x) * (nx - x)
                        val wgt = exp(-(cDist / sigmaColor) - (sDist / sigmaSpace))
                        sumW += wgt
                        sumA += wgt * alpha[nIdx]
                    }
                }
                out[cIdx] = if (sumW > 0f) (sumA / sumW).coerceIn(0f, 1f) else alpha[cIdx]
            }
        }
        return out
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
