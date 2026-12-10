package app.elyazisi.export

import app.elyazisi.form.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormExportTest {
    private val tpl = FormTemplate(
        fields = listOf(
            FormField("cinsiyet", "Cinsiyet", FieldType.CHOICE, options = listOf("Kadın", "Erkek")),
            FormField("yas", "Yaş", FieldType.NUMBER, 18, 99),
            FormField("ad", "Ad", FieldType.TEXT),
            FormField("serbest", "Serbest", FieldType.NUMBER),
        ),
        groups = listOf(ItemGroup("m", 1, 2, 1, 5, listOf("Birinci", "İkinci"))),
    )
    private fun cell(v: String?, s: CellStatus = CellStatus.OK) = Cell(v, s)
    private fun p(id: String, cells: Map<String, Cell>, approved: Boolean = false, read: Boolean = true, inc: Boolean = false) =
        Participant(id, listOf("p$id"), cells, approved, read, inc)
    private fun form(vararg ps: Participant) = FormData(1, tpl, ps.toList())

    @Test fun veriHeaderAndOrder() {
        val t = FormExport.tables(form(p("K001", mapOf("yas" to cell("30"), "m1" to cell("4")))))
        assertEquals(listOf("Veri", "Sözlük", "Şüpheliler"), t.keys.toList())
        val v = t.getValue("Veri")
        assertEquals(listOf("katilimci", "cinsiyet", "yas", "ad", "serbest", "m1", "m2", "kontrol"), v[0])
        assertEquals("K001", v[1][0])
        assertEquals(30, v[1][2])
        assertEquals(4, v[1][5])
    }

    @Test fun choiceCodedAndDictionaryHasLabels() {
        val t = FormExport.tables(form(p("K001", mapOf("cinsiyet" to cell("Erkek"), "ad" to cell("Ayşe")))))
        val v = t.getValue("Veri")
        assertEquals(2, v[1][1])
        assertEquals("Ayşe", v[1][3])
        val d = t.getValue("Sözlük")
        assertEquals(listOf("degisken", "soru_metni", "tur", "aralik_veya_kodlar"), d[0])
        assertEquals(listOf<Any?>("cinsiyet", "Cinsiyet", "seçenek", "1=Kadın; 2=Erkek"), d[1])
        assertEquals(listOf<Any?>("yas", "Yaş", "sayı", "18–99"), d[2])
        assertEquals(listOf<Any?>("ad", "Ad", "metin", ""), d[3])
        assertEquals(listOf<Any?>("serbest", "Serbest", "sayı", ""), d[4])
        assertEquals(listOf<Any?>("m1", "Birinci", "madde", "1–5"), d[5])
    }

    @Test fun blankAndSuspiciousAreEmpty() {
        val t = FormExport.tables(form(p("K001", mapOf(
            "ad" to cell(null, CellStatus.BOS), "m1" to cell(null, CellStatus.COKLU), "m2" to cell(null, CellStatus.OKUNAMADI)))))
        val r = t.getValue("Veri")[1]
        assertNull(r[3]); assertNull(r[5]); assertNull(r[6])
        assertEquals(
            listOf(listOf<Any?>("katilimci", "degisken", "durum"),
                listOf("K001", "m1", "çoklu işaret"), listOf("K001", "m2", "okunamadı")),
            t.getValue("Şüpheliler"))
    }

    @Test fun numberSupheliKeepsValueAndListed() {
        val t = FormExport.tables(form(p("K001", mapOf("yas" to cell("150", CellStatus.SUPHELI)))))
        assertEquals(150, t.getValue("Veri")[1][2])
        assertEquals(listOf<Any?>("K001", "yas", "aralık dışı"), t.getValue("Şüpheliler")[1])
    }

    @Test fun kontrolColumnStates() {
        val t = FormExport.tables(form(
            p("K001", emptyMap(), approved = true),
            p("K002", mapOf("yas" to cell("150", CellStatus.SUPHELI)), approved = true),
            p("K003", emptyMap(), read = false),
            p("K004", emptyMap(), approved = true, inc = true),
            p("K005", emptyMap(), approved = false),
        ))
        assertEquals(listOf("onaylı", "şüpheli var", "okunmadı", "eksik sayfa", "bakılmadı"), t.getValue("Veri").drop(1).map { it.last() })
    }

    @Test fun kontrolUnreadWins() {
        val t = FormExport.tables(form(
            p("K001", mapOf("yas" to cell("150", CellStatus.SUPHELI)), approved = true, read = false),
            p("K002", mapOf("yas" to cell(null, CellStatus.OKUNMADI)), approved = true),
        ))
        assertEquals(listOf("okunmadı", "okunmadı"), t.getValue("Veri").drop(1).map { it.last() })
    }

    @Test fun unreadCellsListed() {
        val t = FormExport.tables(form(p("K001", mapOf("yas" to cell(null, CellStatus.OKUNMADI)))))
        assertEquals(listOf<Any?>("K001", "yas", "okunmadı"), t.getValue("Şüpheliler")[1])
    }

    @Test fun nonNumberSupheliIsGecersiz() {
        val t = FormExport.tables(form(p("K001", mapOf("cinsiyet" to cell("x", CellStatus.SUPHELI)))))
        assertEquals(listOf<Any?>("K001", "cinsiyet", "geçersiz"), t.getValue("Şüpheliler")[1])
    }
}
