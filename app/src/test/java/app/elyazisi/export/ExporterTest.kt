package app.elyazisi.export

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ExporterTest {
    @Test fun fileNameFormat() {
        assertEquals("elyazisi-20261208-1805.docx", Exporter.fileName(LocalDateTime.of(2026, 12, 8, 18, 5), "docx"))
        assertEquals("elyazisi-veri-20261208-1805.xlsx", Exporter.fileName(LocalDateTime.of(2026, 12, 8, 18, 5), "xlsx", "elyazisi-veri"))
    }

    @Test fun freeNameAppendsCounter() {
        assertEquals("a.docx", Exporter.freeName("a.docx") { false })
        assertEquals("a (2).docx", Exporter.freeName("a.docx") { it == "a.docx" || it == "a (1).docx" })
        assertEquals("a (1).pdf", Exporter.freeName("a.pdf") { it == "a.pdf" })
    }
}
