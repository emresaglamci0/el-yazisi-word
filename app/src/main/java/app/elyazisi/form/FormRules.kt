package app.elyazisi.form

import java.util.Locale

private val TR = Locale("tr")
private val INT = Regex("^-?[0-9]+$")

fun splitIntoParticipants(pageIds: List<String>, pagesPerForm: Int, startNumber: Int): List<Participant> =
    pageIds.also { require(pagesPerForm >= 1) { "pagesPerForm en az 1 olmali: $pagesPerForm" } }
        .chunked(pagesPerForm).mapIndexed { i, ids ->
        Participant("K%03d".format(Locale.ROOT, startNumber + i), ids, incompletePages = ids.size < pagesPerForm)
    }

private fun asInt(s: String): Int? = s.trim().takeIf { INT.matches(it) }?.toIntOrNull()

private fun matchOption(f: FormField, v: String): String? {
    val k = v.trim().lowercase(TR)
    if (k.isEmpty()) return null
    return f.options.firstOrNull { it.isNotBlank() && it.trim().lowercase(TR) == k }
}

/** Değeri türe göre denetler; geçersizse OKUNAMADI. */
private fun check(f: FormField, value: String?): Cell {
    val bad = Cell(null, CellStatus.OKUNAMADI)
    if (value == null) return bad
    return when (f.type) {
        FieldType.LIKERT -> {
            val n = asInt(value) ?: return bad
            if ((f.min != null && n < f.min) || (f.max != null && n > f.max)) bad else Cell(n.toString(), CellStatus.OK)
        }
        FieldType.NUMBER -> {
            val n = asInt(value) ?: return bad
            val out = (f.min != null && n < f.min) || (f.max != null && n > f.max)
            Cell(n.toString(), if (out) CellStatus.SUPHELI else CellStatus.OK)
        }
        FieldType.CHOICE -> matchOption(f, value)?.let { Cell(it, CellStatus.OK) } ?: bad
        FieldType.TEXT -> {
            val t = value.replace(Regex("[\\s ]+"), " ").trim()
            if (t.isEmpty()) Cell(null, CellStatus.BOS) else Cell(t, CellStatus.OK)
        }
    }
}

fun validate(template: FormTemplate, raw: List<RawCell>): Map<String, Cell> {
    val byName = raw.groupBy { it.name }.mapValues { (_, l) -> l.singleOrNull() ?: l.distinct().singleOrNull() }
    return template.allFields().associate { f ->
        val r = byName[f.name] // null: missing, or the same name returned with conflicting values
        f.name to when {
            r == null -> Cell(null, CellStatus.OKUNAMADI)
            r.status == "bos" -> Cell(null, CellStatus.BOS)
            r.status == "coklu" -> Cell(null, CellStatus.COKLU, r.values)
            r.status == "ok" -> check(f, r.value)
            else -> Cell(null, CellStatus.OKUNAMADI)
        }
    }
}

fun revalidate(template: FormTemplate, cells: Map<String, Cell>): Map<String, Cell> =
    template.allFields().associate { f ->
        val c = cells[f.name]
        f.name to when {
            c == null -> Cell()
            c.status == CellStatus.OK || c.status == CellStatus.KULLANICI || c.status == CellStatus.SUPHELI -> {
                val r = check(f, c.value)
                when {
                    // kullanici bos birakti: oldugu gibi kalir
                    c.status == CellStatus.KULLANICI && c.value == null -> c
                    // sablon degisikligi degeri asla silmez: gecersiz kalan deger supheli olur
                    r.status == CellStatus.OKUNAMADI ->
                        if (c.value != null) c.copy(status = CellStatus.SUPHELI) else Cell(null, CellStatus.OKUNAMADI)
                    c.status == CellStatus.KULLANICI && r.status == CellStatus.OK -> c.copy(value = r.value)
                    else -> r
                }
            }
            else -> c
        }
    }

fun exportValue(field: FormField, cell: Cell?): String? {
    if (cell == null || cell.status !in setOf(CellStatus.OK, CellStatus.KULLANICI, CellStatus.SUPHELI)) return null
    val v = cell.value ?: return null
    // supheli deger yalniz sayi alaninda yazilir (aralik disi sayi); digerlerinde bos
    if (cell.status == CellStatus.SUPHELI && field.type != FieldType.NUMBER) return null
    return if (field.type == FieldType.CHOICE) (field.options.indexOf(v) + 1).takeIf { it > 0 }?.toString() else v
}

fun duplicatePaperNumbers(participants: List<Participant>, fieldName: String = "kagit_no"): Set<String> =
    participants.mapNotNull { it.cells[fieldName]?.value?.takeIf { v -> v.isNotBlank() } }
        .groupingBy { it }.eachCount().filterValues { it > 1 }.keys
