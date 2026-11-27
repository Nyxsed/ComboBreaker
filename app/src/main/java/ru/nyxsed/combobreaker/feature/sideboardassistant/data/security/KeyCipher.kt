package ru.nyxsed.combobreaker.feature.sideboardassistant.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts a secret. [associatedData] must be the same in both directions, so a
 * value cannot be moved to stand for something else. Both calls may throw on any failure.
 */
interface KeyCipher {
    fun encrypt(plain: ByteArray, associatedData: ByteArray): ByteArray
    fun decrypt(encrypted: ByteArray, associatedData: ByteArray): ByteArray
}

/**
 * AES-256-GCM with a key that is made in the Android Keystore and never leaves it. The result is
 * the length of the initialization vector, the vector and the ciphertext.
 */
class AndroidKeystoreCipher(private val alias: String = DEFAULT_ALIAS) : KeyCipher {

    override fun encrypt(plain: ByteArray, associatedData: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // The Keystore chooses the vector itself.
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        cipher.updateAAD(associatedData)
        val encrypted = cipher.doFinal(plain)
        return byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + encrypted
    }

    override fun decrypt(encrypted: ByteArray, associatedData: ByteArray): ByteArray {
        val ivSize = encrypted.first().toInt()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, encrypted, 1, ivSize))
        cipher.updateAAD(associatedData)
        return cipher.doFinal(encrypted, 1 + ivSize, encrypted.size - 1 - ivSize)
    }

    @Synchronized
    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val DEFAULT_ALIAS = "combobreaker_ai_api_keys"
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
    }
}
