package app.elyazisi.ui

import app.elyazisi.form.Cell
import app.elyazisi.form.CellStatus
import app.elyazisi.form.FormData
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.Participant
import app.elyazisi.form.revalidate
import app.elyazisi.form.splitIntoParticipants
import app.elyazisi.form.toVarName
import app.elyazisi.form.uniqueNames

/** Pure [FormData] changes; the ViewModel only saves them. */

fun FormData.addParticipants(pageIds: List<String>): FormData {
    val added = splitIntoParticipants(pageIds, pagesPerForm, nextNumber)
    return copy(participants = participants + added, nextNumber = nextNumber + added.size)
}

private fun FormData.update(id: String, f: (Participant) -> Participant) =
    copy(participants = participants.map { if (it.id == id) f(it) else it })

/** The user's value (null = left blank on purpose); a read never overwrites it. */
fun FormData.setCell(id: String, field: String, value: String?) =
    update(id) { it.copy(cells = it.cells + (field to Cell(value?.trim()?.takeIf(String::isNotEmpty), CellStatus.KULLANICI))) }

fun FormData.approve(id: String) = update(id) { it.copy(approved = true) }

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
        if (old != null && (old.status == CellStatus.KULLANICI || (keepRead && old.status != CellStatus.OKUNMADI))) old else new
    })
}

/** Locks [t] with valid, unique names (group items win over fields) and rechecks every value against it, without the API. */
fun FormData.confirmTemplate(t: FormTemplate): FormData {
    val groups = t.groups.map { it.copy(prefix = toVarName(it.prefix)) }
    val taken = groups.flatMap { g -> g.fields().map { it.name } }
    val names = uniqueNames(taken + t.fields.map { toVarName(it.name) }).drop(taken.size)
    val clean = FormTemplate(t.fields.zip(names) { f, n -> f.copy(name = n) }, groups)
    return copy(template = clean, participants = participants.map { it.copy(cells = revalidate(clean, it.cells)) })
}
