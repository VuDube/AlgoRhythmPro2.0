package com.algorhythm.pro.biometric

import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity

data class UserSessionProfile(
    val id: Int,
    val name: String,
    val description: String,
    val colorHex: String
)

object BiometricAuthManager {

    val sessionProfiles = listOf(
        UserSessionProfile(1, "Primary Musicologist", "Standard high-fidelity listening profile", "#E01A4F"),
        UserSessionProfile(2, "Acoustic Explorer", "Optimized for natural and classical recordings", "#03B5AA"),
        UserSessionProfile(3, "Ambient Theorist", "Focused on drone, pad, and minimalist soundscapes", "#3A86C8"),
        UserSessionProfile(4, "Synthetic Analyst", "Specializing in synthesizers and electronic music", "#F15BB5"),
        UserSessionProfile(5, "Deep Collector", "Underground archives and raw vinyl-style structures", "#FEE440")
    )

    fun getActiveProfile(): UserSessionProfile {
        val activeId = com.algorhythm.pro.AlgoApplication.instance.activeProfileId
        return sessionProfiles.firstOrNull { it.id == activeId } ?: sessionProfiles.first()
    }

    fun canAuthenticate(activity: FragmentActivity): Boolean {
        val manager = BiometricManager.from(activity)
        return manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }
}
