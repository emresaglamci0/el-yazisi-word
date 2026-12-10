package app.elyazisi.export

import java.io.OutputStream

/** Excel-TR friendly CSV: UTF-8 BOM, ';' separator, CRLF, quoting for ; " and line breaks. */
object CsvWriter {
    private fun q(s: String?): String = when {
        s == null -> ""
        s.any { it == ';' || it == '"' || it == '\n' || it == '\r' } -> "\"" + s.replace("\"", "\"\"") + "\""
        else -> s
    }

    fun write(rows: List<List<String?>>, out: OutputStream) {
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        for (r in rows) out.write((r.joinToString(";") { q(it) } + "\r\n").toByteArray(Charsets.UTF_8))
        out.flush()
    }
}
