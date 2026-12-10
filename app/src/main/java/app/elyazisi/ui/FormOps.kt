package app.elyazisi.ui

import app.elyazisi.form.Cell
import app.elyazisi.form.CellStatus
import app.elyazisi.form.FormData
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.Participant
import app.elyazisi.form.revalidate
import app.elyazisi.form.splitIntoParticipants
import app.elyazisi.form.suspicious
import app.elyazisi.form.toVarName
import app.elyazisi.form.uniqueNames

/** Pure [FormData] changes; the ViewModel only saves them. */

fun FormData.addParticipants(pageIds: List<String>): FormData {
    val added = splitIntoParticipants(pageIds, pagesPerForm, nextNumber)
    return copy(participants = participants + added, nextNumber = nextNumber + added.size)
}

private fun FormData.update(id: String, f: (Participant) -> Participant) =
    copy(participants = participants.map { if (it.id == id) f(it) else it })

/**
 * The user's value (null = left blank on purpose); a read never overwrites it.
 * Checked like a template change: an out-of-range number keeps its value but stays SUPHELI.
 */
fun FormData.setCell(id: String, field: String, value: String?) = update(id) { p ->
    val cells = p.cells + (field to Cell(value?.trim()?.takeIf(String::isNotEmpty), CellStatus.KULLANICI))
    val checked = template?.let { revalidate(it, cells)[field] } ?: cells.getValue(field)
    p.copy(cells = cells + (field to checked))
}

/** "Bu form doğru": the user vouches for every cell, so suspicious ones become theirs (an unread mark stays blank). */
fun FormData.approve(id: String) = update(id) { p ->
    val vouched = p.cells.mapValues { (_, c) -> if (c.status.suspicious) Cell(c.value, CellStatus.KULLANICI) else c }
    // Rechecked: an invalid item/choice value or out-of-range number stays SUPHELI, never exported as valid.
    p.copy(approved = true, cells = template?.let { revalidate(it, vouched) } ?: vouched)
}

fun FormData.removeParticipant(id: String) = copy(participants = participants.filter { it.id != id })

/** Unread participants and those with fields added to the template since they were read. */
fun FormData.missing(): List<String> =
    participants.filter { p -> !p.read || p.cells.values.any { it.status == CellStatus.OKUNMADI } }.map { it.id }

/**
 * Takes a read's validated [cells]. User cells always stay; once a participant was read or approved,
 * only its not-yet-read fields are filled, so "Eksik alanları oku" never changes what was already checked.
 */
fun FormData.applyRead(id: String, cells: Map<String, Cell>) = update(id) { p ->
    val keepRead = p.read || p.approved
    p.copy(read = true, cells = cells.mapValues { (name, new) ->
        val old = p.cells[name]
        // SUPHELI with a value on an unread participant is a user value a template edit flagged.
        val user = old != null && (old.status == CellStatus.KULLANICI || (old.status == CellStatus.SUPHELI && old.value != null))
        if (user || (keepRead && old != null && old.status != CellStatus.OKUNMADI)) old!! else new
    })
}

/**
 * Locks [t] with valid, unique names (group items win over fields) and rechecks every value against it, without the API.
 * [renames] maps old names to the names in [t]; those cells move with the field.
 * [dropped] are old names whose rows were deleted: a field added again under that name starts unread.
 */
fun FormData.confirmTemplate(t: FormTemplate, renames: Map<String, String> = emptyMap(), dropped: Set<String> = emptySet()): FormData {
    val groups = t.groups.map { it.copy(prefix = toVarName(it.prefix)) }
    val taken = groups.flatMap { g -> g.fields().map { it.name } }
    val names = uniqueNames(taken + t.fields.map { toVarName(it.name) }).drop(taken.size)
    val clean = FormTemplate(t.fields.zip(names) { f, n -> f.copy(name = n) }, groups)
    val cleanOf = t.fields.map { it.name }.zip(names).toMap()
    fun target(old: String) = renames[old]?.let { cleanOf[it] ?: toVarName(it) } ?: old
    // A renamed field may take a deleted field's name: the deleted field's old value must not win.
    val targets = renames.keys.map(::target).toSet()
    return copy(template = clean, participants = participants.map { p ->
        val kept = p.cells.filterKeys { it !in dropped && (it in renames || it !in targets) }
        p.copy(cells = revalidate(clean, kept.mapKeys { target(it.key) }))
    })
}
