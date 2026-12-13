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
}
