package com.algorhythm.pro.fingerprint

import android.util.Log

object AudioFpJni {
    private const val TAG = "AlgoRhythm_Fingerprint"

    val isLibraryLoaded: Boolean = try {
        System.loadLibrary("audiofp")
        true
    } catch (e: UnsatisfiedLinkError) {
        Log.w(TAG, "Native fingerprint library unavailable: ${e.message}")
        false
    }

    external fun computeFingerprint(pcm: ShortArray, sampleRate: Int): String?
}
