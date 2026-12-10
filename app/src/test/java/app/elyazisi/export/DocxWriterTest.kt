package app.elyazisi.export

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxWriterTest {
    private fun parts(pages: List<String>): Map<String, String> {
        val bos = ByteArrayOutputStream()
        DocxWriter.write(pages, bos)
        val zin = ZipInputStream(ByteArrayInputStream(bos.toByteArray()))
        val m = mutableMapOf<String, String>()
        while (true) {
            val e = zin.nextEntry ?: break
            m[e.name] = zin.readBytes().toString(Charsets.UTF_8)
        }
        return m
    }

    @Test fun containsRequiredParts() {
        val m = parts(listOf("a"))
        assertTrue(m.keys.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml")))
    }

    @Test fun defaultFontIsTimesNewRoman14() {
        val m = parts(listOf("a"))
        val styles = m.getValue("word/styles.xml")
        assertTrue(styles.contains("w:docDefaults"))
        assertTrue(styles.contains("w:ascii=\"Times New Roman\""))
        assertTrue(styles.contains("<w:sz w:val=\"28\"/>")) // half-points: 28 = 14 pt
        assertTrue(m.getValue("word/_rels/document.xml.rels").contains("Target=\"styles.xml\""))
        assertTrue(m.getValue("[Content_Types].xml").contains("/word/styles.xml"))
        javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(styles.toByteArray(Charsets.UTF_8)))
    }

    @Test fun oneParagraphPerLineAndPageBreakBetweenPages() {
        val doc = parts(listOf("a\nb", "c")).getValue("word/document.xml")
        assertEquals(3, Regex("<w:t xml:space=\"preserve\">").findAll(doc).count())
        assertEquals(1, Regex("w:type=\"page\"").findAll(doc).count())
    }

    @Test fun escapesXmlAndKeepsTurkish() {
        val doc = parts(listOf("Ş & ğ <ı> \"İ\"")).getValue("word/document.xml")
        assertTrue(doc.contains("Ş &amp; ğ &lt;ı&gt;"))
        assertTrue(doc.contains("İ"))
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(doc.toByteArray(Charsets.UTF_8)))
    }

    @Test fun dropsIllegalXmlCharsKeepsEmojiAndSplitsLoneCr() {
        val doc = parts(listOf("a\u0000b\u000Bc\rd 😀 \uD83D x")).getValue("word/document.xml")
        assertTrue(doc.contains(">abc<"))
        assertTrue(doc.contains(">d 😀  x<"))
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(doc.toByteArray(Charsets.UTF_8)))
    }

    @Test fun tableHasRowsAndCells() {
        val bos = ByteArrayOutputStream()
        DocxWriter.writeTable(listOf(listOf("a", "Ş & b"), listOf("c", "d"), listOf("e", "f")), bos)
        val zin = ZipInputStream(ByteArrayInputStream(bos.toByteArray()))
        val m = mutableMapOf<String, String>()
        while (true) { val e = zin.nextEntry ?: break; m[e.name] = zin.readBytes().toString(Charsets.UTF_8) }
        val doc = m.getValue("word/document.xml")
        assertTrue(doc.contains("<w:tbl>"))
        assertTrue(doc.contains("</w:tblPr><w:tblGrid><w:gridCol/><w:gridCol/></w:tblGrid>"))
        assertEquals(3, Regex("<w:tr>").findAll(doc).count())
        assertEquals(6, Regex("<w:tc>").findAll(doc).count())
        assertTrue(doc.contains("Ş &amp; b"))
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(doc.toByteArray(Charsets.UTF_8)))
    }
}
