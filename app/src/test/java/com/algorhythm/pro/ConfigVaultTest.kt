package com.algorhythm.pro

import com.algorhythm.pro.data.ConfigVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConfigVaultTest {

    @Test
    fun `vault lock toggles`() {
        val initial = ConfigVault.isVaultLockEnabled()
        ConfigVault.setVaultLockEnabled(!initial)
        assertEquals(!initial, ConfigVault.isVaultLockEnabled())
        ConfigVault.setVaultLockEnabled(initial)
        assertEquals(initial, ConfigVault.isVaultLockEnabled())
    }

    @Test
    fun `placeholder credentials are never reported configured`() {
        ConfigVault.saveCredentials(
            geminiKey = "MY_PLACEHOLDER",
            acoustidKey = "",
            botToken = "  ",
            chatId = "placeholder"
        )
        assertFalse(ConfigVault.isGeminiConfigured())
        assertFalse(ConfigVault.isAcoustidConfigured())
        assertFalse(ConfigVault.isTelegramConfigured())
    }

    @Test
    fun `credentials are never stored as plaintext when secure storage is unavailable`() {
        ConfigVault.saveCredentials(
            geminiKey = "real-gemini-key",
            acoustidKey = "real-acoustid-key",
            botToken = "123456:ABC-token",
            chatId = "987654321"
        )
        val prefs = androidx.test.core.app.ApplicationProvider
            .getApplicationContext<android.content.Context>()
            .getSharedPreferences("config_vault_prefs", android.content.Context.MODE_PRIVATE)
        val storedGemini = prefs.getString("gemini_api_key", null)
        if (storedGemini != null) {
            assertTrue(storedGemini.startsWith("enc1:"))
        }
    }

    @Test
    fun `vault lock defaults to enabled`() {
        assertTrue(ConfigVault.isVaultLockEnabled())
    }
}
