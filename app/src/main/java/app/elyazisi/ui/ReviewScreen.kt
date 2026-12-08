package app.elyazisi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.work.PageStatus

enum class ExportKind { WORD, PDF, SHARE }

@Composable
fun ReviewScreen(state: UiState, vm: AppViewModel, onExport: (ExportKind) -> Unit) {
    val back = { vm.show(Screen.PAGES) }
    BackHandler(onBack = back)
    val busy = state.progress != null
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(back) { Text(stringResource(R.string.btn_back)) }
            NewDocumentButton(enabled = !busy, onConfirm = vm::newDocument)
        }
        state.progress?.let { (i, n) ->
            Text(stringResource(R.string.progress, i, n))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        state.message?.let { Text(stringResource(it.res), color = MaterialTheme.colorScheme.error) }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(state.pages, key = { _, p -> p.id }) { i, page ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Thumbnail(page, vm::imageBytes)
                    Column(Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = page.text,
                            onValueChange = { vm.editText(page.id, it) },
                            label = { Text(stringResource(R.string.page_number, i + 1)) },
                            modifier = Modifier.fillMaxWidth(),
                            // A read in flight would overwrite edits to its page.
                            enabled = !busy,
                        )
                        if (page.status == PageStatus.FAILED) {
                            Button({ vm.retry(page.id) }, enabled = !busy) { Text(stringResource(R.string.btn_retry)) }
                        }
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ onExport(ExportKind.WORD) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.btn_save_word)) }
            OutlinedButton({ onExport(ExportKind.PDF) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.btn_save_pdf)) }
            OutlinedButton({ onExport(ExportKind.SHARE) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.btn_share)) }
        }
    }
}
