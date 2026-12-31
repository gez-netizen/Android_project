package com.findit.app.data.local.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.net.toUri
import com.findit.app.domain.repository.ReportImageStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class LocalReportImageStorage(
    context: Context,
) : ReportImageStorage {

    private val appContext = context.applicationContext
    private val imagesDir: File by lazy {
        File(appContext.filesDir, "report_images").apply { mkdirs() }
    }

    override suspend fun persistImage(sourceUriString: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (isManagedLocalFile(sourceUriString)) {
                val existing = File(sourceUriString)
                require(existing.exists()) { "Selected image file is no longer available." }
                return@runCatching existing.absolutePath
            }

            val parsedUri = sourceUriString.toUri()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(parsedUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: error("Could not open selected image.")

            val sampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = appContext.contentResolver.openInputStream(parsedUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: error("Unable to decode selected image.")

            imagesDir.mkdirs()
            val destination = File(imagesDir, "report_${UUID.randomUUID()}.jpg")
            try {
                FileOutputStream(destination).use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                        "Failed to save image locally."
                    }
                }
            } finally {
                bitmap.recycle()
            }
            destination.absolutePath
        }
    }

    override suspend fun deleteImage(storedPath: String?) {
        if (storedPath.isNullOrBlank()) return
        withContext(Dispatchers.IO) {
            runCatching {
                if (isManagedLocalFile(storedPath)) {
                    File(storedPath).delete()
                }
            }
        }
    }

    override suspend fun deleteOrphanedCloudImages(referencedPaths: Set<String>) {
        withContext(Dispatchers.IO) {
            runCatching {
                deleteOrphanedCloudFilesInDir(imagesDir, referencedPaths)
            }
        }
    }

    private fun isManagedLocalFile(path: String): Boolean {
        val candidate = File(path)
        return candidate.parentFile?.absolutePath == imagesDir.absolutePath
    }

    private fun calculateSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while (width / sample > maxDimension || height / sample > maxDimension) {
            sample *= 2
        }
        return sample
    }

    companion object {
        const val MAX_DIMENSION_PX = 1600
        const val JPEG_QUALITY = 85
        const val CLOUD_CACHE_PREFIX = "cloud_"

        internal fun deleteOrphanedCloudFilesInDir(dir: File, referencedPaths: Set<String>) {
            val normalizedReferenced = referencedPaths.mapTo(HashSet()) { File(it).absolutePath }
            dir.listFiles()?.forEach { file ->
                if (file.isFile &&
                    file.name.startsWith(CLOUD_CACHE_PREFIX) &&
                    file.absolutePath !in normalizedReferenced
                ) {
                    file.delete()
                }
            }
        }
    }
}
