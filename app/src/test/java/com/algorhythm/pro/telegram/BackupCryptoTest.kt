package com.algorhythm.pro.telegram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    @Test
    fun `seal produces a sealed payload that opens round trip`() {
        val original = ByteArray(4096) { (it % 251).toByte() }
        val sealed = BackupCrypto.seal(original, "correct horse".toCharArray())
        assertTrue(BackupCrypto.isSealed(sealed))
        val opened = BackupCrypto.open(sealed, "correct horse".toCharArray())
        assertTrue(original.contentEquals(opened!!))
    }

    @Test
    fun `wrong key fails to open`() {
        val original = "library database bytes".toByteArray()
        val sealed = BackupCrypto.seal(original, "passphrase".toCharArray())
        assertNull(BackupCrypto.open(sealed, "wrong".toCharArray()))
    }

    @Test
    fun `two seals of the same data differ`() {
        val original = "determinism check".toByteArray()
        val a = BackupCrypto.seal(original, "key".toCharArray())
        val b = BackupCrypto.seal(original, "key".toCharArray())
        assertFalse(a.contentEquals(b))
        assertTrue(original.contentEquals(BackupCrypto.open(a, "key".toCharArray())!!))
        assertTrue(original.contentEquals(BackupCrypto.open(b, "key".toCharArray())!!))
    }

    @Test
    fun `plain data is not detected as sealed`() {
        assertFalse(BackupCrypto.isSealed("SQLite format 3 plain zip".toByteArray()))
        assertFalse(BackupCrypto.isSealed(ByteArray(4)))
    }

    @Test
    fun `sealed payload is not plain sqlite`() {
        val original = "SQLite format 3".toByteArray()
        val sealed = BackupCrypto.seal(original, "key".toCharArray())
        assertFalse(String(sealed, 0, 15, Charsets.US_ASCII) == "SQLite format 3")
    }

    @Test
    fun `unicode passphrase works`() {
        val original = "backup-with-émoji-🎵".toByteArray()
        val sealed = BackupCrypto.seal(original, "ключ🔑".toCharArray())
        assertTrue(original.contentEquals(BackupCrypto.open(sealed, "ключ🔑".toCharArray())!!))
        assertEquals("ARB1", String(sealed, 0, 4, Charsets.US_ASCII))
    }
}
