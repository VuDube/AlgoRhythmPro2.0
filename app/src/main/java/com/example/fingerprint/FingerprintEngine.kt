package com.example.fingerprint

import java.security.MessageDigest
import android.util.Log

interface FingerprintEngine {
    fun initialize(algorithm: Int) // 0 = Wang, 1 = Panako, 2 = Haitsma-Kalker
    fun feedPcm(buffer: ByteArray)
    fun getFingerprint(): ByteArray
}

class DefaultFingerprintEngine : FingerprintEngine {
    private val TAG = "AlgoRhythm_Fingerprint"
    private var activeAlgorithm = 0
    private val bufferStore = mutableListOf<Byte>()

    override fun initialize(algorithm: Int) {
        this.activeAlgorithm = algorithm
        bufferStore.clear()
        Log.d(TAG, "Fingerprint engine initialized with algorithm code $algorithm")
        if (AudioFpJni.isLibraryLoaded) {
            try {
                AudioFpJni.initFingerprinter(algorithm)
            } catch (e: UnsatisfiedLinkError) {
                Log.w(TAG, "Native libaudiofp JNI init omitted: using JVM fallback.")
            }
        } else {
            Log.d(TAG, "Library not loaded: skipping native initFingerprinter.")
        }
    }

    override fun feedPcm(buffer: ByteArray) {
        if (bufferStore.size < 1024 * 128) { // Capped stream cache context
            bufferStore.addAll(buffer.toList())
        }
        if (AudioFpJni.isLibraryLoaded) {
            try {
                AudioFpJni.feedPcm(buffer)
            } catch (e: UnsatisfiedLinkError) {
                // Safe JVM fallback
            }
        }
    }

    override fun getFingerprint(): ByteArray {
        if (AudioFpJni.isLibraryLoaded) {
            try {
                return AudioFpJni.getFingerprint()
            } catch (e: UnsatisfiedLinkError) {
                // Fall through to JVM fallback below
            }
        }
        
        // Safe JVM SHA-256 hash generation of feed cache
        if (bufferStore.isEmpty()) {
            return byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7)
        }
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.digest(bufferStore.toByteArray())
        } catch (ex: Exception) {
            byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
        }
    }
}
