package app.elyazisi.export

import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.OutputStream

object PdfWriter {
    private const val W = 595
    private const val H = 842
    private const val MARGIN = 50

    /** Writes each paper page on its own PDF page(s); returns the PDF page count. Does not close [out]. */
    fun write(pages: List<String>, out: OutputStream): Int {
        // PDF units are points: 14 pt like the Word default. Android ships no Times New Roman; SERIF is the closest built-in.
        val paint = TextPaint().apply { textSize = 14f; typeface = android.graphics.Typeface.SERIF; isAntiAlias = true }
        val textW = W - 2 * MARGIN
        val textH = H - 2 * MARGIN
        val doc = PdfDocument()
        var count = 0
        try {
            for (text in pages) {
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
                var start = 0
                do {
                    val top = layout.getLineTop(start)
                    var end = start + 1 // at least one line, so an oversized line cannot loop forever
                    while (end < layout.lineCount && layout.getLineBottom(end) - top <= textH) end++
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++count).create())
                    page.canvas.apply {
                        translate(MARGIN.toFloat(), (MARGIN - top).toFloat())
                        clipRect(0, top, textW, layout.getLineBottom(end - 1))
                        layout.draw(this)
                    }
                    doc.finishPage(page)
                    start = end
                } while (start < layout.lineCount)
            }
            if (count == 0) doc.finishPage(doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++count).create()))
            doc.writeTo(out)
        } finally {
            doc.close()
        }
        return count
    }
}
