package com.example.biometric

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

data class UserSessionProfile(
    val id: Int,
    val name: String,
    val description: String,
    val colorHex: String
)

object BiometricAuthManager {
    private const val TAG = "AlgoRhythm_Security"
    private const val KEY_ALIAS = "AlgoRhythmPro_KeySignature"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"

    val sessionProfiles = listOf(
        UserSessionProfile(1, "Primary Musicologist", "Standard high-fidelity analytic profile", "#E01A4F"),
        UserSessionProfile(2, "Acoustic Explorer", "Optimized for natural and classical recordings", "#03B5AA"),
        UserSessionProfile(3, "Ambient Theorist", "Focusing on drone, pad, and minimalist soundscapes", "#3A86C8"),
        UserSessionProfile(4, "Synthetic Analyst", "Specializing in synthesizers, modular rhythms & EDM", "#F15BB5"),
        UserSessionProfile(5, "Deep Collector", "Underground archives and raw vinyl-style structures", "#FEE440")
    )

    private var activeProfileId = 1

    fun getActiveProfile(): UserSessionProfile {
        return sessionProfiles.first { it.id == activeProfileId }
    }

    fun switchActiveProfile(profileId: Int, context: Context, onCompleted: () -> Unit) {
        if (profileId in 1..5) {
            this.activeProfileId = profileId
            Log.i(TAG, "Profile context switched to session profile: ${getActiveProfile().name}")
            // Trigger database migration/recreation based on profile database files
            onCompleted()
        }
    }

    fun getCipher(): Cipher? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(KEY_ALIAS)) {
                generateSymmetricKey()
            }
            val secretKey = keyStore.getKey(KEY_ALIAS, null) as SecretKey
            Cipher.getInstance("${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_CBC}/${KeyProperties.ENCRYPTION_PADDING_PKCS7}").apply {
                init(Cipher.ENCRYPT_MODE, secretKey)
            }
        } catch (e: Exception) {
            Log.e(TAG, "KeyStore cipher assembly error: ${e.message}")
            null
        }
    }

    private fun generateSymmetricKey() {
        try {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
                    .setUserAuthenticationRequired(false) // Set to false to support background or non-hardware testing
                    .build()
            )
            keyGenerator.generateKey()
            Log.i(TAG, "Android KeyStore secure symmetric key instantiated.")
        } catch (e: Exception) {
            Log.e(TAG, "Symmetric key generation error: ${e.message}")
        }
    }
}
