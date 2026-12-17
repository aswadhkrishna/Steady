package com.steady.focus.feature.study.pyq

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.steady.focus.core.data.PyqAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object PyqAttachmentProcessor {

    const val MAX_FILES = 3
    const val MAX_TOTAL_RAW_BYTES = 12L * 1024L * 1024L // 12 MB
    private const val MAX_IMAGE_DIMENSION = 1600
    private const val JPEG_QUALITY = 80

    val SUPPORTED_MIME_TYPES = arrayOf(
        "application/pdf",
        "image/jpeg",
        "image/png",
        "image/webp",
        "text/plain"
    )

    suspend fun processUris(
        context: Context,
        uris: List<Uri>,
        existingAttachments: List<PyqAttachment>
    ): Result<List<PyqAttachment>> = withContext(Dispatchers.IO) {
        runCatching {
            val remainingSlots = (MAX_FILES - existingAttachments.size).coerceAtLeast(0)
            require(remainingSlots > 0) { "Maximum $MAX_FILES PYQ files allowed." }

            val selectedUris = uris.take(remainingSlots)
            var runningTotalBytes = existingAttachments.sumOf { it.sizeBytes }
            val processed = mutableListOf<PyqAttachment>()

            for (uri in selectedUris) {
                val displayName = resolveDisplayName(context, uri)
                val mimeType = resolveMimeType(context, uri, displayName)

                val attachment = when {
                    mimeType == "text/plain" -> {
                        val rawBytes = readUriBytesWithLimit(context, uri, MAX_TOTAL_RAW_BYTES)
                        val text = rawBytes.toString(Charsets.UTF_8).trim()
                        require(text.isNotEmpty()) { "$displayName is empty." }
                        runningTotalBytes += rawBytes.size.toLong()
                        require(runningTotalBytes <= MAX_TOTAL_RAW_BYTES) {
                            "Total PYQ payload exceeds the 12 MB limit. Remove a file or use a smaller PDF/photo."
                        }
                        PyqAttachment(
                            id = UUID.randomUUID().toString().take(8),
                            displayName = displayName,
                            mimeType = "text/plain",
                            sizeBytes = rawBytes.size.toLong(),
                            extractedText = text.take(24_000),
                            isBinaryMedia = false
                        )
                    }

                    mimeType.startsWith("image/") -> {
                        val compressedBytes = decodeAndCompressImage(context, uri)
                        runningTotalBytes += compressedBytes.size.toLong()
                        require(runningTotalBytes <= MAX_TOTAL_RAW_BYTES) {
                            "Total PYQ payload exceeds the 12 MB limit. Remove a file or use a smaller PDF/photo."
                        }
                        val b64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)
                        PyqAttachment(
                            id = UUID.randomUUID().toString().take(8),
                            displayName = displayName,
                            mimeType = "image/jpeg",
                            sizeBytes = compressedBytes.size.toLong(),
                            base64Data = b64,
                            isBinaryMedia = true
                        )
                    }

                    mimeType == "application/pdf" -> {
                        val rawBytes = readUriBytesWithLimit(
                            context,
                            uri,
                            MAX_TOTAL_RAW_BYTES - runningTotalBytes
                        )
                        require(rawBytes.isNotEmpty()) { "$displayName is empty." }
                        runningTotalBytes += rawBytes.size.toLong()
                        require(runningTotalBytes <= MAX_TOTAL_RAW_BYTES) {
                            "Total PYQ payload exceeds the 12 MB limit. Remove a file or use a smaller PDF."
                        }
                        val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                        PyqAttachment(
                            id = UUID.randomUUID().toString().take(8),
                            displayName = displayName,
                            mimeType = "application/pdf",
                            sizeBytes = rawBytes.size.toLong(),
                            base64Data = b64,
                            isBinaryMedia = true
                        )
                    }

                    else -> {
                        throw IllegalArgumentException(
                            "Unsupported file type ($mimeType) for $displayName. Pick PDF, JPG, PNG, WEBP, or TXT."
                        )
                    }
                }

                processed.add(attachment)
            }

            processed
        }
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "PYQ_File" } ?: "PYQ_File"
    }

    private fun resolveMimeType(context: Context, uri: Uri, displayName: String): String {
        val detected = context.contentResolver.getType(uri)?.lowercase(Locale.US)
        if (!detected.isNullOrBlank() && detected != "application/octet-stream") {
            return detected
        }
        val lowerName = displayName.lowercase(Locale.US)
        return when {
            lowerName.endsWith(".pdf") -> "application/pdf"
            lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") -> "image/jpeg"
            lowerName.endsWith(".png") -> "image/png"
            lowerName.endsWith(".webp") -> "image/webp"
            lowerName.endsWith(".txt") -> "text/plain"
            else -> detected ?: "application/octet-stream"
        }
    }

    private fun readUriBytesWithLimit(context: Context, uri: Uri, maxAllowedBytes: Long): ByteArray {
        val cap = maxAllowedBytes.coerceAtLeast(0L)
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var totalRead = 0L
            while (true) {
                val read = input.read(chunk)
                if (read <= 0) break
                totalRead += read
                if (totalRead > cap) {
                    throw IllegalArgumentException(
                        "File exceeds the 12 MB total payload cap. Please pick a smaller PDF or photo."
                    )
                }
                buffer.write(chunk, 0, read)
            }
            return buffer.toByteArray()
        } ?: throw IllegalStateException("Unable to read selected file.")
    }

    private fun decodeAndCompressImage(context: Context, uri: Uri): ByteArray {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: throw IllegalStateException("Unable to open image.")

        val srcWidth = boundsOpts.outWidth
        val srcHeight = boundsOpts.outHeight
        require(srcWidth > 0 && srcHeight > 0) { "Invalid or corrupted image file." }

        var sampleSize = 1
        val maxSrc = max(srcWidth, srcHeight)
        while (maxSrc / (sampleSize * 2) >= MAX_IMAGE_DIMENSION) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalStateException("Failed to decode image.")

        val finalBitmap = scaleDownIfNeeded(decoded)
        val out = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        if (finalBitmap !== decoded) {
            finalBitmap.recycle()
        }
        decoded.recycle()
        return out.toByteArray()
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = max(bitmap.width, bitmap.height)
        if (maxDim <= MAX_IMAGE_DIMENSION) return bitmap
        val scale = MAX_IMAGE_DIMENSION.toFloat() / maxDim.toFloat()
        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
