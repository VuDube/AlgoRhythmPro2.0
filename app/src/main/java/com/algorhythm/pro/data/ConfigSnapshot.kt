package com.algorhythm.pro.data

data class ConfigSnapshot(
    val geminiConfigured: Boolean,
    val acoustidConfigured: Boolean,
    val telegramConfigured: Boolean,
    val vaultLockEnabled: Boolean
)
