package app.elyazisi.export

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Minimal .docx writer: one paragraph per line, page break between pages. */
object DocxWriter {
    private const val DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    private val contentTypes = DECL +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" " +
        "ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "<Override PartName=\"/word/styles.xml\" " +
        "ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
        "</Types>"

    private val docRels = DECL +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"$R/styles\" Target=\"styles.xml\"/>" +
        "</Relationships>"

    // Default for the whole document (incl. empty lines and text typed later in Word): Times New Roman 14 pt.
    private val styles = DECL +
        "<w:styles xmlns:w=\"$W\"><w:docDefaults><w:rPrDefault><w:rPr>" +
        "<w:rFonts w:ascii=\"Times New Roman\" w:hAnsi=\"Times New Roman\" w:cs=\"Times New Roman\" w:eastAsia=\"Times New Roman\"/>" +
        "<w:sz w:val=\"28\"/><w:szCs w:val=\"28\"/>" +
        "</w:rPr></w:rPrDefault></w:docDefaults></w:styles>"

    private val rels = DECL +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"$R/officeDocument\" Target=\"word/document.xml\"/>" +
        "</Relationships>"

    // XML 1.0 illegal: control chars, U+FFFE/FFFF, lone surrogates (valid pairs survive).
    private val illegal = Regex(
        "[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\uFFFE\\uFFFF]" +
            "|[\\uD800-\\uDBFF](?![\\uDC00-\\uDFFF])|(?<![\\uD800-\\uDBFF])[\\uDC00-\\uDFFF]"
    )
    private val lineBreak = Regex("\r\n|\r|\n")

    internal fun esc(s: String) = illegal.replace(s, "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun write(pages: List<String>, out: OutputStream) {
        val body = StringBuilder()
        pages.forEachIndexed { i, page ->
            if (i > 0) body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
            for (line in page.split(lineBreak)) {
                if (line.isEmpty()) body.append("<w:p/>")
                else body.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(esc(line)).append("</w:t></w:r></w:p>")
            }
        }
        pack(body.toString(), out)
    }

    /** Simple bordered table, one row per list; same Times New Roman 14 defaults. */
    fun writeTable(rows: List<List<String>>, out: OutputStream) {
        val b = StringBuilder("<w:tbl><w:tblPr><w:tblBorders>")
        for (side in listOf("top", "left", "bottom", "right", "insideH", "insideV"))
            b.append("<w:$side w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>")
        b.append("</w:tblBorders></w:tblPr><w:tblGrid>")
        repeat(rows.maxOfOrNull { it.size } ?: 0) { b.append("<w:gridCol/>") }
        b.append("</w:tblGrid>")
        for (row in rows) {
            b.append("<w:tr>")
            for (c in row) b.append("<w:tc><w:p><w:r><w:t xml:space=\"preserve\">").append(esc(c)).append("</w:t></w:r></w:p></w:tc>")
            b.append("</w:tr>")
        }
        b.append("</w:tbl><w:p/>") // a body must end with a paragraph before sectPr
        pack(b.toString(), out)
    }

    private fun pack(body: String, out: OutputStream) {
        val doc = DECL + "<w:document xmlns:w=\"$W\" xmlns:r=\"$R\"><w:body>$body" +
            "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/></w:sectPr></w:body></w:document>"

        val zip = ZipOutputStream(out)
        for ((name, text) in listOf("[Content_Types].xml" to contentTypes, "_rels/.rels" to rels, "word/document.xml" to doc,
            "word/_rels/document.xml.rels" to docRels, "word/styles.xml" to styles)) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        zip.finish() // finish, not close: caller owns the stream
    }
}
