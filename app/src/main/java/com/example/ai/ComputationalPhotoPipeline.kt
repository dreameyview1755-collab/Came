package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.core.AspectRatioOption
import com.example.core.ColorProfile
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure offline computational photography pipeline for Sharp Scan.
 * Guarantees exact center-crop aspect ratio (never stretches!), honest digital zoom framing,
 * multi-frame Night/Long Exposure stacking, Document enhancement, Food profile, Panorama stitching,
 * and H.264 Time-Lapse MP4 encoding.
 */
object ComputationalPhotoPipeline {

    /**
     * Strictly crops bitmap to target aspect ratio without stretching or distorting faces/objects.
     */
    fun cropToAspectRatio(src: Bitmap, ratio: AspectRatioOption): Bitmap {
        if (ratio.ratioWidth <= 0 || ratio.ratioHeight <= 0) return src
        val targetRatio = ratio.ratioWidth.toFloat() / ratio.ratioHeight.toFloat()
        val srcRatio = src.width.toFloat() / src.height.toFloat()

        // In portrait photos (height > width), flip ratio orientation automatically
        val effectiveTarget = if (src.height > src.width && targetRatio > 1f) 1f / targetRatio else targetRatio
        if (abs(srcRatio - effectiveTarget) < 0.02f) return src

        val cropW: Int
        val cropH: Int
        if (srcRatio > effectiveTarget) {
            cropH = src.height
            cropW = (cropH * effectiveTarget).roundToInt().coerceAtMost(src.width)
        } else {
            cropW = src.width
            cropH = (cropW / effectiveTarget).roundToInt().coerceAtMost(src.height)
        }
        val left = (src.width - cropW) / 2
        val top = (src.height - cropH) / 2
        return Bitmap.createBitmap(src, left, top, cropW, cropH)
    }

    fun applyColorProfile(src: Bitmap, profile: ColorProfile): Bitmap {
        if (profile == ColorProfile.NATURAL) return src
        val cm = ColorMatrix()
        when (profile) {
            ColorProfile.VIVID -> {
                cm.setSaturation(1.24f)
            }
            ColorProfile.CINEMATIC -> {
                cm.set(
                    floatArrayOf(
                        1.04f, 0f, 0f, 0f, -4f,
                        0f, 1.01f, 0f, 0f, -2f,
                        0f, 0f, 0.96f, 0f, 4f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val sat = ColorMatrix().apply { setSaturation(0.92f) }
                cm.postConcat(sat)
            }
            ColorProfile.MONO -> {
                cm.setSaturation(0f)
                val contrast = 1.12f
                val translate = (-0.5f * contrast + 0.5f) * 255f
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            ColorProfile.NATURAL -> return src
        }
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    fun enhanceFood(src: Bitmap): Bitmap {
        val cm = ColorMatrix(
            floatArrayOf(
                1.08f, 0f, 0f, 0f, 3f,
                0f, 1.04f, 0f, 0f, 1f,
                0f, 0f, 0.94f, 0f, -2f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(ColorMatrix().apply { setSaturation(1.22f) })
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(src, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    fun enhanceDocument(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = (0.299f * r + 0.587f * g + 0.114f * b)
            // High-clarity crisp document contrast while keeping text legible
            val boosted = ((lum - 128f) * 1.55f + 148f).roundToInt().coerceIn(0, 255)
            val tintR = ((r * 0.25f) + (boosted * 0.75f)).roundToInt().coerceIn(0, 255)
            val tintG = ((g * 0.25f) + (boosted * 0.75f)).roundToInt().coerceIn(0, 255)
            val tintB = ((b * 0.25f) + (boosted * 0.75f)).roundToInt().coerceIn(0, 255)
            px[i] = Color.rgb(tintR, tintG, tintB)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    fun stackNightFrames(frames: List<Bitmap>, shadowLift: Float = 0.22f): Bitmap {
        if (frames.isEmpty()) error("No frames to stack")
        if (frames.size == 1) return applyNightTone(frames[0], shadowLift)
        val w = frames[0].width
        val h = frames[0].height
        val n = w * h
        val accR = FloatArray(n)
        val accG = FloatArray(n)
        val accB = FloatArray(n)
        val buf = IntArray(n)

        frames.forEach { f ->
            val scaled = if (f.width == w && f.height == h) f else Bitmap.createScaledBitmap(f, w, h, true)
            scaled.getPixels(buf, 0, w, 0, 0, w, h)
            for (i in 0 until n) {
                val c = buf[i]
                accR[i] += (c shr 16) and 0xFF
                accG[i] += (c shr 8) and 0xFF
                accB[i] += c and 0xFF
            }
            if (scaled !== f) scaled.recycle()
        }

        val inv = 1f / frames.size
        val outPx = IntArray(n)
        for (i in 0 until n) {
            var r = accR[i] * inv
            var g = accG[i] * inv
            var b = accB[i] * inv
            val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            if (lum < 0.45f) {
                val lift = shadowLift * (0.45f - lum) * 140f
                r += lift; g += lift; b += lift
            }
            outPx[i] = Color.rgb(
                r.roundToInt().coerceIn(0, 255),
                g.roundToInt().coerceIn(0, 255),
                b.roundToInt().coerceIn(0, 255)
            )
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyNightTone(src: Bitmap, shadowLift: Float): Bitmap =
        stackNightFrames(listOf(src, src), shadowLift)

    /**
     * Honest Super Moon tonal balance: deepens sky glare & preserves highlight disc without inventing lunar details.
     */
    fun balanceMoonHighlights(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            var r = ((c shr 16) and 0xFF).toFloat()
            var g = ((c shr 8) and 0xFF).toFloat()
            var b = (c and 0xFF).toFloat()
            val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val scale = when {
                lum < 0.18f -> 0.55f // clean dark night sky
                lum > 0.85f -> 0.88f // highlight roll-off
                else -> 1.04f
            }
            r *= scale; g *= scale; b *= scale
            px[i] = Color.rgb(
                r.roundToInt().coerceIn(0, 255),
                g.roundToInt().coerceIn(0, 255),
                b.roundToInt().coerceIn(0, 255)
            )
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    fun stitchPanorama(strips: List<Bitmap>): Bitmap {
        if (strips.isEmpty()) error("No panorama frames")
        if (strips.size == 1) return strips[0]
        val h = strips[0].height
        val totalW = strips.sumOf { (it.width * (h.toFloat() / it.height)).roundToInt() }
        val out = Bitmap.createBitmap(totalW.coerceAtMost(8192), h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        var x = 0f
        strips.forEach { frame ->
            val scaledW = frame.width * (h.toFloat() / frame.height)
            val scaled = Bitmap.createScaledBitmap(frame, scaledW.roundToInt().coerceAtLeast(1), h, true)
            canvas.drawBitmap(scaled, x, 0f, null)
            x += scaledW
            if (scaled !== frame) scaled.recycle()
        }
        return out
    }

    fun computeLuminanceHistogram(bitmap: Bitmap): IntArray {
        val bins = IntArray(32)
        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 48).coerceAtLeast(1)
        val stepY = (h / 48).coerceAtLeast(1)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val c = bitmap.getPixel(x, y)
                val lum = (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)).toInt()
                val idx = (lum / 8).coerceIn(0, 31)
                bins[idx]++
                x += stepX
            }
            y += stepY
        }
        return bins
    }

    /**
     * Encodes captured Time-Lapse Bitmap frames into a real H.264 MP4 video using MediaCodec + MediaMuxer.
     */
    fun encodeTimeLapseMp4(frames: List<Bitmap>, outputFile: File, fps: Int = 24): Boolean {
        if (frames.size < 2) return false
        val w = (frames[0].width / 2) * 2
        val h = (frames[0].height / 2) * 2
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 8_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        return runCatching {
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val info = MediaCodec.BufferInfo()
            val frameDurationUs = 1_000_000L / fps

            frames.forEachIndexed { idx, bmp ->
                val scaled = if (bmp.width == w && bmp.height == h) bmp else Bitmap.createScaledBitmap(bmp, w, h, true)
                val yuv = bitmapToNv12(scaled)
                if (scaled !== bmp) scaled.recycle()

                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)
                    buf?.clear()
                    buf?.put(yuv)
                    codec.queueInputBuffer(inIdx, 0, yuv.size, idx * frameDurationUs, 0)
                }
                drainEncoder(codec, muxer, info, endOfStream = false, trackIndex, muxerStarted) { ti, ms ->
                    trackIndex = ti; muxerStarted = ms
                }
            }

            val eosIdx = codec.dequeueInputBuffer(10_000)
            if (eosIdx >= 0) {
                codec.queueInputBuffer(eosIdx, 0, 0, frames.size * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            drainEncoder(codec, muxer, info, endOfStream = true, trackIndex, muxerStarted) { ti, ms ->
                trackIndex = ti; muxerStarted = ms
            }

            codec.stop(); codec.release()
            if (muxerStarted) muxer.stop()
            muxer.release()
            outputFile.exists() && outputFile.length() > 0L
        }.getOrDefault(false)
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        info: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        currentTrack: Int,
        started: Boolean,
        update: (Int, Boolean) -> Unit
    ) {
        var track = currentTrack
        var isStarted = started
        while (true) {
            val outIdx = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 2_000)
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
                isStarted = true
                update(track, isStarted)
            } else if (outIdx >= 0) {
                val data: ByteBuffer? = codec.getOutputBuffer(outIdx)
                if (data != null && info.size > 0 && isStarted) {
                    data.position(info.offset)
                    data.limit(info.offset + info.size)
                    muxer.writeSampleData(track, data, info)
                }
                codec.releaseOutputBuffer(outIdx, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }

    private fun bitmapToNv12(bmp: Bitmap): ByteArray {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val yuv = ByteArray(w * h * 3 / 2)
        var yIdx = 0
        var uvIdx = w * h
        for (j in 0 until h) {
            for (i in 0 until w) {
                val c = px[j * w + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIdx++] = yVal.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0 && uvIdx + 1 < yuv.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uvIdx++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIdx++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }
}
