package app.elyazisi.ui.form

import app.elyazisi.form.FieldType
import app.elyazisi.form.FormField
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.ItemGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateDraftTest {
    private val t = FormTemplate(
        listOf(FormField("yas", "Yaşınız", FieldType.NUMBER, 10, 99), FormField("cinsiyet", "", FieldType.CHOICE, options = listOf("Kadın", "Erkek"))),
        listOf(ItemGroup("m", 1, 3, 1, 5, listOf("a", "b", "c"))),
    )

    @Test fun roundTripKeepsTemplate() {
        val d = TemplateDraft.of(t)
        assertTrue(d.valid)
        assertEquals(t, d.toTemplate())
        assertEquals(emptyMap<String, String>(), d.renames())
    }

    @Test fun renamesFieldsAndGroupItems() {
        val d = TemplateDraft.of(t).let {
            it.copy(fields = listOf(it.fields[0].copy(name = "yaş")) + it.fields.drop(1), groups = listOf(it.groups[0].copy(prefix = "s", from = "2")))
        }
        assertTrue(d.valid)
        assertEquals(mapOf("yas" to "yaş", "m1" to "s1", "m2" to "s2", "m3" to "s3"), d.renames())
        assertEquals(listOf("b", "c"), d.toTemplate().groups[0].labels)
    }

    @Test fun invalidRows() {
        val d = TemplateDraft.of(t)
        assertFalse(d.copy(fields = d.fields + DraftField(null, "Yaş", "", FieldType.TEXT)).valid) // same name after conversion
        assertFalse(d.copy(fields = listOf(d.fields[0].copy(min = "50", max = "5"))).valid)
        assertFalse(d.copy(fields = listOf(d.fields[1].copy(options = " \n "))).valid)
        assertFalse(d.copy(groups = listOf(d.groups[0].copy(to = "x"))).valid)
        assertFalse(d.copy(fields = d.fields + DraftField(null, "m2", "", FieldType.TEXT)).valid) // clashes with a group item
        assertFalse(TemplateDraft(emptyList(), emptyList()).valid)
    }

    @Test fun problemsNameTheReason() {
        val d = TemplateDraft.of(t)
        assertEquals(DraftProblem.EMPTY, TemplateDraft(emptyList(), emptyList()).problem)
        assertEquals(DraftProblem.NO_OPTIONS, d.copy(fields = listOf(d.fields[1].copy(options = ""))).problem)
        assertEquals(DraftProblem.GROUP_TOO_BIG, d.copy(groups = listOf(d.groups[0].copy(to = "501"))).problem)
        assertEquals(DraftProblem.NAME, d.copy(fields = listOf(d.fields[0].copy(name = " "))).problem)
        assertEquals(DraftProblem.NUMBERS, d.copy(fields = d.fields + DraftField(null, "x", "", FieldType.LIKERT)).problem)
    }

    @Test fun droppedListsDeletedOriginals() {
        val d = TemplateDraft.of(t)
        assertEquals(emptySet<String>(), d.dropped())
        // yas deleted, then added back as a new row; the group loses item 1.
        val e = d.copy(fields = d.fields.drop(1) + DraftField(null, "yas", "", FieldType.NUMBER), groups = listOf(d.groups[0].copy(from = "2")))
        assertEquals(setOf("yas", "m1"), e.dropped())
    }

    @Test fun optionsAreOnePerLineAndKeepCommas() {
        val d = TemplateDraft.of(t)
        val f = d.fields[1].copy(options = "Evet, kesinlikle\nHayır")
        assertEquals(listOf("Evet, kesinlikle", "Hayır"), d.copy(fields = listOf(f)).toTemplate().fields[0].options)
    }
}
