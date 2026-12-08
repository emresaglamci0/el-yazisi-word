package app.elyazisi.export

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ExporterTest {
    @Test fun fileNameFormat() {
        assertEquals("elyazisi-20261208-1805.docx", Exporter.fileName(LocalDateTime.of(2026, 12, 8, 18, 5), "docx"))
    }
}
