package com.findit.app.presentation.components

import android.graphics.BitmapFactory
import androidx.core.net.toUri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.ReportKind
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.findItStatusColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Safely loads a locally persisted file path or content URI on an IO thread and renders
 * a clean fallback visual if no image was provided or if the underlying file is missing.
 */
@Composable
fun FindItReportImage(
    imageUri: String?,
    kind: ReportKind,
    contentDescription: String,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    compactFallback: Boolean = false,
) {
    val context = LocalContext.current
    val maxDecodeDim = if (compactFallback) 320 else 1024
    val bitmap by produceState<ImageBitmap?>(initialValue = null, imageUri, maxDecodeDim) {
        value = if (imageUri.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                decodeBitmapSafely(context, imageUri, maxDim = maxDecodeDim)
            }
        }
    }

    val statusColors = findItStatusColors()
    val fallbackBg = when (kind) {
        ReportKind.LOST -> statusColors.warningContainer
        ReportKind.FOUND -> statusColors.successContainer
    }
    val fallbackTint = when (kind) {
        ReportKind.LOST -> statusColors.warning
        ReportKind.FOUND -> statusColors.success
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(if (bitmap != null) MaterialTheme.colorScheme.surfaceVariant else fallbackBg),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (compactFallback) {
            Icon(
                painter = painterResource(R.drawable.ic_photo),
                contentDescription = null,
                tint = fallbackTint,
                modifier = Modifier.size(28.dp),
            )
        } else {
            Column(
                modifier = Modifier.padding(FindItSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_photo),
                    contentDescription = null,
                    tint = fallbackTint,
                    modifier = Modifier.size(36.dp),
                )
                Spacer(modifier = Modifier.height(FindItSpacing.xs))
                Text(
                    text = if (imageUri.isNullOrBlank()) "No photo attached" else "Photo unavailable",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun decodeBitmapSafely(
    context: android.content.Context,
    rawPathOrUri: String,
    maxDim: Int,
): ImageBitmap? {
    return runCatching {
        if (rawPathOrUri.startsWith("content://") || rawPathOrUri.startsWith("file://")) {
            val uri = rawPathOrUri.toUri()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@runCatching null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
            }
        } else {
            val file = File(rawPathOrUri)
            if (!file.exists() || !file.canRead()) return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
        }
    }.getOrNull()
}

private fun computeSampleSize(width: Int, height: Int, maxDim: Int): Int {
    if (width <= 0 || height <= 0) return 1
    var sample = 1
    while (width / sample > maxDim || height / sample > maxDim) {
        sample *= 2
    }
    return sample
}
