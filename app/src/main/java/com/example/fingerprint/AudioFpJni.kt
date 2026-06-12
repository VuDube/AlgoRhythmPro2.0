package com.example.fingerprint

import android.util.Log

object AudioFpJni {
    private const val TAG = "AlgoRhythm_JNI"

    init {
        try {
            System.loadLibrary("audiofp")
            Log.i(TAG, "Native audiofp NDK dynamic library loaded successfully.")
        } catch (e: UnsatisfiedLinkError) {
            Log.w(TAG, "Native library 'libaudiofp.so' not loaded. Graceful fallback on JVM routines enabled.")
        }
    }

    external fun initFingerprinter(algorithm: Int)
    external fun feedPcm(pcmData: ByteArray)
    external fun getFingerprint(): ByteArray
}
