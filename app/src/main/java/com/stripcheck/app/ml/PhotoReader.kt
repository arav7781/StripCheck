package com.stripcheck.app.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.stripcheck.app.data.groq.GroqClient
import com.stripcheck.app.data.groq.GroqModels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** [photo] is a cropped copy in the cache, null when nothing was photographed. It is kept only when the medicine is saved. */
data class PhotoReading(val photo: String?, val items: List<StripFields>)

/** Photo to strip details: the phone reads first, then Groq fills the gaps when there is a network and a key. */
class PhotoReader(
    private val context: Context,
    private val groq: GroqClient,
    private val hasKey: () -> Boolean,
    private val isOnline: () -> Boolean,
) {
    val codes = QrReader()
    val print = OcrReader()
    private val vision = VisionReader(groq)

    /** Null until Groq has been asked. The image model is a preview that can disappear. */
    @Volatile private var visionListed: Boolean? = null

    suspend fun checkVisionModel() {
        if (!hasKey() || !isOnline()) return
        visionListed = quietly { GroqModels.VISION in groq.models() } ?: visionListed
    }

    /** Null when the picture could not be opened. */
    suspend fun read(uri: Uri): PhotoReading? = withContext(Dispatchers.Default) {
        val photo = withContext(Dispatchers.IO) { quietly { open(uri) } } ?: return@withContext null
        coroutineScope {
            val code = async { quietly { codes.read(photo) } }
            val ocr = quietly { print.read(photo) } ?: OcrText("", null)
            val fromCode = code.await()?.takeIf { it.batch.isNotBlank() }
            val printed = StripParser.parse(ocr.text)
            val phone = fromCode?.orElse(printed)?.copy(raw = "${fromCode.raw}\n${ocr.text}", doubtful = emptySet()) ?: printed

            val seen = if (canUseVision()) quietly { vision.read(jpeg(photo), ocr.text) }.orEmpty() else emptyList()
            PhotoReading(keepCropped(photo, ocr.area), VisionReader.merge(phone, seen, fromCode != null))
        }
    }

    /** The phone's own reading of a photo that was taken before, and what [agent] reads in it. Neither sees the other's text. */
    suspend fun readPrint(path: String, agent: suspend (ByteArray) -> String): Pair<String, String> = withContext(Dispatchers.Default) {
        val photo = quietly { BitmapFactory.decodeFile(path) } ?: return@withContext "" to ""
        coroutineScope {
            val phone = async { quietly { print.read(photo).text }.orEmpty() }
            val seen = if (canUseVision()) quietly { agent(jpeg(photo)) }.orEmpty() else ""
            phone.await() to seen
        }
    }

    /** Moves a photo from the cache into the app's own storage, for a saved medicine. */
    fun keep(path: String): String {
        val from = File(path)
        val to = File(File(context.filesDir, "strips").apply { mkdirs() }, from.name)
        if (from.exists() && from != to) from.copyTo(to, overwrite = true)
        return to.path
    }

    fun newPhotoFile() = File(File(context.cacheDir, "photos").apply { mkdirs() }, "${UUID.randomUUID()}.jpg")

    private suspend fun canUseVision(): Boolean {
        if (!hasKey() || !isOnline()) return false
        if (visionListed == null) checkVisionModel()
        return visionListed == true
    }

    private fun open(uri: Uri): Bitmap {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(size.outWidth, size.outHeight) / (inSampleSize * 2) >= MAX_SIDE) inSampleSize *= 2
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)!!
        val turn = ExifInterface(bytes.inputStream()).rotationDegrees.toFloat()
        val scale = minOf(1f, MAX_SIDE / maxOf(raw.width, raw.height).toFloat())
        if (turn == 0f && scale == 1f) return raw
        val change = Matrix().apply { postScale(scale, scale); postRotate(turn) }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, change, true)
    }

    private fun jpeg(photo: Bitmap) = ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()

    private fun keepCropped(photo: Bitmap, area: Rect?): String {
        val crop = area?.let {
            val margin = maxOf(photo.width, photo.height) / 16
            Rect(it).apply { inset(-margin, -margin) }.takeIf { r -> r.intersect(0, 0, photo.width, photo.height) && r.width() > 40 && r.height() > 40 }
        }
        val picture = if (crop == null) photo else Bitmap.createBitmap(photo, crop.left, crop.top, crop.width(), crop.height())
        val file = newPhotoFile()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return file.path
    }

    private inline fun <T> quietly(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("StripCheck", "Photo step failed: ${e.message}")
        null
    }

    private companion object {
        const val MAX_SIDE = 1600
    }
}
