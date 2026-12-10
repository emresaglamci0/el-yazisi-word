package app.elyazisi.export

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XlsxWriterTest {
    private fun parts(sheets: List<Pair<String, List<List<Any?>>>>): Map<String, String> {
        val bos = ByteArrayOutputStream()
        XlsxWriter.write(sheets, bos)
        val zin = ZipInputStream(ByteArrayInputStream(bos.toByteArray()))
        val m = mutableMapOf<String, String>()
        while (true) {
            val e = zin.nextEntry ?: break
            m[e.name] = zin.readBytes().toString(Charsets.UTF_8)
        }
        return m
    }

    private fun parse(s: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(ByteArrayInputStream(s.toByteArray(Charsets.UTF_8)))

    @Test fun requiredPartsAndSheets() {
        val m = parts(listOf("Veri" to listOf(listOf("a")), "Sözlük" to listOf(listOf("b")), "Şüpheliler" to listOf(listOf("c"))))
        assertTrue(m.keys.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
            "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "xl/worksheets/sheet3.xml")))
        val wb = m.getValue("xl/workbook.xml")
        for (n in listOf("Veri", "Sözlük", "Şüpheliler")) assertTrue(wb.contains("name=\"$n\""))
        m.values.forEach { parse(it) }
    }

    @Test fun numbersAreNumericCells() {
        val s = parts(listOf("Veri" to listOf(listOf("x", null), listOf("y", 4)))).getValue("xl/worksheets/sheet1.xml")
        assertTrue(s.contains("<c r=\"B2\"><v>4</v></c>"))
        assertTrue(s.contains("<c r=\"A2\" t=\"inlineStr\">"))
        assertFalse(s.contains("r=\"B1\""))
        assertEquals(0, Regex("<v>4</v>").findAll(s).count() - 1)
    }

    @Test fun xlsxEscapesAndKeepsTurkish() {
        val s = parts(listOf("Veri" to listOf(listOf("Ş & <ı>\u0000")))).getValue("xl/worksheets/sheet1.xml")
        assertTrue(s.contains("Ş &amp; &lt;ı&gt;"))
        parse(s)
    }

    @Test fun columnLettersBeyondZ() {
        val s = parts(listOf("Veri" to listOf(List(28) { it }))).getValue("xl/worksheets/sheet1.xml")
        assertTrue(s.contains("r=\"Z1\"") && s.contains("r=\"AA1\"") && s.contains("r=\"AB1\""))
    }
}
