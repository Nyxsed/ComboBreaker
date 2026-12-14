package ru.nyxsed.combobreaker.core.data.repository

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.AppStorageInfo
import java.io.File

class FileAppStorageRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun file(dir: File, path: String, bytes: Int): File {
        val file = File(dir, path)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(bytes))
        return file
    }

    @Test
    fun `missing directories and database files are zero bytes`() = runTest {
        val root = temp.newFolder()
        val repository = FileAppStorageRepository(
            cacheDir = File(root, "cache"),
            databaseFile = File(root, "missing.db"),
        )

        val result = repository.info()

        assertEquals(AppResult.Success(AppStorageInfo(0, 0)), result)
    }

    @Test
    fun `sizes sum the card images and the database with its wal and shm files`() = runTest {
        val root = temp.newFolder()
        val cacheDir = File(root, "cache")
        val imagesDir = File(cacheDir, "card_images")
        file(imagesDir, "a.jpg", 100)
        file(imagesDir, "nested/b.jpg", 50)
        file(cacheDir, "photo/c.jpg", 1000)
        val databaseFile = File(root, "combobreaker.db")
        file(root, databaseFile.name, 200)
        file(root, "${databaseFile.name}-wal", 30)
        file(root, "${databaseFile.name}-shm", 20)
        val repository = FileAppStorageRepository(cacheDir, databaseFile)

        val result = repository.info()

        assertEquals(AppResult.Success(AppStorageInfo(150, 250)), result)
    }

    @Test
    fun `clearing removes only the card images and keeps the directory`() = runTest {
        val root = temp.newFolder()
        val cacheDir = File(root, "cache")
        val imagesDir = File(cacheDir, "card_images")
        file(imagesDir, "a.jpg", 100)
        file(imagesDir, "nested/b.jpg", 50)
        val photo = file(cacheDir, "photo/c.jpg", 1000)
        val symbols = file(cacheDir, "mana_symbols/W.svg", 10)
        val databaseFile = File(root, "combobreaker.db")
        val database = file(root, databaseFile.name, 200)
        val wal = file(root, "${databaseFile.name}-wal", 30)
        val shm = file(root, "${databaseFile.name}-shm", 20)
        val repository = FileAppStorageRepository(cacheDir, databaseFile)

        val result = repository.clearCardImages()

        assertEquals(AppResult.Success(Unit), result)
        assertTrue(imagesDir.isDirectory)
        assertFalse(imagesDir.listFiles().orEmpty().any())
        assertTrue(photo.exists())
        assertTrue(symbols.exists())
        assertTrue(database.exists())
        assertTrue(wal.exists())
        assertTrue(shm.exists())
        assertEquals(AppResult.Success(AppStorageInfo(0, 250)), repository.info())
    }

    @Test
    fun `clearing an absent images directory is not an error`() = runTest {
        val root = temp.newFolder()
        val cacheDir = File(root, "cache").apply { mkdirs() }
        val repository = FileAppStorageRepository(cacheDir, File(root, "combobreaker.db"))

        assertEquals(AppResult.Success(Unit), repository.clearCardImages())
    }
}
