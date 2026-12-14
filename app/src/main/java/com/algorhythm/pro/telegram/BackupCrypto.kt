package com.algorhythm.pro.telegram

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {

    private const val MAGIC = "ARB1"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 210_000

    fun seal(plain: ByteArray, passphrase: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain)
        val output = ByteArray(MAGIC.length + SALT_BYTES + IV_BYTES + encrypted.size)
        var offset = 0
        MAGIC.toByteArray(Charsets.US_ASCII).copyInto(output, offset)
        offset += MAGIC.length
        salt.copyInto(output, offset); offset += SALT_BYTES
        iv.copyInto(output, offset); offset += IV_BYTES
        encrypted.copyInto(output, offset)
        return output
    }

    fun open(sealed: ByteArray, passphrase: CharArray): ByteArray? {
        if (!isSealed(sealed)) return null
        var offset = MAGIC.length
        val salt = sealed.copyOfRange(offset, offset + SALT_BYTES); offset += SALT_BYTES
        val iv = sealed.copyOfRange(offset, offset + IV_BYTES); offset += IV_BYTES
        val encrypted = sealed.copyOfRange(offset, sealed.size)
        return try {
            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(encrypted)
        } catch (e: Exception) {
            null
        }
    }

    fun isSealed(data: ByteArray): Boolean =
        data.size > MAGIC.length + SALT_BYTES + IV_BYTES &&
            String(data, 0, MAGIC.length, Charsets.US_ASCII) == MAGIC

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase, salt, PBKDF2_ITERATIONS, KEY_BITS)
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }
}
