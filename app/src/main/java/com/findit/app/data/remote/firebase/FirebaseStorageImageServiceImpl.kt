package com.findit.app.data.remote.firebase

import android.content.Context
import android.net.Uri
import com.findit.app.data.remote.CloudImageStorageService
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Uploads compressed local report photos to Firebase Storage under authenticated user paths
 * (`report_images/{ownerId}/{reportCloudId}.jpg`) and caches downloaded cloud photos in app-private storage.
 */
class FirebaseStorageImageServiceImpl(
    context: Context,
    private val storage: FirebaseStorage,
) : CloudImageStorageService {

    private val cacheDir: File by lazy {
        File(context.applicationContext.filesDir, "report_images").apply { mkdirs() }
    }

    override suspend fun uploadReportImage(
        ownerId: String,
        reportCloudId: String,
        localFilePath: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(localFilePath)
            require(file.exists() && file.canRead()) { "Local image file is unavailable for upload." }

            val cloudPath = "report_images/$ownerId/$reportCloudId.jpg"
            val ref = storage.reference.child(cloudPath)
            val metadata = StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .build()

            ref.putFile(Uri.fromFile(file), metadata).await()
            cloudPath
        }
    }

    override suspend fun ensureLocalCachedImage(
        cloudImagePath: String,
        forceRefresh: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(cloudImagePath.isNotBlank()) { "Cloud image path is empty." }
            cacheDir.mkdirs()
            val cacheFile = File(cacheDir, "cloud_${sha256Short(cloudImagePath)}.jpg")
            if (!forceRefresh && cacheFile.exists() && cacheFile.length() > 0L) {
                return@runCatching cacheFile.absolutePath
            }

            val ref = storage.reference.child(cloudImagePath)
            ref.getFile(cacheFile).await()
            require(cacheFile.exists() && cacheFile.length() > 0L) {
                "Downloaded image file was empty."
            }
            cacheFile.absolutePath
        }
    }

    override suspend fun deleteReportImage(cloudImagePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (cloudImagePath.isBlank()) return@runCatching
            storage.reference.child(cloudImagePath).delete().await()
            val cached = File(cacheDir, "cloud_${sha256Short(cloudImagePath)}.jpg")
            if (cached.exists()) {
                cached.delete()
            }
            Unit
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
