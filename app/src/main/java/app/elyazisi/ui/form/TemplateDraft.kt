package app.elyazisi.ui.form

import app.elyazisi.form.FieldType
import app.elyazisi.form.FormField
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.ItemGroup
import app.elyazisi.form.toVarName

/** An editable template row; numbers are kept as typed. [orig] is the name before editing (null = new). */
data class DraftField(
    val orig: String?, val name: String, val label: String, val type: FieldType,
    val min: String = "", val max: String = "", val options: String = "",
)

data class DraftGroup(val orig: ItemGroup?, val prefix: String, val from: String, val to: String, val min: String, val max: String)

const val MAX_GROUP = 500

/** Why "Onayla" is off; the first one found is shown. */
enum class DraftProblem { EMPTY, NAME, NUMBERS, NO_OPTIONS, GROUP_TOO_BIG }

/** [origNames]: every field name of the template being edited, to tell which ones were deleted. */
data class TemplateDraft(val fields: List<DraftField>, val groups: List<DraftGroup>, val origNames: Set<String> = emptySet()) {
    private fun int(s: String) = s.trim().toIntOrNull()
    private fun optInt(s: String) = s.isBlank() || int(s) != null
    private fun opts(f: DraftField) = f.options.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    private fun ranged(t: FieldType) = t == FieldType.LIKERT || t == FieldType.NUMBER

    private fun groupNames(g: DraftGroup): List<String> {
        val a = int(g.from) ?: return emptyList()
        val b = int(g.to) ?: return emptyList()
        if (a > b || b.toLong() - a + 1 > MAX_GROUP) return emptyList()
        return (a..b).map { toVarName(g.prefix) + it }
    }

    private val names: List<String> = groups.flatMap(::groupNames) + fields.map { toVarName(it.name) }
    private val dupes = names.groupingBy { it }.eachCount().filterValues { it > 1 }.keys

    fun fieldProblem(f: DraftField): DraftProblem? {
        if (f.name.isBlank() || toVarName(f.name) in dupes) return DraftProblem.NAME
        val a = int(f.min); val b = int(f.max)
        return when (f.type) {
            FieldType.CHOICE -> DraftProblem.NO_OPTIONS.takeIf { opts(f).isEmpty() }
            FieldType.TEXT -> null
            // An item needs its scale: its cells are filled from a picker of min..max.
            FieldType.LIKERT -> DraftProblem.NUMBERS.takeUnless { a != null && b != null && a <= b }
            FieldType.NUMBER -> DraftProblem.NUMBERS.takeUnless { optInt(f.min) && optInt(f.max) && (a == null || b == null || a <= b) }
        }
    }

    fun groupProblem(g: DraftGroup): DraftProblem? {
        val lo = int(g.min); val hi = int(g.max); val a = int(g.from); val b = int(g.to)
        return when {
            g.prefix.isBlank() -> DraftProblem.NAME
            lo == null || hi == null || a == null || b == null || lo > hi || a > b -> DraftProblem.NUMBERS
            b.toLong() - a + 1 > MAX_GROUP -> DraftProblem.GROUP_TOO_BIG
            groupNames(g).any { it in dupes } -> DraftProblem.NAME
            else -> null
        }
    }

    val problem: DraftProblem?
        get() = if (fields.isEmpty() && groups.isEmpty()) DraftProblem.EMPTY
        else fields.firstNotNullOfOrNull(::fieldProblem) ?: groups.firstNotNullOfOrNull(::groupProblem)

    val valid get() = problem == null

    /** Original names no row carries on: their old values must not reach a field added again under that name. */
    fun dropped(): Set<String> {
        val kept = fields.mapNotNullTo(mutableSetOf()) { it.orig }
        for (g in groups) {
            val o = g.orig ?: continue
            val a = int(g.from) ?: continue
            val b = int(g.to) ?: continue
            for (n in maxOf(a, o.from)..minOf(b, o.to)) kept += o.prefix + n
        }
        return origNames - kept
    }

    fun toTemplate() = FormTemplate(
        fields.map { f ->
            FormField(
                f.name.trim(), f.label.trim(), f.type,
                if (ranged(f.type)) int(f.min) else null, if (ranged(f.type)) int(f.max) else null,
                if (f.type == FieldType.CHOICE) opts(f) else emptyList(),
            )
        },
        groups.map { g ->
            val a = int(g.from)!!; val b = int(g.to)!!
            // Item texts follow their item numbers, not their positions.
            val labels = g.orig?.let { o -> (a..b).map { o.labels.getOrElse(it - o.from) { "" } } }.orEmpty()
            ItemGroup(g.prefix.trim(), a, b, int(g.min)!!, int(g.max)!!, labels.takeIf { l -> l.any { it.isNotEmpty() } }.orEmpty())
        },
    )

    /** Old name -> new name, so saved values move with a renamed field or group. */
    fun renames(): Map<String, String> {
        val m = mutableMapOf<String, String>()
        for (f in fields) if (f.orig != null && f.orig != f.name.trim()) m[f.orig] = f.name.trim()
        for (g in groups) {
            val o = g.orig ?: continue
            val p = toVarName(g.prefix)
            if (p != o.prefix) for (n in o.from..o.to) m[o.prefix + n] = p + n
        }
        return m
    }

    companion object {
        fun of(t: FormTemplate?) = TemplateDraft(
            t?.fields.orEmpty().map { f ->
                DraftField(f.name, f.name, f.label, f.type, f.min?.toString().orEmpty(), f.max?.toString().orEmpty(), f.options.joinToString("\n"))
            },
            t?.groups.orEmpty().map { g -> DraftGroup(g, g.prefix, "${g.from}", "${g.to}", "${g.min}", "${g.max}") },
            t?.allFields().orEmpty().map { it.name }.toSet(),
        )
    }
}
