package app.elyazisi.form

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class FormRulesTest {
    private fun likert(n: String = "m1", min: Int = 1, max: Int = 5) =
        FormField(n, type = FieldType.LIKERT, min = min, max = max)

    private fun tpl(vararg f: FormField) = FormTemplate(fields = f.toList())
    private fun ok(n: String, v: String?) = RawCell(n, v, "ok")

    @Test
    fun splitsByPagesPerForm() {
        val p = splitIntoParticipants(listOf("a", "b", "c", "d", "e", "f"), 2, 1)
        assertEquals(listOf("K001", "K002", "K003"), p.map { it.id })
        assertEquals(listOf("c", "d"), p[1].pageIds)
        assertTrue(p.none { it.incompletePages })
    }

    @Test
    fun oddPageCountMarksLastIncomplete() {
        val p = splitIntoParticipants(List(7) { "p$it" }, 2, 1)
        assertEquals("K004", p.last().id)
        assertTrue(p.last().incompletePages)
        assertFalse(p.first().incompletePages)
    }

    @Test
    fun numberingContinuesFromStart() {
        assertEquals("K031", splitIntoParticipants(listOf("a", "b"), 2, 31).first().id)
    }

    @Test
    fun validLikertIsOk() {
        val c = validate(tpl(likert()), listOf(ok("m1", " 4 ")))["m1"]!!
        assertEquals(CellStatus.OK, c.status)
        assertEquals("4", c.value)
    }

    @Test
    fun blankIsBosNotSuspicious() {
        val c = validate(tpl(likert()), listOf(RawCell("m1", null, "bos")))["m1"]!!
        assertEquals(CellStatus.BOS, c.status)
        assertNull(c.value)
        assertFalse(c.status.suspicious)
    }

    @Test
    fun cokluKeepsAlternatives() {
        val c = validate(tpl(likert()), listOf(RawCell("m1", "3", "coklu", listOf("3", "4"))))["m1"]!!
        assertEquals(CellStatus.COKLU, c.status)
        assertNull(c.value)
        assertEquals(listOf("3", "4"), c.alternatives)
        assertTrue(c.status.suspicious)
    }

    @Test
    fun rejectsOutOfTemplateValues() {
        val t = tpl(likert("a"), likert("b"), likert("c"), likert("d"))
        val r = validate(t, listOf(ok("a", "4.0"), ok("b", "IV"), ok("c", "6"), ok("zzz", "1")))
        assertEquals(CellStatus.OKUNAMADI, r["a"]!!.status)
        assertEquals(CellStatus.OKUNAMADI, r["b"]!!.status)
        assertEquals(CellStatus.OKUNAMADI, r["c"]!!.status)
        assertEquals(CellStatus.OKUNAMADI, r["d"]!!.status)
        assertNull(r["zzz"])
        assertNull(r["a"]!!.value)
    }

    @Test
    fun numberOutOfRangeIsSupheliAndKeepsValue() {
        val f = FormField("yas", type = FieldType.NUMBER, min = 18, max = 99)
        val c = validate(tpl(f), listOf(ok("yas", "120")))["yas"]!!
        assertEquals(CellStatus.SUPHELI, c.status)
        assertEquals("120", c.value)
        assertEquals(CellStatus.OKUNAMADI, validate(tpl(f), listOf(ok("yas", "1.5")))["yas"]!!.status)
    }

    @Test
    fun choiceMatchesLabelCaseInsensitive() {
        val f = FormField("cins", type = FieldType.CHOICE, options = listOf("Kadın", "Erkek"))
        val c = validate(tpl(f), listOf(ok("cins", "  KADIN ")))["cins"]!!
        assertEquals(CellStatus.OK, c.status)
        assertEquals("Kadın", c.value)
        assertEquals(CellStatus.OKUNAMADI, validate(tpl(f), listOf(ok("cins", "diger")))["cins"]!!.status)
    }

    @Test
    fun textCollapsesWhitespace() {
        val f = FormField("not", type = FieldType.TEXT)
        assertEquals("a b c", validate(tpl(f), listOf(ok("not", " a\nb\t c ")))["not"]!!.value)
        assertEquals(CellStatus.BOS, validate(tpl(f), listOf(ok("not", "  ")))["not"]!!.status)
    }

    @Test
    fun revalidateNarrowedRangeFlags() {
        val t = tpl(likert(max = 5))
        val r = revalidate(
            t,
            mapOf(
                "m1" to Cell("6", CellStatus.OK),
            ),
        )
        assertEquals(Cell("6", CellStatus.SUPHELI), r["m1"]) // template edits never wipe values
        val r2 = revalidate(t, mapOf("m1" to Cell("6", CellStatus.KULLANICI)))
        assertEquals(CellStatus.SUPHELI, r2["m1"]!!.status)
        assertEquals("6", r2["m1"]!!.value)
    }

    @Test
    fun revalidateNewFieldIsOkunmadi() {
        val r = revalidate(tpl(likert("a"), likert("b")), mapOf("a" to Cell("3", CellStatus.OK), "gone" to Cell("1", CellStatus.OK)))
        assertEquals(CellStatus.OK, r["a"]!!.status)
        assertEquals(CellStatus.OKUNMADI, r["b"]!!.status)
        assertNull(r["gone"])
    }

    @Test
    fun exportValueCodesChoice() {
        val f = FormField("cins", type = FieldType.CHOICE, options = listOf("Kadın", "Erkek"))
        assertEquals("2", exportValue(f, Cell("Erkek", CellStatus.OK)))
    }

    @Test
    fun exportValueBlankForSuspicious() {
        assertNull(exportValue(likert(), Cell(null, CellStatus.COKLU)))
        assertNull(exportValue(likert(), Cell(null, CellStatus.BOS)))
        assertNull(exportValue(likert(), Cell("120", CellStatus.SUPHELI)))
    }

    @Test
    fun exportValueSupheliOnlyForNumber() {
        assertEquals("120", exportValue(FormField("yas", type = FieldType.NUMBER, max = 99), Cell("120", CellStatus.SUPHELI)))
        assertNull(exportValue(likert(), Cell("6", CellStatus.SUPHELI)))
        assertNull(exportValue(FormField("c", type = FieldType.CHOICE, options = listOf("A")), Cell("B", CellStatus.SUPHELI)))
        assertNull(exportValue(FormField("t", type = FieldType.TEXT), Cell("x", CellStatus.SUPHELI)))
    }

    @Test
    fun duplicatePaperNumbersFound() {
        fun p(id: String, v: String?) = Participant(id, emptyList(), mapOf("kagit_no" to Cell(v, CellStatus.OK)))
        assertEquals(setOf("7"), duplicatePaperNumbers(listOf(p("K001", "7"), p("K002", "7"), p("K003", "8"), p("K004", null))))
    }

    @Test
    fun groupExpandsFields() {
        val t = FormTemplate(groups = listOf(ItemGroup("m", 1, 3, 1, 5, listOf("x"))), fields = listOf(likert("a")))
        assertEquals(listOf("a", "m1", "m2", "m3"), t.allFields().map { it.name })
        assertEquals("x", t.allFields()[1].label)
        assertEquals("", t.allFields()[2].label)
    }

    @Test
    fun revalidateKeepsUserBlank() {
        val c = Cell(null, CellStatus.KULLANICI)
        assertEquals(c, revalidate(tpl(likert()), mapOf("m1" to c))["m1"])
    }

    @Test
    fun revalidateTwiceKeepsUserValue() {
        val t = tpl(likert(max = 5))
        val once = revalidate(t, mapOf("m1" to Cell("6", CellStatus.KULLANICI)))
        val twice = revalidate(t, once)
        assertEquals(Cell("6", CellStatus.SUPHELI), once["m1"])
        assertEquals(once, twice)
    }

    @Test(expected = IllegalArgumentException::class)
    fun requiresPositivePagesPerForm() {
        splitIntoParticipants(listOf("a"), 0, 1)
    }

    @Test
    fun blankChoiceNeverMatches() {
        val f = FormField("c", type = FieldType.CHOICE, options = listOf("", "A"))
        assertEquals(CellStatus.OKUNAMADI, validate(tpl(f), listOf(ok("c", "  ")))["c"]!!.status)
    }

    @Test
    fun textCollapsesNbsp() {
        val f = FormField("t", type = FieldType.TEXT)
        assertEquals("a b", validate(tpl(f), listOf(ok("t", "a" + 0xA0.toChar() + 0xA0.toChar() + "b")))["t"]!!.value)
    }

    @Test
    fun duplicateConflictingNamesUnreadable() {
        val t = tpl(likert("m1"))
        assertEquals(CellStatus.OKUNAMADI, validate(t, listOf(ok("m1", "2"), ok("m1", "3")))["m1"]!!.status)
        assertEquals(Cell("2", CellStatus.OK), validate(t, listOf(ok("m1", "2"), ok("m1", "2")))["m1"])
    }
}
