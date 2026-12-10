package app.elyazisi.form

import kotlinx.serialization.Serializable

@Serializable
enum class FieldType { LIKERT, NUMBER, CHOICE, TEXT }

@Serializable
data class FormField(
    val name: String,
    val label: String = "",
    val type: FieldType,
    val min: Int? = null,
    val max: Int? = null,
    val options: List<String> = emptyList(),
)

@Serializable
data class ItemGroup(
    val prefix: String,
    val from: Int,
    val to: Int,
    val min: Int,
    val max: Int,
    val labels: List<String> = emptyList(),
) {
    fun fields(): List<FormField> = (from..to).mapIndexed { i, n ->
        FormField("$prefix$n", labels.getOrElse(i) { "" }, FieldType.LIKERT, min, max)
    }
}

@Serializable
data class FormTemplate(
    val fields: List<FormField> = emptyList(),
    val groups: List<ItemGroup> = emptyList(),
) {
    fun allFields(): List<FormField> = fields + groups.flatMap { it.fields() }
}

@Serializable
enum class CellStatus { OK, BOS, COKLU, OKUNAMADI, SUPHELI, KULLANICI, OKUNMADI }

val CellStatus.suspicious get() = this in setOf(CellStatus.COKLU, CellStatus.OKUNAMADI, CellStatus.SUPHELI)

@Serializable
data class Cell(
    val value: String? = null,
    val status: CellStatus = CellStatus.OKUNMADI,
    val alternatives: List<String> = emptyList(),
)

@Serializable
data class Participant(
    val id: String,
    val pageIds: List<String>,
    val cells: Map<String, Cell> = emptyMap(),
    val approved: Boolean = false,
    val read: Boolean = false,
    val incompletePages: Boolean = false,
)

@Serializable
data class FormData(
    val pagesPerForm: Int,
    val template: FormTemplate? = null,
    val participants: List<Participant> = emptyList(),
    val nextNumber: Int = 1,
    val privacyNoted: Boolean = false,
)

/** Gemini'den gelen ham hücre; status: ok|bos|coklu|okunamadi. */
@Serializable
data class RawCell(
    val name: String,
    val value: String?,
    val status: String,
    val values: List<String> = emptyList(),
)
