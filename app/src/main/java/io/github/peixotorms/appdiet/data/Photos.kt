package io.github.peixotorms.appdiet.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlin.math.max

/**
 * Photos waiting to be read by the AI. They live in the cache folder as shrunken copies and are deleted once the answer
 * is in. The originals in the user's gallery are never touched.
 */
class Photos(private val context: Context) {
    private val folder = File(context.cacheDir, "photos").apply { mkdirs() }
    private val capture = File(folder, "capture.tmp")

    fun list(): List<File> = folder.listFiles { f -> f.extension == "jpg" }.orEmpty().sortedBy { it.name }

    /** Where the camera app writes its next picture. */
    fun captureUri(): Uri {
        folder.mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.photos", capture)
    }

    fun addCapture() {
        try {
            add(ImageDecoder.createSource(capture))
        } finally {
            capture.delete()
        }
    }

    fun add(uri: Uri) = add(ImageDecoder.createSource(context.contentResolver, uri))

    private fun add(source: ImageDecoder.Source) {
        val bitmap = decode(source, MAX_SIDE)
        folder.mkdirs()
        // The time keeps them in the order they were added.
        val file = File(folder, "${System.currentTimeMillis()}-${UUID.randomUUID()}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        bitmap.recycle()
    }

    fun thumbnail(file: File): Bitmap = decode(ImageDecoder.createSource(file), 320)

    fun dataUrl(file: File): String = "data:image/jpeg;base64," + Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)

    fun clear() {
        folder.listFiles()?.forEach { it.delete() }
    }

    private fun decode(source: ImageDecoder.Source, maxSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val scale = maxSide.toFloat() / max(info.size.width, info.size.height)
            if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }

    private companion object {
        /** Large enough to read the small print on a label. */
        const val MAX_SIDE = 2048
    }
}
