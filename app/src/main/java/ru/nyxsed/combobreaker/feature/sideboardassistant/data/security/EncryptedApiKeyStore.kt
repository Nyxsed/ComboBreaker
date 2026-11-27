package ru.nyxsed.combobreaker.feature.sideboardassistant.data.security

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKeyStore
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException

/**
 * One encrypted file per provider in [directory], which must be excluded from backups
 * (`Context.noBackupFilesDir`): the encryption key stays on the device, so a copy of a file
 * would be useless elsewhere anyway. Keys are not part of the database, of the settings or of
 * deck exports. A device that is rooted or otherwise compromised can still reach them.
 */
class EncryptedApiKeyStore(
    private val directory: () -> File,
    private val cipher: KeyCipher,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ApiKeyStore {

    private val mutex = Mutex()
    private val stored = MutableStateFlow<Set<AIProviderType>?>(null)

    override val storedKeys: Flow<Set<AIProviderType>> = stored
        .onStart { locked { if (stored.value == null) stored.value = scan() } }
        .filterNotNull()

    /** `null` if there is no key or it can no longer be decrypted. */
    override suspend fun get(provider: AIProviderType): ApiKey? = locked {
        try {
            val file = fileOf(provider)
            if (file.isFile) {
                ApiKey(cipher.decrypt(file.readBytes(), provider.name.toByteArray()).decodeToString())
            } else {
                null
            }
        } catch (_: IOException) {
            null
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: RuntimeException) {
            // The Keystore reports some failures as unchecked exceptions; so does a broken file.
            null
        }
    }

    override suspend fun save(provider: AIProviderType, key: ApiKey): Boolean = locked {
        val saved = try {
            val encrypted = cipher.encrypt(key.value.toByteArray(), provider.name.toByteArray())
            val file = fileOf(provider)
            val temporary = File(file.parentFile, "${file.name}.tmp")
            temporary.writeBytes(encrypted)
            // Renaming replaces the file in one step on Android; elsewhere it may need a free name.
            temporary.renameTo(file) || (file.delete() && temporary.renameTo(file))
        } catch (_: IOException) {
            false
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
        stored.value = scan()
        saved
    }

    override suspend fun delete(provider: AIProviderType) = locked {
        fileOf(provider).delete()
        stored.value = scan()
    }

    private suspend fun <T> locked(block: () -> T): T = withContext(dispatcher) { mutex.withLock { block() } }

    private fun scan(): Set<AIProviderType> = AIProviderType.entries.filterTo(mutableSetOf()) { fileOf(it).isFile }

    private fun fileOf(provider: AIProviderType): File {
        val folder = File(directory(), FOLDER).apply { mkdirs() }
        return File(folder, "${provider.name.lowercase()}.key")
    }

    private companion object {
        const val FOLDER = "ai_keys"
    }
}
