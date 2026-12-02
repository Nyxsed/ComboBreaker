package ru.nyxsed.combobreaker.feature.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject

private const val PHOTO_AUTHORITY_SUFFIX = ".photos"

/** The file the camera writes to. There is only one, so it survives the app being restarted meanwhile. */
fun cameraPhotoUri(context: Context): Uri {
    val file = File(context.cacheDir, "photo/capture.jpg").apply { parentFile?.mkdirs() }
    return FileProvider.getUriForFile(context, context.packageName + PHOTO_AUTHORITY_SUFFIX, file)
}

class AndroidPhotoLoader @Inject constructor(
    @ApplicationContext private val context: Context,
) : PhotoLoader {

    override suspend fun jpeg(uri: String): ByteArray? = withContext(Dispatchers.IO) {
        val parsed = Uri.parse(uri)
        try {
            // ImageDecoder turns the picture upright; compressing the bitmap again drops EXIF and location.
            val source = ImageDecoder.createSource(context.contentResolver, parsed)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longSide = maxOf(info.size.width, info.size.height)
                if (longSide > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longSide
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            bitmap.recycle()
            // The camera's file is not needed any more.
            if (parsed.authority == context.packageName + PHOTO_AUTHORITY_SUFFIX) {
                context.contentResolver.delete(parsed, null, null)
            }
            out.toByteArray()
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }

    private companion object {
        const val MAX_SIDE = 2048
        const val QUALITY = 85
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PhotoModule {
    @Binds
    abstract fun bindPhotoLoader(impl: AndroidPhotoLoader): PhotoLoader
}
