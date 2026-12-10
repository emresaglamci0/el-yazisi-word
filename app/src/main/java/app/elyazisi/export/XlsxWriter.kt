package app.elyazisi.export

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Minimal .xlsx writer (no styles): Int/Long numeric, String inline text, null empty. */
object XlsxWriter {
    private const val DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private const val NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG = "http://schemas.openxmlformats.org/package/2006/relationships"

    private fun col(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) { sb.append('A' + (n - 1) % 26); n = (n - 1) / 26 }
        return sb.reverse().toString()
    }

    // Excel forbids : \ / ? * [ ] in sheet names and limits them to 31 chars.
    private fun sheetName(s: String) = s.replace(Regex("[:\\\\/?*\\[\\]]"), "_").take(31)

    private fun sheetXml(rows: List<List<Any?>>): String {
        val sb = StringBuilder(DECL + "<worksheet xmlns=\"$NS\"><sheetData>")
        rows.forEachIndexed { r, row ->
            sb.append("<row r=\"${r + 1}\">")
            row.forEachIndexed { c, v ->
                val ref = col(c) + (r + 1)
                when (v) {
                    null -> {}
                    is Int, is Long -> sb.append("<c r=\"$ref\"><v>$v</v></c>")
                    else -> sb.append("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(DocxWriter.esc(v.toString())).append("</t></is></c>")
                }
            }
            sb.append("</row>")
        }
        return sb.append("</sheetData></worksheet>").toString()
    }

    fun write(sheets: List<Pair<String, List<List<Any?>>>>, out: OutputStream) {
        val n = sheets.size
        val ct = DECL + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
            (1..n).joinToString("") { "<Override PartName=\"/xl/worksheets/sheet$it.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" } +
            "</Types>"
        val rels = DECL + "<Relationships xmlns=\"$PKG\"><Relationship Id=\"rId1\" Type=\"$R/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"
        val wb = DECL + "<workbook xmlns=\"$NS\" xmlns:r=\"$R\"><sheets>" +
            sheets.mapIndexed { i, s -> "<sheet name=\"${DocxWriter.esc(sheetName(s.first))}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") +
            "</sheets></workbook>"
        val wbRels = DECL + "<Relationships xmlns=\"$PKG\">" +
            (1..n).joinToString("") { "<Relationship Id=\"rId$it\" Type=\"$R/worksheet\" Target=\"worksheets/sheet$it.xml\"/>" } + "</Relationships>"

        val zip = ZipOutputStream(out)
        val parts = listOf("[Content_Types].xml" to ct, "_rels/.rels" to rels, "xl/workbook.xml" to wb, "xl/_rels/workbook.xml.rels" to wbRels) +
            sheets.mapIndexed { i, s -> "xl/worksheets/sheet${i + 1}.xml" to sheetXml(s.second) }
        for ((name, text) in parts) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        zip.finish() // caller owns the stream
    }
}
