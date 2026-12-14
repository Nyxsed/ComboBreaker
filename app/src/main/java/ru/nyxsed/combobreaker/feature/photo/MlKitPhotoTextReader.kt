package ru.nyxsed.combobreaker.feature.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.hypot

private const val PHOTO_AUTHORITY_SUFFIX = ".photos"

/** The file the camera writes to. There is only one, so it survives the app being restarted meanwhile. */
fun cameraPhotoUri(context: Context): Uri {
    val file = File(context.cacheDir, "photo/capture.jpg").apply { parentFile?.mkdirs() }
    return FileProvider.getUriForFile(context, context.packageName + PHOTO_AUTHORITY_SUFFIX, file)
}

/** The Latin text recognizer of ML Kit with its model inside the app. */
class MlKitPhotoTextReader @Inject constructor(
    @ApplicationContext private val context: Context,
) : PhotoTextReader {

    override suspend fun read(uri: String): PhotoText? = withContext(Dispatchers.IO) {
        val parsed = Uri.parse(uri)
        val bitmap = try {
            decode(parsed)
        } catch (e: IOException) {
            return@withContext null
        } catch (e: SecurityException) {
            return@withContext null
        }
        // The camera's file is not needed any more.
        if (parsed.authority == context.packageName + PHOTO_AUTHORITY_SUFFIX) {
            context.contentResolver.delete(parsed, null, null)
        }
        val text = recognize(bitmap) ?: return@withContext null
        PhotoText(bitmap.width, bitmap.height, text.textBlocks.flatMap { it.lines }.mapNotNull { it.toTextLine() })
    }

    /** ImageDecoder turns the picture upright. The set line of a card is tiny, so much detail is kept. */
    private fun decode(uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longSide = maxOf(info.size.width, info.size.height)
            // A small picture is enlarged: the tiny text at the bottom of a card is read better then.
            val scale = when {
                longSide > MAX_SIDE -> MAX_SIDE.toFloat() / longSide
                longSide < SMALL_SIDE -> 2f
                else -> 1f
            }
            if (scale != 1f) {
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1),
                )
            }
        }
    }

    private suspend fun recognize(bitmap: Bitmap): Text? {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { continuation ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { continuation.resume(it) }
                    .addOnFailureListener { continuation.resume(null) }
            }
        } finally {
            recognizer.close()
        }
    }

    private fun Text.Line.toTextLine(): TextLine? {
        // Corners clockwise from the top left one, as the text is read.
        val (topLeft, topRight, _, bottomLeft) = cornerPoints?.takeIf { it.size == 4 } ?: return null
        val height = hypot((bottomLeft.x - topLeft.x).toFloat(), (bottomLeft.y - topLeft.y).toFloat())
        val angle = Math.toDegrees(
            atan2((topRight.y - topLeft.y).toDouble(), (topRight.x - topLeft.x).toDouble()),
        ).toFloat()
        return TextLine(text, (topLeft.x + bottomLeft.x) / 2f, (topLeft.y + bottomLeft.y) / 2f, height, angle)
    }

    private operator fun <T> Array<T>.component4(): T = this[3]

    private companion object {
        const val MAX_SIDE = 4096
        const val SMALL_SIDE = 2000
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PhotoModule {
    @Binds
    abstract fun bindPhotoTextReader(impl: MlKitPhotoTextReader): PhotoTextReader
}
