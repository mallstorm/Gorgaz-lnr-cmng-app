package app.gaslk.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncryptedCredentialStoreTest {
    private fun store(disk: MutableMap<String, String>) = EncryptedCredentialStore(
        read = disk::get,
        write = { key, value -> disk[key] = value; true },
        remove = { key -> disk.remove(key); true },
    )

    @Test fun credentialsSurviveStoreRecreationAndPreservePasswordCharacters() {
        val disk = mutableMapOf<String, String>()
        assertTrue(store(disk).save(" user@example.test ", "p@ss\nword:42"))

        assertEquals(
            SavedCredentials("user@example.test", "p@ss\nword:42"),
            store(disk).load(),
        )
    }

    @Test fun clearRemovesAutomaticLoginMaterial() {
        val disk = mutableMapOf<String, String>()
        val store = store(disk)
        store.save("user", "password")
        assertTrue(store.hasCredentials())
        assertTrue(store.clear())
        assertFalse(store.hasCredentials())
        assertNull(store.load())
    }
}
