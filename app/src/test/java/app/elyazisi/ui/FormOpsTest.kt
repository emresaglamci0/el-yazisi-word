package app.elyazisi.ui

import app.elyazisi.form.Cell
import app.elyazisi.form.CellStatus
import app.elyazisi.form.FieldType
import app.elyazisi.form.FormData
import app.elyazisi.form.FormField
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.Participant
import app.elyazisi.form.suspicious
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FormOpsTest {
    private fun num(n: String) = FormField(n, type = FieldType.NUMBER, min = 1, max = 99)
    private fun form(vararg cells: Pair<String, Cell>, t: FormTemplate) =
        FormData(1, t, listOf(Participant("K001", listOf("p1"), cells.toMap(), read = true)))
    private fun ok(v: String) = Cell(v, CellStatus.OK)

    @Test fun renameIntoDeletedNameKeepsRenamedValues() {
        // "yas" is deleted and "age" renamed to "yas": the renamed value must win.
        val f = form("yas" to ok("10"), "age" to ok("20"), t = FormTemplate(listOf(num("yas"), num("age"))))
        val out = f.confirmTemplate(FormTemplate(listOf(num("yas"))), mapOf("age" to "yas"), dropped = setOf("yas"))
        assertEquals(Cell("20", CellStatus.OK), out.participants[0].cells["yas"])
        // Without dropped too: a rename target never takes the stale value.
        val out2 = f.confirmTemplate(FormTemplate(listOf(num("yas"))), mapOf("age" to "yas"))
        assertEquals("20", out2.participants[0].cells["yas"]?.value)
    }

    @Test fun readdedFieldStartsUnread() {
        val f = form("yas" to ok("10"), t = FormTemplate(listOf(num("yas"))))
        val out = f.confirmTemplate(FormTemplate(listOf(num("yas"))), dropped = setOf("yas"))
        assertEquals(CellStatus.OKUNMADI, out.participants[0].cells["yas"]?.status)
        assertEquals(listOf("K001"), out.missing())
    }

    @Test fun approveClearsSuspicion() {
        val f = form(
            "a" to Cell(null, CellStatus.COKLU, listOf("2", "4")), "b" to Cell("50", CellStatus.SUPHELI), "c" to ok("5"),
            t = FormTemplate(listOf(num("a"), num("b"), num("c"))),
        )
        val p = f.approve("K001").participants[0]
        assertFalse(p.cells.values.any { it.status.suspicious })
        assertEquals(Cell(null, CellStatus.KULLANICI), p.cells["a"])
        assertEquals(Cell("50", CellStatus.KULLANICI), p.cells["b"])
        assertEquals(ok("5"), p.cells["c"])
    }

    @Test fun typedNumberOutOfRangeStaysSuspicious() {
        val f = form("yas" to ok("10"), t = FormTemplate(listOf(num("yas"))))
        assertEquals(Cell("150", CellStatus.SUPHELI), f.setCell("K001", "yas", "150").participants[0].cells["yas"])
        assertEquals(Cell("30", CellStatus.KULLANICI), f.setCell("K001", "yas", " 30 ").participants[0].cells["yas"])
        assertEquals(Cell(null, CellStatus.KULLANICI), f.setCell("K001", "yas", null).participants[0].cells["yas"])
    }

    @Test fun approveKeepsInvalidItemSuspicious() {
        val t = FormTemplate(listOf(FormField("m1", type = FieldType.LIKERT, min = 1, max = 5)))
        val c = form("m1" to Cell("6", CellStatus.SUPHELI), t = t).approve("K001").participants[0].cells.getValue("m1")
        assertEquals(CellStatus.SUPHELI, c.status)
        assertEquals(null, app.elyazisi.form.exportValue(t.fields[0], c))
    }
}
