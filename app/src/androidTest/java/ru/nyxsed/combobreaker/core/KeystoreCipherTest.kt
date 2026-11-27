package ru.nyxsed.combobreaker.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.security.AndroidKeystoreCipher
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.security.EncryptedApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import java.io.File
import java.security.KeyStore

/** The key store on a real Android Keystore, with its own alias and folder. */
@RunWith(AndroidJUnit4::class)
class KeystoreCipherTest {

    private val alias = "combobreaker_test_keys"
    private val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "key-test")

    @After
    fun cleanUp() {
        directory.deleteRecursively()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
    }

    private fun store() = EncryptedApiKeyStore({ directory }, AndroidKeystoreCipher(alias))

    @Test
    fun aKeyIsEncryptedByTheKeystoreAndReadBack() = runBlocking {
        assertTrue(store().save(AIProviderType.GEMINI, ApiKey("not-a-real-key-0123456789")))

        val file = directory.walk().single { it.isFile }
        assertFalse("not-a-real-key" in file.readBytes().decodeToString())
        assertEquals(ApiKey("not-a-real-key-0123456789"), store().get(AIProviderType.GEMINI))

        // A changed file is refused, not decrypted to something else.
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last() + 1).toByte()
        file.writeBytes(bytes)
        assertNull(store().get(AIProviderType.GEMINI))
    }
}
