package ru.nyxsed.combobreaker.feature.backup.data

import android.content.Context
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupProblem
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupFiles
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject

/** Files chosen in the system's picker: no storage permission is needed for them. */
class ContentResolverBackupFiles @Inject constructor(
    @ApplicationContext private val context: Context,
) : BackupFiles {

    override suspend fun read(uri: String): BackupResult<String> = access {
        val input = context.contentResolver.openInputStream(uri.toUri()) ?: throw IOException("No stream")
        input.use { stream ->
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                // A chosen file may be anything: a huge one is not read into memory.
                if (bytes.size() + count > MAX_BYTES) return@access BackupResult.Failure(BackupProblem.TooLarge)
                bytes.write(buffer, 0, count)
            }
            BackupResult.Success(bytes.toString(Charsets.UTF_8.name()))
        }
    }

    override suspend fun write(uri: String, text: String): BackupResult<Unit> = access {
        // "wt": a longer file that is overwritten must not keep its tail.
        val output = context.contentResolver.openOutputStream(uri.toUri(), "wt")
            ?: throw IOException("No stream")
        output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        BackupResult.Success(Unit)
    }

    private suspend fun <T> access(block: () -> BackupResult<T>): BackupResult<T> = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (_: IOException) {
            BackupResult.Failure(BackupProblem.FileAccess)
        } catch (_: SecurityException) {
            BackupResult.Failure(BackupProblem.FileAccess)
        } catch (_: IllegalArgumentException) {
            BackupResult.Failure(BackupProblem.FileAccess)
        }
    }

    private companion object {
        const val MAX_BYTES = 32 * 1024 * 1024
    }
}
