package com.findit.app.domain.repository

/**
 * Copies user-picked images into safe app-local storage so report photos persist across restarts.
 */
interface ReportImageStorage {
    suspend fun persistImage(sourceUriString: String): Result<String>

    suspend fun deleteImage(storedPath: String?)

    suspend fun deleteOrphanedCloudImages(referencedPaths: Set<String>) {}
}
