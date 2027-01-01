package com.example.core

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaGalleryStore(private val context: Context) {

    private val resolver = context.contentResolver

    suspend fun saveJpegBitmap(
        bitmap: Bitmap,
        tagPrefix: String,
        quality: Int = 95,
        subfolder: String = "SharpScan"
    ): Uri? = withContext(Dispatchers.IO) {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ENGLISH).format(Date())
        val filename = "SHARPSCAN_${tagPrefix}_$ts.jpg"
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.WIDTH, bitmap.width)
            put(MediaStore.Images.Media.HEIGHT, bitmap.height)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$subfolder")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collection, values) ?: return@withContext null
        return@withContext try {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(75, 100), out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    suspend fun saveRawBytes(
        bytes: ByteArray,
        extension: String,
        mimeType: String,
        tagPrefix: String,
        subfolder: String = "SharpScan"
    ): Uri? = withContext(Dispatchers.IO) {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ENGLISH).format(Date())
        val filename = "SHARPSCAN_${tagPrefix}_$ts.$extension"
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$subfolder")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collection, values) ?: return@withContext null
        return@withContext try {
            resolver.openOutputStream(uri)?.use { out -> out.write(bytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    suspend fun publishVideoFile(
        tempFile: File,
        tagPrefix: String,
        subfolder: String = "SharpScan"
    ): Uri? = withContext(Dispatchers.IO) {
        if (!tempFile.exists() || tempFile.length() == 0L) return@withContext null
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ENGLISH).format(Date())
        val filename = "SHARPSCAN_${tagPrefix}_$ts.mp4"
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, filename)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$subfolder")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collection, values) ?: return@withContext null
        return@withContext try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(tempFile).use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            tempFile.delete()
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    suspend fun loadRecentMedia(favorites: Set<String>, limit: Int = 120): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<MediaEntry>()

            // Images
            val imageProjection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT
            )
            runCatching {
                resolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    imageProjection,
                    "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?",
                    arrayOf("SHARPSCAN_%"),
                    "${MediaStore.Images.Media.DATE_ADDED} DESC"
                )?.use { cursor ->
                    var count = 0
                    while (cursor.moveToNext() && count < limit) {
                        val id = cursor.getLong(0)
                        result.add(
                            MediaEntry(
                                id = id,
                                uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                                displayName = cursor.getString(1) ?: "Photo",
                                mimeType = cursor.getString(2) ?: "image/jpeg",
                                isVideo = false,
                                sizeBytes = cursor.getLong(3),
                                dateAddedSec = cursor.getLong(4),
                                width = cursor.getInt(5),
                                height = cursor.getInt(6),
                                durationMs = 0L,
                                relativePath = "DCIM/SharpScan",
                                isFavorite = favorites.contains(id.toString())
                            )
                        )
                        count++
                    }
                }
            }

            // Videos
            val videoProjection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DURATION
            )
            runCatching {
                resolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    videoProjection,
                    "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?",
                    arrayOf("SHARPSCAN_%"),
                    "${MediaStore.Video.Media.DATE_ADDED} DESC"
                )?.use { cursor ->
                    var count = 0
                    while (cursor.moveToNext() && count < limit) {
                        val id = cursor.getLong(0)
                        result.add(
                            MediaEntry(
                                id = id,
                                uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                                displayName = cursor.getString(1) ?: "Video",
                                mimeType = cursor.getString(2) ?: "video/mp4",
                                isVideo = true,
                                sizeBytes = cursor.getLong(3),
                                dateAddedSec = cursor.getLong(4),
                                width = cursor.getInt(5),
                                height = cursor.getInt(6),
                                durationMs = cursor.getLong(7),
                                relativePath = "DCIM/SharpScan",
                                isFavorite = favorites.contains(id.toString())
                            )
                        )
                        count++
                    }
                }
            }

            result.sortedByDescending { it.dateAddedSec }
        }

    suspend fun loadMetadata(entry: MediaEntry): MediaMetadataDetails = withContext(Dispatchers.IO) {
        val dateStr = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.ENGLISH)
            .format(Date(entry.dateAddedSec * 1000L))
        val sizeStr = String.format(Locale.ENGLISH, "%.2f MB", entry.sizeBytes / (1024f * 1024f))
        if (entry.isVideo) {
            var fps = "—"
            var dur = String.format(Locale.ENGLISH, "%.1fs", entry.durationMs / 1000f)
            runCatching {
                val mmr = MediaMetadataRetriever()
                mmr.setDataSource(context, entry.uri)
                val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: entry.durationMs
                dur = String.format(Locale.ENGLISH, "%.1fs", durMs / 1000f)
                val frameRate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                if (!frameRate.isNullOrBlank()) fps = "${frameRate} fps"
                mmr.release()
            }
            MediaMetadataDetails(
                resolution = "${entry.width} × ${entry.height}",
                fileSize = sizeStr,
                capturedDate = dateStr,
                cameraModel = Build.MODEL,
                focalLength = fps,
                duration = dur
            )
        } else {
            var model = Build.MODEL
            var focal = "—"
            var exp = "—"
            var iso = "—"
            runCatching {
                resolver.openInputStream(entry.uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    exif.getAttribute(ExifInterface.TAG_MODEL)?.let { model = it }
                    exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0).takeIf { it > 0 }?.let {
                        focal = String.format(Locale.ENGLISH, "%.1f mm", it)
                    }
                    exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.toDoubleOrNull()?.let {
                        exp = if (it >= 0.5) String.format(Locale.ENGLISH, "%.1fs", it) else "1/${(1.0 / it).toInt()}s"
                    }
                    exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let {
                        iso = "ISO $it"
                    }
                }
            }
            MediaMetadataDetails(
                resolution = "${entry.width} × ${entry.height}",
                fileSize = sizeStr,
                capturedDate = dateStr,
                cameraModel = model,
                focalLength = focal,
                exposure = exp,
                iso = iso
            )
        }
    }

    suspend fun deleteMedia(entry: MediaEntry): Boolean = withContext(Dispatchers.IO) {
        runCatching { resolver.delete(entry.uri, null, null) > 0 }.getOrDefault(false)
    }

    fun shareMedia(entry: MediaEntry) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = entry.mimeType
            putExtra(Intent.EXTRA_STREAM, entry.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
