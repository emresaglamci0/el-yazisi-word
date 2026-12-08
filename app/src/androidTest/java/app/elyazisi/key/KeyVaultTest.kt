package app.elyazisi.key

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyVaultTest {
    private lateinit var vault: KeyVault

    @Before fun setUp() {
        vault = KeyVault(InstrumentationRegistry.getInstrumentation().targetContext)
        vault.clear()
    }

    @Test fun saveLoadRoundTrip() {
        vault.save("AIzaTestKey1234")
        assertEquals("AIzaTestKey1234", vault.load())
    }

    @Test fun clearRemoves() {
        vault.save("AIzaTestKey1234")
        vault.clear()
        assertNull(vault.load())
    }

    @Test fun loadWithoutSaveIsNull() {
        assertNull(vault.load())
    }
}
