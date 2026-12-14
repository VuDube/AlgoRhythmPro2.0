package com.algorhythm.pro

import com.algorhythm.pro.data.RemoteConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigTest {

    @Test
    fun `parses the documented config payload`() {
        val policy = RemoteConfig.parsePolicy(
            """
            {
              "liveLookupEnabled": false,
              "liveLookupMinIntervalMs": 2500
            }
            """.trimIndent()
        )

        assertFalse(policy.enabled)
        assertEquals(2500L, policy.minIntervalMs)
    }

    @Test
    fun `defaults hold when fields are missing`() {
        val policy = RemoteConfig.parsePolicy("""{"unrelated": true}""")

        assertTrue(policy.enabled)
        assertEquals(1000L, policy.minIntervalMs)
    }

    @Test
    fun `a blank payload keeps recognition enabled`() {
        val policy = RemoteConfig.parsePolicy("   ")

        assertTrue(policy.enabled)
    }

    @Test
    fun `a corrupted payload keeps recognition enabled`() {
        val policy = RemoteConfig.parsePolicy("not json at all <html>")

        assertTrue(policy.enabled)
    }

    @Test
    fun `parses intelligence kill switch flags`() {
        val policy = RemoteConfig.parsePolicy(
            """
            {
              "liveLookupEnabled": true,
              "voiceEnabled": false,
              "visualEnabled": false
            }
            """.trimIndent()
        )
        assertTrue(policy.enabled)
        assertFalse(policy.voiceEnabled)
        assertFalse(policy.visualEnabled)
    }

    @Test
    fun `intelligence flags default on when missing`() {
        val policy = RemoteConfig.parsePolicy("{}")
        assertTrue(policy.voiceEnabled)
        assertTrue(policy.visualEnabled)
    }

    @Test
    fun `ambient kill switch parses and defaults on`() {
        val off = RemoteConfig.parsePolicy(
            """
            {
              "liveLookupEnabled": true,
              "ambientEnabled": false
            }
            """.trimIndent()
        )
        assertTrue(off.enabled)
        assertTrue(!off.ambientEnabled)

        val defaults = RemoteConfig.parsePolicy("{}")
        assertTrue(defaults.ambientEnabled)
    }
}
