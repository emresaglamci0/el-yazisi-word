package app.elyazisi.export

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvWriterTest {
    private fun csv(rows: List<List<String?>>) = ByteArrayOutputStream().also { CsvWriter.write(rows, it) }.toByteArray()

    @Test fun bomAndSemicolon() {
        val b = csv(listOf(listOf("a", "b"), listOf("c", "ç")))
        assertEquals(listOf(0xEF, 0xBB, 0xBF), b.take(3).map { it.toInt() and 0xFF })
        assertEquals("a;b\r\nc;ç\r\n", b.drop(3).toByteArray().toString(Charsets.UTF_8))
    }

    @Test fun csvQuotesSpecialChars() {
        val s = csv(listOf(listOf("a;b", "\"x\"", "a\nb"))).drop(3).toByteArray().toString(Charsets.UTF_8)
        assertEquals("\"a;b\";\"\"\"x\"\"\";\"a\nb\"\r\n", s)
    }

    @Test fun nullIsEmpty() {
        val s = csv(listOf(listOf("a", null, "b"))).drop(3).toByteArray().toString(Charsets.UTF_8)
        assertEquals("a;;b\r\n", s)
    }
}
