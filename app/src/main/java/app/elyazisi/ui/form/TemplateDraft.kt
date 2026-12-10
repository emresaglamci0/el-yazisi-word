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

private const val MAX_GROUP = 500

data class TemplateDraft(val fields: List<DraftField>, val groups: List<DraftGroup>) {
    private fun int(s: String) = s.trim().toIntOrNull()
    private fun optInt(s: String) = s.isBlank() || int(s) != null
    private fun opts(f: DraftField) = f.options.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    private fun ranged(t: FieldType) = t == FieldType.LIKERT || t == FieldType.NUMBER

    private fun groupNames(g: DraftGroup): List<String> {
        val a = int(g.from) ?: return emptyList()
        val b = int(g.to) ?: return emptyList()
        if (a > b || b.toLong() - a + 1 > MAX_GROUP) return emptyList()
        return (a..b).map { toVarName(g.prefix) + it }
    }

    private val names: List<String> = groups.flatMap(::groupNames) + fields.map { toVarName(it.name) }
    private val dupes = names.groupingBy { it }.eachCount().filterValues { it > 1 }.keys

    fun fieldOk(f: DraftField): Boolean {
        if (f.name.isBlank() || toVarName(f.name) in dupes) return false
        val a = int(f.min); val b = int(f.max)
        return when (f.type) {
            FieldType.CHOICE -> opts(f).isNotEmpty()
            FieldType.TEXT -> true
            else -> optInt(f.min) && optInt(f.max) && (a == null || b == null || a <= b)
        }
    }

    fun groupOk(g: DraftGroup): Boolean {
        val a = int(g.min); val b = int(g.max)
        val items = groupNames(g)
        return g.prefix.isNotBlank() && a != null && b != null && a <= b && items.isNotEmpty() && items.none { it in dupes }
    }

    val valid get() = (fields.isNotEmpty() || groups.isNotEmpty()) && fields.all(::fieldOk) && groups.all(::groupOk)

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
                DraftField(f.name, f.name, f.label, f.type, f.min?.toString().orEmpty(), f.max?.toString().orEmpty(), f.options.joinToString(", "))
            },
            t?.groups.orEmpty().map { g -> DraftGroup(g, g.prefix, "${g.from}", "${g.to}", "${g.min}", "${g.max}") },
        )
    }
}
