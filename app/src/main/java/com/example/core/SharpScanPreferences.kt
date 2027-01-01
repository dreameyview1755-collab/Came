package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sharpScanStore by preferencesDataStore(name = "sharp_scan_prefs_v1")

class SharpScanPreferences(private val context: Context) {

    private object Keys {
        val SHOW_GRID = booleanPreferencesKey("show_grid")
        val SHOW_LEVEL = booleanPreferencesKey("show_level")
        val TIMER = stringPreferencesKey("timer")
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val HAPTICS = booleanPreferencesKey("haptics")
        val GEOTAG = booleanPreferencesKey("geotag")
        val SAVE_SUBFOLDER = stringPreferencesKey("save_subfolder")
        val VOLUME_SHUTTER = booleanPreferencesKey("volume_shutter")

        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val JPEG_QUALITY = intPreferencesKey("jpeg_quality")
        val HDR = booleanPreferencesKey("hdr")
        val AI_OPT = booleanPreferencesKey("ai_opt")
        val MOTION_PHOTO = booleanPreferencesKey("motion_photo")
        val RAW_ENABLED = booleanPreferencesKey("raw_enabled")
        val PHOTO_NR = stringPreferencesKey("photo_nr")
        val PHOTO_COLOR = stringPreferencesKey("photo_color")
        val PHOTO_WB = stringPreferencesKey("photo_wb")
        val PHOTO_KELVIN = intPreferencesKey("photo_kelvin")
        val PHOTO_EV = intPreferencesKey("photo_ev")
        val PHOTO_METERING = stringPreferencesKey("photo_metering")
        val WATERMARK = booleanPreferencesKey("watermark")

        val BOKEH_STRENGTH = stringPreferencesKey("bokeh_strength")
        val BOKEH_STYLE = stringPreferencesKey("bokeh_style")
        val APERTURE = stringPreferencesKey("aperture")
        val LIVE_PORTRAIT = booleanPreferencesKey("live_portrait")
        val SKIN_TEXTURE = floatPreferencesKey("skin_texture")
        val SKIN_SMOOTH = floatPreferencesKey("skin_smooth")
        val FACE_LIGHT = floatPreferencesKey("face_light")
        val SKIN_TONE = stringPreferencesKey("skin_tone")
        val HIGHLIGHT_ADJ = floatPreferencesKey("highlight_adj")
        val SHADOW_ADJ = floatPreferencesKey("shadow_adj")
        val NATURAL_RETOUCH = floatPreferencesKey("natural_retouch")
        val PORTRAIT_LIGHTING = stringPreferencesKey("portrait_lighting")
        val PORTRAIT_QUALITY = stringPreferencesKey("portrait_quality")

        val VIDEO_PROFILE = stringPreferencesKey("video_profile")
        val VIDEO_BITRATE = stringPreferencesKey("video_bitrate")
        val VIDEO_STAB = stringPreferencesKey("video_stab")
        val VIDEO_AUDIO = booleanPreferencesKey("video_audio")
        val VIDEO_NR = stringPreferencesKey("video_nr")
        val VIDEO_COLOR = stringPreferencesKey("video_color")
        val VIDEO_WB = stringPreferencesKey("video_wb")
        val VIDEO_KELVIN = intPreferencesKey("video_kelvin")
        val VIDEO_EV = intPreferencesKey("video_ev")
        val VIDEO_SUBJECT_TRACK = booleanPreferencesKey("video_subject_track")
        val VIDEO_CINEMATIC_BOKEH = booleanPreferencesKey("video_cinematic_bokeh")
        val VIDEO_HEVC = booleanPreferencesKey("video_hevc")

        val PREFER_GPU = booleanPreferencesKey("prefer_gpu")
        val FAVORITES = stringSetPreferencesKey("favorite_media_ids")
    }

    val settingsFlow: Flow<SharpScanSettings> = context.sharpScanStore.data.map { p ->
        SharpScanSettings(
            showGrid = p[Keys.SHOW_GRID] ?: true,
            showLevel = p[Keys.SHOW_LEVEL] ?: true,
            timer = p[Keys.TIMER]?.let { runCatching { TimerSetting.valueOf(it) }.getOrNull() } ?: TimerSetting.OFF,
            shutterSound = p[Keys.SHUTTER_SOUND] ?: true,
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            geotagEnabled = p[Keys.GEOTAG] ?: false,
            saveSubfolder = p[Keys.SAVE_SUBFOLDER] ?: "SharpScan",
            volumeShutter = p[Keys.VOLUME_SHUTTER] ?: true,

            aspectRatio = p[Keys.ASPECT_RATIO]?.let { runCatching { AspectRatioOption.valueOf(it) }.getOrNull() } ?: AspectRatioOption.RATIO_4_3,
            jpegQuality = p[Keys.JPEG_QUALITY] ?: 95,
            hdrEnabled = p[Keys.HDR] ?: true,
            aiOptimization = p[Keys.AI_OPT] ?: true,
            motionPhotoEnabled = p[Keys.MOTION_PHOTO] ?: false,
            rawEnabled = p[Keys.RAW_ENABLED] ?: false,
            photoNoiseReduction = p[Keys.PHOTO_NR]?.let { runCatching { NoiseReductionLevel.valueOf(it) }.getOrNull() } ?: NoiseReductionLevel.LOW,
            photoColorProfile = p[Keys.PHOTO_COLOR]?.let { runCatching { ColorProfile.valueOf(it) }.getOrNull() } ?: ColorProfile.NATURAL,
            photoWbMode = p[Keys.PHOTO_WB]?.let { runCatching { WhiteBalanceMode.valueOf(it) }.getOrNull() } ?: WhiteBalanceMode.AUTO,
            photoKelvin = p[Keys.PHOTO_KELVIN] ?: 5500,
            photoEvIndex = p[Keys.PHOTO_EV] ?: 0,
            photoMetering = p[Keys.PHOTO_METERING]?.let { runCatching { MeteringMode.valueOf(it) }.getOrNull() } ?: MeteringMode.MATRIX,
            watermarkEnabled = p[Keys.WATERMARK] ?: false,

            bokehStrength = p[Keys.BOKEH_STRENGTH]?.let { runCatching { BokehStrengthLevel.valueOf(it) }.getOrNull() } ?: BokehStrengthLevel.MEDIUM,
            bokehStyle = p[Keys.BOKEH_STYLE]?.let { runCatching { BokehStyle.valueOf(it) }.getOrNull() } ?: BokehStyle.NATURAL,
            apertureStop = p[Keys.APERTURE]?.let { runCatching { ApertureStop.valueOf(it) }.getOrNull() } ?: ApertureStop.F1_8,
            livePortraitPreview = p[Keys.LIVE_PORTRAIT] ?: true,
            skinTexture = p[Keys.SKIN_TEXTURE] ?: 0.72f,
            skinSmoothness = p[Keys.SKIN_SMOOTH] ?: 0.16f,
            faceLight = p[Keys.FACE_LIGHT] ?: 0.12f,
            skinToneMode = p[Keys.SKIN_TONE]?.let { runCatching { SkinToneMode.valueOf(it) }.getOrNull() } ?: SkinToneMode.NATURAL,
            highlightAdjust = p[Keys.HIGHLIGHT_ADJ] ?: 0.0f,
            shadowAdjust = p[Keys.SHADOW_ADJ] ?: 0.08f,
            naturalRetouch = p[Keys.NATURAL_RETOUCH] ?: 0.14f,
            portraitLighting = p[Keys.PORTRAIT_LIGHTING]?.let { runCatching { PortraitLighting.valueOf(it) }.getOrNull() } ?: PortraitLighting.NONE,
            portraitQuality = p[Keys.PORTRAIT_QUALITY]?.let { runCatching { PortraitQuality.valueOf(it) }.getOrNull() } ?: PortraitQuality.BALANCED,

            videoProfile = p[Keys.VIDEO_PROFILE]?.let { runCatching { VideoProfile.valueOf(it) }.getOrNull() } ?: VideoProfile.P1080_30,
            videoBitrateQuality = p[Keys.VIDEO_BITRATE]?.let { runCatching { VideoBitrateQuality.valueOf(it) }.getOrNull() } ?: VideoBitrateQuality.HIGH,
            videoStabilization = p[Keys.VIDEO_STAB]?.let { runCatching { StabilizationMode.valueOf(it) }.getOrNull() } ?: StabilizationMode.LIGHT,
            videoAudioEnabled = p[Keys.VIDEO_AUDIO] ?: true,
            videoNoiseReduction = p[Keys.VIDEO_NR]?.let { runCatching { NoiseReductionLevel.valueOf(it) }.getOrNull() } ?: NoiseReductionLevel.LOW,
            videoColorProfile = p[Keys.VIDEO_COLOR]?.let { runCatching { ColorProfile.valueOf(it) }.getOrNull() } ?: ColorProfile.NATURAL,
            videoWbMode = p[Keys.VIDEO_WB]?.let { runCatching { WhiteBalanceMode.valueOf(it) }.getOrNull() } ?: WhiteBalanceMode.AUTO,
            videoKelvin = p[Keys.VIDEO_KELVIN] ?: 5500,
            videoEvIndex = p[Keys.VIDEO_EV] ?: 0,
            videoSubjectTracking = p[Keys.VIDEO_SUBJECT_TRACK] ?: true,
            videoCinematicBokeh = p[Keys.VIDEO_CINEMATIC_BOKEH] ?: false,
            useHevcIfSupported = p[Keys.VIDEO_HEVC] ?: false,

            preferGpuAcceleration = p[Keys.PREFER_GPU] ?: true
        )
    }

    val favoritesFlow: Flow<Set<String>> = context.sharpScanStore.data.map { p ->
        p[Keys.FAVORITES] ?: emptySet()
    }

    suspend fun saveSettings(s: SharpScanSettings) {
        context.sharpScanStore.edit { p ->
            p[Keys.SHOW_GRID] = s.showGrid
            p[Keys.SHOW_LEVEL] = s.showLevel
            p[Keys.TIMER] = s.timer.name
            p[Keys.SHUTTER_SOUND] = s.shutterSound
            p[Keys.HAPTICS] = s.hapticsEnabled
            p[Keys.GEOTAG] = s.geotagEnabled
            p[Keys.SAVE_SUBFOLDER] = s.saveSubfolder
            p[Keys.VOLUME_SHUTTER] = s.volumeShutter

            p[Keys.ASPECT_RATIO] = s.aspectRatio.name
            p[Keys.JPEG_QUALITY] = s.jpegQuality
            p[Keys.HDR] = s.hdrEnabled
            p[Keys.AI_OPT] = s.aiOptimization
            p[Keys.MOTION_PHOTO] = s.motionPhotoEnabled
            p[Keys.RAW_ENABLED] = s.rawEnabled
            p[Keys.PHOTO_NR] = s.photoNoiseReduction.name
            p[Keys.PHOTO_COLOR] = s.photoColorProfile.name
            p[Keys.PHOTO_WB] = s.photoWbMode.name
            p[Keys.PHOTO_KELVIN] = s.photoKelvin
            p[Keys.PHOTO_EV] = s.photoEvIndex
            p[Keys.PHOTO_METERING] = s.photoMetering.name
            p[Keys.WATERMARK] = s.watermarkEnabled

            p[Keys.BOKEH_STRENGTH] = s.bokehStrength.name
            p[Keys.BOKEH_STYLE] = s.bokehStyle.name
            p[Keys.APERTURE] = s.apertureStop.name
            p[Keys.LIVE_PORTRAIT] = s.livePortraitPreview
            p[Keys.SKIN_TEXTURE] = s.skinTexture
            p[Keys.SKIN_SMOOTH] = s.skinSmoothness
            p[Keys.FACE_LIGHT] = s.faceLight
            p[Keys.SKIN_TONE] = s.skinToneMode.name
            p[Keys.HIGHLIGHT_ADJ] = s.highlightAdjust
            p[Keys.SHADOW_ADJ] = s.shadowAdjust
            p[Keys.NATURAL_RETOUCH] = s.naturalRetouch
            p[Keys.PORTRAIT_LIGHTING] = s.portraitLighting.name
            p[Keys.PORTRAIT_QUALITY] = s.portraitQuality.name

            p[Keys.VIDEO_PROFILE] = s.videoProfile.name
            p[Keys.VIDEO_BITRATE] = s.videoBitrateQuality.name
            p[Keys.VIDEO_STAB] = s.videoStabilization.name
            p[Keys.VIDEO_AUDIO] = s.videoAudioEnabled
            p[Keys.VIDEO_NR] = s.videoNoiseReduction.name
            p[Keys.VIDEO_COLOR] = s.videoColorProfile.name
            p[Keys.VIDEO_WB] = s.videoWbMode.name
            p[Keys.VIDEO_KELVIN] = s.videoKelvin
            p[Keys.VIDEO_EV] = s.videoEvIndex
            p[Keys.VIDEO_SUBJECT_TRACK] = s.videoSubjectTracking
            p[Keys.VIDEO_CINEMATIC_BOKEH] = s.videoCinematicBokeh
            p[Keys.VIDEO_HEVC] = s.useHevcIfSupported

            p[Keys.PREFER_GPU] = s.preferGpuAcceleration
        }
    }

    suspend fun toggleFavorite(mediaId: Long) {
        val key = mediaId.toString()
        context.sharpScanStore.edit { p ->
            val current = p[Keys.FAVORITES]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(key)) current.remove(key)
            p[Keys.FAVORITES] = current
        }
    }
}
