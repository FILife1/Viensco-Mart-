package com.example.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun `pin format requires at least 6 digits and rejects non-digits`() {
        assertFalse(PinHasher.isValidPinFormat("12345"))
        assertFalse(PinHasher.isValidPinFormat("12345a"))
        assertTrue(PinHasher.isValidPinFormat("123456"))
        assertTrue(PinHasher.isValidPinFormat("98765432"))
    }

    @Test
    fun `per-user salts are unique and produce distinct hashes`() {
        val salt1 = PinHasher.generateSalt()
        val salt2 = PinHasher.generateSalt()
        assertNotEquals(salt1, salt2)

        val hash1 = PinHasher.hashPin("246810", salt1)
        val hash2 = PinHasher.hashPin("246810", salt2)
        assertNotEquals(hash1, hash2)
    }

    @Test
    fun `verifyPin succeeds for matching pin and fails for mismatch or malformed salt`() {
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hashPin("482910", salt)

        assertTrue(PinHasher.verifyPin("482910", salt, hash))
        assertFalse(PinHasher.verifyPin("482911", salt, hash))
        assertFalse(PinHasher.verifyPin("", salt, hash))
        assertFalse(PinHasher.verifyPin("482910", "not-valid-base64!!!", hash))
    }
}
