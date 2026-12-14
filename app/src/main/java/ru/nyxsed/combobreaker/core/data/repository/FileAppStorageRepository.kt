package ru.nyxsed.combobreaker.core.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.AppStorageRepository
import ru.nyxsed.combobreaker.core.model.AppStorageInfo
import ru.nyxsed.combobreaker.core.network.image.CARD_IMAGE_CACHE_DIR
import java.io.File
import java.io.IOException

/**
 * Sizes and clearing on the file system, without an Android context.
 *
 * [clearImageCache] is the way to ask Coil to evict its disk cache; without it only the contents
 * of the images directory are deleted, keeping the directory itself.
 */
class FileAppStorageRepository(
    private val cacheDir: File,
    private val databaseFile: File,
    private val clearImageCache: (() -> Unit)? = null,
) : AppStorageRepository {

    override suspend fun info(): AppResult<AppStorageInfo> = localCall {
        withContext(Dispatchers.IO) {
            AppStorageInfo(
                cardImagesBytes = directoryBytes(cacheDir.resolve(CARD_IMAGE_CACHE_DIR)),
                databaseBytes = DATABASE_SUFFIXES.sumOf { suffix -> sizeOf(File("${databaseFile.path}$suffix")) },
            )
        }
    }

    override suspend fun clearCardImages(): AppResult<Unit> = localCall {
        withContext(Dispatchers.IO) {
            val clear = clearImageCache
            if (clear != null) {
                clear()
            } else {
                deleteContents(cacheDir.resolve(CARD_IMAGE_CACHE_DIR))
            }
        }
    }

    private companion object {
        val DATABASE_SUFFIXES = listOf("", "-wal", "-shm")

        fun sizeOf(file: File): Long = if (file.isFile) file.length() else 0L

        fun directoryBytes(dir: File): Long =
            if (!dir.isDirectory) {
                0L
            } else {
                dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }

        fun deleteContents(dir: File) {
            if (!dir.isDirectory) return
            dir.listFiles()?.forEach { child ->
                if (!child.deleteRecursively()) throw IOException("Could not delete $child")
            }
        }
    }
}
