package ci.kalyno.app.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seule la règle de reconnaissance est testable sur la JVM (le chiffrement lui-même exige l'Android Keystore). */
class TokenCipherTest {

    @Test fun valeurChiffreeReconnueParSonPrefixe() {
        assertTrue(TokenCipher.isEncrypted(TokenCipher.PREFIX + "AAAA"))
    }

    @Test fun ancienJetonEnClair_estRelutelQuel() {
        val legacy = "eyJhbGciOiJIUzI1NiJ9.exemple"
        assertFalse(TokenCipher.isEncrypted(legacy))
        assertEquals(legacy, TokenCipher.reveal(legacy))
    }
}
