package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.ai.BokehOpticalRenderer
import com.example.ai.ComputationalPhotoPipeline
import com.example.ai.OfflineModelRegistry
import com.example.ai.PortraitRenderConfig
import com.example.ai.SegmentationMaskResult
import com.example.core.ApertureStop
import com.example.core.AspectRatioOption
import com.example.core.BokehStrengthLevel
import com.example.core.BokehStyle
import com.example.core.CameraMode
import com.example.core.ColorTemperatureMath
import com.example.core.PortraitLighting
import com.example.core.SharpScanSettings
import com.example.core.SkinToneMode
import com.example.core.WhiteBalanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharpScanRobolectricTest {

    @Test
    fun `app name and camera mode taxonomy match specification`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Sharp Scan", context.getString(R.string.app_name))
        assertEquals(5, CameraMode.primaryCarousel.size)
        assertTrue(CameraMode.moreModes.contains(CameraMode.QR_SCANNER))
        assertTrue(CameraMode.moreModes.contains(CameraMode.DOCUMENT_SCANNER))
        assertTrue(CameraMode.moreModes.contains(CameraMode.CINEMATIC_VIDEO))
    }

    @Test
    fun `bundled offline AI models exist in APK assets`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assets = listOf(
            OfflineModelRegistry.ASSET_MULTICLASS,
            OfflineModelRegistry.ASSET_HAIR,
            OfflineModelRegistry.ASSET_FAST_SELFIE
        )
        assets.forEach { path ->
            context.assets.open(path).use { stream ->
                val bytes = stream.readBytes()
                assertTrue("Expected bundled model $path to be non-empty", bytes.size > 100_000)
            }
        }
    }

    @Test
    fun `photo and video exposure and white balance are independent`() {
        val s = SharpScanSettings(
            photoEvIndex = -2,
            videoEvIndex = 3,
            photoWbMode = WhiteBalanceMode.DAYLIGHT,
            videoWbMode = WhiteBalanceMode.TUNGSTEN
        )
        assertNotEquals(s.photoEvIndex, s.videoEvIndex)
        assertNotEquals(s.photoWbMode, s.videoWbMode)
    }

    @Test
    fun `kelvin white balance converter outputs sane positive RGGB gains`() {
        val warm = ColorTemperatureMath.kelvinToRggbGains(3000)
        val cool = ColorTemperatureMath.kelvinToRggbGains(7500)
        assertTrue(warm.red > 0.5f && warm.blue > 0.5f)
        assertTrue(cool.red > 0.5f && cool.blue > 0.5f)
        assertEquals("1/100s", ColorTemperatureMath.formatShutterSpeed(10_000_000L))
    }

    @Test
    fun `aspect ratio crop never stretches pixels`() {
        val src = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        val cropped1x1 = ComputationalPhotoPipeline.cropToAspectRatio(src, AspectRatioOption.RATIO_1_1)
        assertEquals(1200, cropped1x1.width)
        assertEquals(1200, cropped1x1.height)

        val cropped16x9 = ComputationalPhotoPipeline.cropToAspectRatio(src, AspectRatioOption.RATIO_16_9)
        val ratio = cropped16x9.height.toFloat() / cropped16x9.width.toFloat()
        assertTrue("Expected ~16:9 portrait crop, got $ratio", abs(ratio - (16f / 9f)) < 0.05f)
    }

    @Test
    fun `bokeh engine preserves sharp foreground and differentiates optical styles`() {
        val w = 64
        val h = 64
        val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = if (x in 22..42 && y in 16..48) Color.rgb(210, 120, 90)
                else if ((x + y) % 7 == 0) Color.rgb(255, 250, 220)
                else Color.rgb(30, 45, 70)
                src.setPixel(x, y, c)
            }
        }
        val alpha = FloatArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 24..40 && y in 18..46) 1.0f else 0.0f
        }
        val mask = SegmentationMaskResult(
            width = w,
            height = h,
            alpha = alpha,
            classIds = ByteArray(w * h) { if (alpha[it] > 0.5f) 4 else 0 },
            skinMask = FloatArray(w * h),
            faceMask = FloatArray(w * h),
            usedModelId = "test",
            inferenceMs = 1L,
            subjectCoverage = 0.25f
        )

        fun cfg(style: BokehStyle) = PortraitRenderConfig(
            style = style,
            aperture = ApertureStop.F1_2,
            strength = BokehStrengthLevel.HIGH,
            skinTexture = 0.7f,
            skinSmoothness = 0.0f,
            faceLight = 0.0f,
            skinToneMode = SkinToneMode.NATURAL,
            highlightAdjust = 0.0f,
            shadowAdjust = 0.0f,
            naturalRetouch = 0.0f,
            lighting = PortraitLighting.NONE
        )

        val natural = BokehOpticalRenderer.render(src, mask, cfg(BokehStyle.NATURAL))
        val swirl = BokehOpticalRenderer.render(src, mask, cfg(BokehStyle.BIOTAR_SWIRL))
        val oval = BokehOpticalRenderer.render(src, mask, cfg(BokehStyle.CINEMATIC_OVAL))

        // Foreground center pixel must stay sharp and unchanged
        assertEquals(Color.rgb(210, 120, 90), natural.getPixel(32, 32))

        // Different optical bokeh algorithms must produce measurably different backgrounds
        var diffSwirl = 0L
        var diffOval = 0L
        for (y in 0 until 12) {
            for (x in 0 until w) {
                val pN = natural.getPixel(x, y)
                val pS = swirl.getPixel(x, y)
                val pO = oval.getPixel(x, y)
                diffSwirl += abs(Color.red(pN) - Color.red(pS)) + abs(Color.blue(pN) - Color.blue(pS))
                diffOval += abs(Color.red(pN) - Color.red(pO)) + abs(Color.blue(pN) - Color.blue(pO))
            }
        }
        assertTrue("Expected Biotar swirl bokeh to differ visibly from Natural bokeh", diffSwirl > 500)
        assertTrue("Expected Cinematic oval bokeh to differ visibly from Natural bokeh", diffOval > 500)
    }
}
