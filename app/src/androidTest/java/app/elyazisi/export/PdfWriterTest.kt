package app.elyazisi.export

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfWriterTest {
    @Test fun longTextSpansMultiplePdfPages() {
        val text = (1..200).joinToString("\n") { "satir $it" }
        assertTrue(PdfWriter.write(listOf(text), ByteArrayOutputStream()) >= 2)
    }

    @Test fun eachPaperPageStartsNewPdfPage() {
        assertEquals(2, PdfWriter.write(listOf("a", "b"), ByteArrayOutputStream()))
    }

    @Test fun emptyTextStillOnePage() {
        assertEquals(1, PdfWriter.write(listOf(""), ByteArrayOutputStream()))
    }
}
