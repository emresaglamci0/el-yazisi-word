package app.elyazisi.read

import app.elyazisi.form.FormTemplate
import app.elyazisi.form.RawCell

interface FormReaderApi {
    suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate
    suspend fun readForm(pages: List<ByteArray>, template: FormTemplate): List<RawCell>
}
