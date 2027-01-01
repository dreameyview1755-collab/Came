package com.example.core

import android.hardware.camera2.params.RggbChannelVector
import kotlin.math.ln
import kotlin.math.pow

/**
 * Planckian locus Kelvin (2000K–10000K) to Camera2 RGGB channel gains.
 * Derived from Tanner Helland blackbody approximation calibrated for neutral daylight ~5500K.
 */
object ColorTemperatureMath {

    fun kelvinToRggbGains(kelvin: Int): RggbChannelVector {
        val clamped = kelvin.coerceIn(2000, 10000)
        val temp = clamped / 100.0

        val red: Double = if (temp <= 66.0) {
            255.0
        } else {
            (329.698727446 * (temp - 60.0).pow(-0.1332047592)).coerceIn(0.0, 255.0)
        }

        val green: Double = if (temp <= 66.0) {
            (99.4708025861 * ln(temp) - 161.1195681661).coerceIn(0.0, 255.0)
        } else {
            (288.1221695283 * (temp - 60.0).pow(-0.0755148492)).coerceIn(0.0, 255.0)
        }

        val blue: Double = if (temp >= 66.0) {
            255.0
        } else if (temp <= 19.0) {
            0.0
        } else {
            (138.5177312231 * ln(temp - 10.0) - 305.0447927307).coerceIn(0.0, 255.0)
        }

        // Convert display RGB response into inverse illuminant sensor gains normalized to green = 1.0
        val gSafe = (green / 255.0).coerceAtLeast(0.15)
        val rGain = (gSafe / (red / 255.0).coerceAtLeast(0.18)).coerceIn(0.8f.toDouble(), 3.2).toFloat()
        val bGain = (gSafe / (blue / 255.0).coerceAtLeast(0.18)).coerceIn(0.8f.toDouble(), 3.2).toFloat()

        return RggbChannelVector(rGain, 1.0f, 1.0f, bGain)
    }

    fun formatShutterSpeed(exposureNs: Long): String {
        if (exposureNs <= 0L) return "AUTO"
        val sec = exposureNs / 1_000_000_000.0
        return if (sec >= 0.5) {
            String.format(java.util.Locale.ENGLISH, "%.1fs", sec)
        } else {
            val denom = (1.0 / sec).toInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }
}
