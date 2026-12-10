package app.elyazisi.export

import app.elyazisi.form.CellStatus
import app.elyazisi.form.FieldType
import app.elyazisi.form.FormData
import app.elyazisi.form.FormField
import app.elyazisi.form.exportValue
import app.elyazisi.form.suspicious

object FormExport {
    private fun range(f: FormField) =
        if (f.min != null && f.max != null) "${f.min}–${f.max}" else ""

    fun tables(form: FormData): Map<String, List<List<Any?>>> {
        val fields = form.template?.allFields().orEmpty()
        val veri = mutableListOf<List<Any?>>(listOf("katilimci") + fields.map { it.name } + "kontrol")
        val supheli = mutableListOf<List<Any?>>(listOf("katilimci", "degisken", "durum"))
        for (p in form.participants) {
            val vals = fields.map { f ->
                val v = exportValue(f, p.cells[f.name])
                if (f.type == FieldType.TEXT) v else v?.toIntOrNull()
            }
            val bad = fields.filter { p.cells[it.name]?.status?.suspicious == true }
            val unread = fields.filter { p.cells[it.name]?.status == CellStatus.OKUNMADI }
            val kontrol = when {
                p.incompletePages -> "eksik sayfa"
                !p.read || p.cells.values.any { it.status == CellStatus.OKUNMADI } -> "okunmadı"
                bad.isNotEmpty() -> "şüpheli var"
                p.approved -> "onaylı"
                else -> "bakılmadı"
            }
            veri += listOf<Any?>(p.id) + vals + kontrol
            for (f in bad) supheli += listOf(p.id, f.name, when (p.cells.getValue(f.name).status) {
                CellStatus.COKLU -> "çoklu işaret"
                CellStatus.OKUNAMADI -> "okunamadı"
                else -> if (f.type == FieldType.NUMBER) "aralık dışı" else "geçersiz"
            })
            for (f in unread) supheli += listOf(p.id, f.name, "okunmadı")
        }
        val sozluk = mutableListOf<List<Any?>>(listOf("degisken", "soru_metni", "tur", "aralik_veya_kodlar"))
        for (f in fields) sozluk += listOf(f.name, f.label, when (f.type) {
            FieldType.LIKERT -> "madde"; FieldType.NUMBER -> "sayı"; FieldType.CHOICE -> "seçenek"; FieldType.TEXT -> "metin"
        }, when (f.type) {
            FieldType.CHOICE -> f.options.withIndex().joinToString("; ") { "${it.index + 1}=${it.value}" }
            FieldType.TEXT -> ""
            else -> range(f)
        })
        return linkedMapOf("Veri" to veri, "Sözlük" to sozluk, "Şüpheliler" to supheli)
    }

    /** CSV / Word rows: the Veri table as text. */
    fun veriText(form: FormData): List<List<String?>> = tables(form).getValue("Veri").map { r -> r.map { it?.toString() } }
}
