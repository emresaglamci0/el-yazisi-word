package app.elyazisi.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManualKeyTest {
    private val key = "AIza" + "a".repeat(35)

    @Test fun extractsTrimmedKey() = assertEquals(key, extractKey("  $key\n"))
    @Test fun rejectsNonKeys() {
        assertNull(extractKey("merhaba"))
        assertNull(extractKey(null))
        assertNull(extractKey("AIza123"))
    }
}
