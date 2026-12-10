package app.elyazisi.work

import kotlinx.serialization.Serializable

enum class PageStatus { PENDING, DONE, FAILED }

@Serializable
data class Page(
    val id: String,
    val imageFile: String,
    val text: String = "",
    val status: PageStatus = PageStatus.PENDING,
)

/** Zamanlar epoch milisaniye. */
@Serializable
data class Project(
    val id: String,
    val name: String,
    val pages: List<Page> = emptyList(),
    val createdAt: Long,
    val lastModifiedAt: Long,
    val expiresAt: Long,
    val notifiedAt: Long? = null,
    val migratedFromV1: Boolean = false,
    val form: app.elyazisi.form.FormData? = null,
)
