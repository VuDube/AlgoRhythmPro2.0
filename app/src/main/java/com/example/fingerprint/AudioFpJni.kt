package com.example.fingerprint

import android.util.Log

object AudioFpJni {
    private const val TAG = "AlgoRhythm_JNI"
    var isLibraryLoaded = false
        private set

    init {
        try {
            System.loadLibrary("audiofp")
            isLibraryLoaded = true
            Log.i(TAG, "Native audiofp NDK dynamic library loaded successfully.")
        } catch (e: UnsatisfiedLinkError) {
            isLibraryLoaded = false
            Log.w(TAG, "Native library 'libaudiofp.so' not loaded. Graceful fallback on JVM routines enabled.")
        }
    }

    external fun initFingerprinter(algorithm: Int)
    external fun feedPcm(pcmData: ByteArray)
    external fun getFingerprint(): ByteArray
}
