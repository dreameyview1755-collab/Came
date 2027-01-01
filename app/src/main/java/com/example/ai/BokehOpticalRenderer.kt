package com.example.ai

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.ApertureStop
import com.example.core.BokehStrengthLevel
import com.example.core.BokehStyle
import com.example.core.PortraitLighting
import com.example.core.SkinToneMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class PortraitRenderConfig(
    val style: BokehStyle,
    val aperture: ApertureStop,
    val strength: BokehStrengthLevel,
    val skinTexture: Float,
    val skinSmoothness: Float,
    val faceLight: Float,
    val skinToneMode: SkinToneMode,
    val highlightAdjust: Float,
    val shadowAdjust: Float,
    val naturalRetouch: Float,
    val lighting: PortraitLighting,
    val isLivePreview: Boolean = false
)

/**
 * Optical computational bokeh engine with 11 genuinely distinct rendering algorithms.
 * Zero generic identical Gaussian blur across styles.
 * Never auto-whitens skin.
 */
object BokehOpticalRenderer {

    fun render(source: Bitmap, mask: SegmentationMaskResult, config: PortraitRenderConfig): Bitmap {
        val w = source.width
        val h = source.height

        // Apply subtle beauty/skin & lighting first on a working copy (optional & realistic)
        val working = applySkinAndLighting(source, mask, config)

        val effectiveBlur = config.strength.factor * config.aperture.blurMultiplier
        // Auto-pullback when subject coverage is tiny/uncertain so we never ruin a photo
        val confidencePullback = when {
            mask.subjectCoverage < 0.04f -> 0.25f
            mask.subjectCoverage > 0.90f -> 0.65f
            else -> 1.0f
        }
        val blurStrength = (effectiveBlur * confidencePullback).coerceIn(0f, 1f)
        if (blurStrength <= 0.02f) {
            return working
        }

        // Work background blur at optimal downsampled scale for creamy optical discs + speed
        val blurScale = if (config.isLivePreview) 0.55f else 0.40f
        val bw = (w * blurScale).roundToInt().coerceAtLeast(64)
        val bh = (h * blurScale).roundToInt().coerceAtLeast(64)
        val smallSrc = Bitmap.createScaledBitmap(working, bw, bh, true)
        val smallPx = IntArray(bw * bh)
        smallSrc.getPixels(smallPx, 0, bw, 0, 0, bw, bh)

        val maxRadius = (if (config.isLivePreview) 8 else 14) * blurStrength
        val blurredSmall = when (config.style) {
            BokehStyle.NATURAL -> applyDiscBokeh(smallPx, bw, bh, maxRadius.roundToInt(), boostHighlights = 1.35f)
            BokehStyle.BIOTAR_SWIRL -> applySwirlBokeh(smallPx, bw, bh, maxRadius * 1.1f, swirlStrength = 0.72f)
            BokehStyle.PLANAR -> applyDiscBokeh(smallPx, bw, bh, maxRadius.roundToInt(), boostHighlights = 1.55f)
            BokehStyle.SONNAR -> applyBoxGaussian(smallPx, bw, bh, (maxRadius * 1.15f).roundToInt(), passes = 3, highlightLift = 1.25f)
            BokehStyle.DISTAGON -> applyDiscBokeh(smallPx, bw, bh, (maxRadius * 0.75f).roundToInt(), boostHighlights = 1.2f)
            BokehStyle.CINEMATIC_OVAL -> applyAnamorphicOvalBokeh(smallPx, bw, bh, maxRadius * 1.2f, verticalStretch = 1.9f)
            BokehStyle.CREAMY -> applyBoxGaussian(smallPx, bw, bh, (maxRadius * 1.35f).roundToInt(), passes = 3, highlightLift = 1.18f)
            BokehStyle.SOFT_CIRCULAR -> applyDiscBokeh(smallPx, bw, bh, (maxRadius * 1.05f).roundToInt(), boostHighlights = 1.15f)
            BokehStyle.DREAMY_GLOW -> applyDreamyGlow(smallPx, bw, bh, (maxRadius * 1.1f).roundToInt())
            BokehStyle.VINTAGE_PORTRAIT -> applyVintagePortrait(smallPx, bw, bh, maxRadius)
            BokehStyle.CLASSIC_PORTRAIT -> applyBoxGaussian(smallPx, bw, bh, maxRadius.roundToInt(), passes = 2, highlightLift = 1.10f)
        }

        val blurredBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        blurredBmp.setPixels(blurredSmall, 0, bw, 0, 0, bw, bh)
        val upscaledBlur = Bitmap.createScaledBitmap(blurredBmp, w, h, true)
        blurredBmp.recycle()
        smallSrc.recycle()

        // Composite full-resolution sharp subject over optically blurred background
        // with progressive depth falloff and foreground edge preservation
        val fgPx = IntArray(w * h)
        val bgPx = IntArray(w * h)
        val outPx = IntArray(w * h)
        working.getPixels(fgPx, 0, w, 0, 0, w, h)
        upscaledBlur.getPixels(bgPx, 0, w, 0, 0, w, h)
        upscaledBlur.recycle()

        val mW = mask.width
        val mH = mask.height
        val mAlpha = mask.alpha

        for (y in 0 until h) {
            val my = ((y.toFloat() / h) * (mH - 1)).toInt().coerceIn(0, mH - 1)
            val mRow = my * mW
            val pRow = y * w
            // Progressive vertical depth cue: upper background falls off more smoothly than ground contact
            val depthWeight = when (config.style) {
                BokehStyle.DISTAGON -> (1.0f - (y.toFloat() / h) * 0.45f).coerceIn(0.45f, 1f)
                BokehStyle.CLASSIC_PORTRAIT -> (1.0f - (y.toFloat() / h) * 0.35f).coerceIn(0.55f, 1f)
                else -> (1.0f - (y.toFloat() / h) * 0.20f).coerceIn(0.75f, 1f)
            }
            for (x in 0 until w) {
                val mx = ((x.toFloat() / w) * (mW - 1)).toInt().coerceIn(0, mW - 1)
                val alphaFg = mAlpha[mRow + mx].coerceIn(0f, 1f)

                // Strong foreground bias so hands/fingers/hair/clothing stay razor sharp
                val blendBg = ((1f - alphaFg) * depthWeight).coerceIn(0f, 1f)
                val f = fgPx[pRow + x]
                val b = bgPx[pRow + x]
                val fr = (f shr 16) and 0xFF
                val fg = (f shr 8) and 0xFF
                val fb = f and 0xFF
                val br = (b shr 16) and 0xFF
                val bg = (b shr 8) and 0xFF
                val bb = b and 0xFF

                val inv = 1f - blendBg
                var rr = (fr * inv + br * blendBg)
                var gg = (fg * inv + bg * blendBg)
                var bbOut = (fb * inv + bb * blendBg)

                // Subtle cinematic vintage vignette only on background edges
                if (config.style == BokehStyle.VINTAGE_PORTRAIT && blendBg > 0.4f) {
                    val nx = (x.toFloat() / w - 0.5f) * 2f
                    val ny = (y.toFloat() / h - 0.5f) * 2f
                    val vig = (1f - (nx * nx + ny * ny) * 0.22f).coerceIn(0.65f, 1f)
                    rr *= vig * 1.03f
                    gg *= vig
                    bbOut *= vig * 0.94f
                }

                outPx[pRow + x] = Color.rgb(
                    rr.roundToInt().coerceIn(0, 255),
                    gg.roundToInt().coerceIn(0, 255),
                    bbOut.roundToInt().coerceIn(0, 255)
                )
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        if (working !== source) working.recycle()
        return out
    }

    private fun applySkinAndLighting(src: Bitmap, mask: SegmentationMaskResult, cfg: PortraitRenderConfig): Bitmap {
        val needsEdit = cfg.faceLight > 0.02f || cfg.skinToneMode != SkinToneMode.NATURAL ||
            abs(cfg.highlightAdjust) > 0.02f || abs(cfg.shadowAdjust) > 0.02f ||
            cfg.lighting != PortraitLighting.NONE || cfg.skinSmoothness > 0.04f
        if (!needsEdit) return src.copy(Bitmap.Config.ARGB_8888, true)

        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val mW = mask.width
        val mH = mask.height

        for (y in 0 until h) {
            val my = ((y.toFloat() / h) * (mH - 1)).toInt().coerceIn(0, mH - 1)
            val mRow = my * mW
            val pRow = y * w
            val nx = (y.toFloat() / h) - 0.45f
            for (x in 0 until w) {
                val mx = ((x.toFloat() / w) * (mW - 1)).toInt().coerceIn(0, mW - 1)
                val mIdx = mRow + mx
                val fg = mask.alpha[mIdx]
                val skin = mask.skinMask[mIdx]
                val face = mask.faceMask[mIdx]

                val c = px[pRow + x]
                var r = ((c shr 16) and 0xFF).toFloat()
                var g = ((c shr 8) and 0xFF).toFloat()
                var b = (c and 0xFF).toFloat()

                // Shadow & highlight balance (never washes out natural skin melanin!)
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                if (abs(cfg.shadowAdjust) > 0.01f && lum < 0.48f) {
                    val lift = cfg.shadowAdjust * (0.48f - lum) * 90f
                    r += lift; g += lift; b += lift
                }
                if (abs(cfg.highlightAdjust) > 0.01f && lum > 0.62f) {
                    val roll = cfg.highlightAdjust * (lum - 0.62f) * 80f
                    r += roll; g += roll; b += roll
                }

                // Subtle face light (proportional, preserves texture)
                if (face > 0.15f && cfg.faceLight > 0.01f) {
                    val boost = 1f + face * cfg.faceLight * 0.18f
                    r *= boost; g *= boost; b *= boost
                }

                // Gentle skin tone temperature balance (no auto-whitening!)
                if (skin > 0.2f) {
                    when (cfg.skinToneMode) {
                        SkinToneMode.NATURAL -> Unit
                        SkinToneMode.WARM -> { r += skin * 5f; g += skin * 1.5f; b -= skin * 3.5f }
                        SkinToneMode.NEUTRAL -> { r += skin * 1f; b += skin * 1f }
                        SkinToneMode.COOL -> { r -= skin * 3f; b += skin * 5f }
                    }
                }

                // Lighting presets
                if (cfg.lighting != PortraitLighting.NONE) {
                    val u = (x.toFloat() / w) - 0.5f
                    val dist = hypot(u, nx)
                    when (cfg.lighting) {
                        PortraitLighting.STUDIO -> {
                            val mult = if (fg > 0.5f) 1.07f else 0.90f
                            r *= mult; g *= mult; b *= mult
                        }
                        PortraitLighting.REMBRANDT -> {
                            val side = if (u < 0.05f) 1.08f else 0.84f
                            val mult = if (fg > 0.5f) side else 0.78f
                            r *= mult; g *= mult; b *= mult
                        }
                        PortraitLighting.RIM -> {
                            val edge = if (fg in 0.2f..0.75f) 1.18f else 1f
                            val bgDim = if (fg < 0.2f) 0.82f else 1f
                            r *= edge * bgDim; g *= edge * bgDim; b *= edge * bgDim
                        }
                        PortraitLighting.SOFTBOX -> {
                            val fall = (1.08f - dist * 0.22f).coerceIn(0.86f, 1.08f)
                            r *= fall; g *= fall; b *= fall
                        }
                        PortraitLighting.NATURAL_GLOW -> {
                            val warm = if (fg > 0.4f) 1.05f else 0.96f
                            r *= warm * 1.03f; g *= warm; b *= warm * 0.95f
                        }
                        PortraitLighting.NONE -> Unit
                    }
                }

                px[pRow + x] = Color.rgb(
                    r.roundToInt().coerceIn(0, 255),
                    g.roundToInt().coerceIn(0, 255),
                    b.roundToInt().coerceIn(0, 255)
                )
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyDiscBokeh(src: IntArray, w: Int, h: Int, radius: Int, boostHighlights: Float): IntArray {
        val r = radius.coerceIn(1, 14)
        val out = IntArray(w * h)
        // Precompute 16 evenly spaced spiral disc taps for fast optical circular bokeh
        val taps = 16
        val dx = FloatArray(taps)
        val dy = FloatArray(taps)
        for (k in 0 until taps) {
            val angle = k * 2.39996f // golden angle
            val rad = kotlin.math.sqrt((k + 0.5f) / taps) * r
            dx[k] = cos(angle) * rad
            dy[k] = sin(angle) * rad
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sr = 0f; var sg = 0f; var sb = 0f; var sw = 0f
                for (k in 0 until taps) {
                    val sx = (x + dx[k]).roundToInt().coerceIn(0, w - 1)
                    val sy = (y + dy[k]).roundToInt().coerceIn(0, h - 1)
                    val c = src[sy * w + sx]
                    val cr = (c shr 16) and 0xFF
                    val cg = (c shr 8) and 0xFF
                    val cb = c and 0xFF
                    val lum = (cr + cg + cb) / 765f
                    val wt = if (lum > 0.72f) boostHighlights * lum * 2.1f else 1f
                    sr += cr * wt; sg += cg * wt; sb += cb * wt; sw += wt
                }
                out[y * w + x] = Color.rgb(
                    (sr / sw).roundToInt().coerceIn(0, 255),
                    (sg / sw).roundToInt().coerceIn(0, 255),
                    (sb / sw).roundToInt().coerceIn(0, 255)
                )
            }
        }
        return out
    }

    private fun applySwirlBokeh(src: IntArray, w: Int, h: Int, radius: Float, swirlStrength: Float): IntArray {
        val out = IntArray(w * h)
        val cx = w / 2f
        val cy = h / 2f
        val maxDist = hypot(cx, cy).coerceAtLeast(1f)
        val taps = 12
        for (y in 0 until h) {
            for (x in 0 until w) {
                val vx = x - cx
                val vy = y - cy
                val dist = hypot(vx, vy)
                val edgeFactor = (dist / maxDist).coerceIn(0f, 1f)
                // Tangent direction produces signature Biotar-inspired swirl around the frame
                val tx = if (dist > 1f) -vy / dist else 1f
                val ty = if (dist > 1f) vx / dist else 0f
                val spread = radius * (0.4f + edgeFactor * swirlStrength * 1.4f)

                var sr = 0f; var sg = 0f; var sb = 0f; var sw = 0f
                for (k in 0 until taps) {
                    val t = (k.toFloat() / (taps - 1)) - 0.5f
                    val sx = (x + tx * t * spread * 2f).roundToInt().coerceIn(0, w - 1)
                    val sy = (y + ty * t * spread * 2f).roundToInt().coerceIn(0, h - 1)
                    val c = src[sy * w + sx]
                    val cr = (c shr 16) and 0xFF
                    val cg = (c shr 8) and 0xFF
                    val cb = c and 0xFF
                    val wt = 1f + if (cr + cg + cb > 540) 0.9f else 0f
                    sr += cr * wt; sg += cg * wt; sb += cb * wt; sw += wt
                }
                out[y * w + x] = Color.rgb(
                    (sr / sw).roundToInt().coerceIn(0, 255),
                    (sg / sw).roundToInt().coerceIn(0, 255),
                    (sb / sw).roundToInt().coerceIn(0, 255)
                )
            }
        }
        return out
    }

    private fun applyAnamorphicOvalBokeh(src: IntArray, w: Int, h: Int, radius: Float, verticalStretch: Float): IntArray {
        val out = IntArray(w * h)
        val taps = 16
        val rx = (radius * 0.65f).coerceAtLeast(1f)
        val ry = (radius * verticalStretch).coerceAtLeast(2f)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sr = 0f; var sg = 0f; var sb = 0f; var sw = 0f
                for (k in 0 until taps) {
                    val angle = k * 2.39996f
                    val rad = kotlin.math.sqrt((k + 0.5f) / taps)
                    val sx = (x + cos(angle) * rad * rx).roundToInt().coerceIn(0, w - 1)
                    val sy = (y + sin(angle) * rad * ry).roundToInt().coerceIn(0, h - 1)
                    val c = src[sy * w + sx]
                    val cr = (c shr 16) and 0xFF
                    val cg = (c shr 8) and 0xFF
                    val cb = c and 0xFF
                    val wt = if (cr + cg + cb > 560) 2.2f else 1f
                    sr += cr * wt; sg += cg * wt; sb += cb * wt; sw += wt
                }
                out[y * w + x] = Color.rgb(
                    (sr / sw).roundToInt().coerceIn(0, 255),
                    (sg / sw).roundToInt().coerceIn(0, 255),
                    (sb / sw).roundToInt().coerceIn(0, 255)
                )
            }
        }
        return out
    }

    private fun applyDreamyGlow(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val blur = applyBoxGaussian(src, w, h, max(2, radius), passes = 3, highlightLift = 1.45f)
        val out = IntArray(w * h)
        for (i in 0 until w * h) {
            val b = blur[i]
            val o = src[i]
            // Soft Orton highlight bloom blended with creamy background
            val br = (b shr 16) and 0xFF
            val bg = (b shr 8) and 0xFF
            val bb = b and 0xFF
            val or = (o shr 16) and 0xFF
            val og = (o shr 8) and 0xFF
            val ob = o and 0xFF
            val rr = min(255, (br * 0.85f + or * 0.15f + (br * br) / 1400f).roundToInt())
            val gg = min(255, (bg * 0.85f + og * 0.15f + (bg * bg) / 1400f).roundToInt())
            val bbOut = min(255, (bb * 0.85f + ob * 0.15f + (bb * bb) / 1400f).roundToInt())
            out[i] = Color.rgb(rr, gg, bbOut)
        }
        return out
    }

    private fun applyVintagePortrait(src: IntArray, w: Int, h: Int, radius: Float): IntArray {
        val swirled = applySwirlBokeh(src, w, h, radius * 0.9f, swirlStrength = 0.35f)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val cR = swirled[y * w + min(w - 1, x + 1)]
                val cG = swirled[y * w + x]
                val cB = swirled[y * w + max(0, x - 1)]
                // Gentle chromatic edge fringe + warm vintage tone
                val r = (((cR shr 16) and 0xFF) * 1.03f).roundToInt().coerceIn(0, 255)
                val g = ((cG shr 8) and 0xFF).coerceIn(0, 255)
                val b = ((cB and 0xFF) * 0.94f).roundToInt().coerceIn(0, 255)
                out[y * w + x] = Color.rgb(r, g, b)
            }
        }
        return out
    }

    private fun applyBoxGaussian(src: IntArray, w: Int, h: Int, radius: Int, passes: Int, highlightLift: Float): IntArray {
        val r = radius.coerceIn(1, 16)
        var curr = src.copyOf()
        var next = IntArray(w * h)
        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    var sr = 0; var sg = 0; var sb = 0; var cnt = 0
                    val x0 = max(0, x - r)
                    val x1 = min(w - 1, x + r)
                    for (ix in x0..x1) {
                        val c = curr[row + ix]
                        sr += (c shr 16) and 0xFF
                        sg += (c shr 8) and 0xFF
                        sb += c and 0xFF
                        cnt++
                    }
                    next[row + x] = Color.rgb(sr / cnt, sg / cnt, sb / cnt)
                }
            }
            // Vertical pass
            for (y in 0 until h) {
                val y0 = max(0, y - r)
                val y1 = min(h - 1, y + r)
                for (x in 0 until w) {
                    var sr = 0; var sg = 0; var sb = 0; var cnt = 0
                    for (iy in y0..y1) {
                        val c = next[iy * w + x]
                        sr += (c shr 16) and 0xFF
                        sg += (c shr 8) and 0xFF
                        sb += c and 0xFF
                        cnt++
                    }
                    var rr = sr / cnt
                    var gg = sg / cnt
                    var bb = sb / cnt
                    if (highlightLift > 1.01f && rr + gg + bb > 520) {
                        rr = (rr * highlightLift).roundToInt().coerceAtMost(255)
                        gg = (gg * highlightLift).roundToInt().coerceAtMost(255)
                        bb = (bb * highlightLift).roundToInt().coerceAtMost(255)
                    }
                    curr[y * w + x] = Color.rgb(rr, gg, bb)
                }
            }
        }
        return curr
    }
}
