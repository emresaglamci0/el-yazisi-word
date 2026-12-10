package app.elyazisi.form

import org.junit.Test
import org.junit.Assert.assertEquals

class VarNamesTest {
    @Test
    fun varNamesAreUniqueAscii() {
        assertEquals("yasiniz", toVarName("Yaşınız"))
        assertEquals("il_ilce", toVarName("İl/İlçe"))
        assertEquals("v_1_soru", toVarName("1. soru"))
        assertEquals("v", toVarName("???"))
        assertEquals(listOf("yas", "yas_2", "m1", "m1_2"), uniqueNames(listOf("yas", "yas", "m1", "m1")))
    }

    @Test fun circumflexLettersMapped() {
        assertEquals("kagit_no", toVarName("Kâğıt no"))
    }
}
