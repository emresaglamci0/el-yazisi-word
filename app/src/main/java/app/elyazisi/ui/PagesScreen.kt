package app.elyazisi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.work.PageStatus

@Composable
fun PagesScreen(state: UiState, vm: AppViewModel, onScan: () -> Unit) {
    val busy = state.progress != null
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onScan, enabled = !busy) { Text(stringResource(R.string.btn_scan)) }
            Button(vm::readAll, enabled = !busy && state.pages.isNotEmpty()) { Text(stringResource(R.string.btn_read)) }
            NewDocumentButton(enabled = !busy, onConfirm = vm::newDocument)
        }
        state.progress?.let { (i, n) ->
            Text(stringResource(R.string.progress, i, n))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        state.message?.let { Text(stringResource(it.res), color = MaterialTheme.colorScheme.error) }
        if (state.pages.isEmpty()) Text(stringResource(R.string.empty_pages))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(state.pages, key = { _, p -> p.id }) { i, page ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Thumbnail(page, vm::imageBytes)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.page_number, i + 1))
                        when (page.status) {
                            PageStatus.DONE -> Text(stringResource(R.string.status_done))
                            PageStatus.FAILED -> Text(stringResource(R.string.status_failed), color = MaterialTheme.colorScheme.error)
                            PageStatus.PENDING -> {}
                        }
                    }
                    Column {
                        TextButton({ vm.move(i, i - 1) }, enabled = !busy && i > 0) { Text(stringResource(R.string.btn_up)) }
                        TextButton({ vm.move(i, i + 1) }, enabled = !busy && i < state.pages.lastIndex) { Text(stringResource(R.string.btn_down)) }
                        TextButton({ vm.delete(page.id) }, enabled = !busy) { Text(stringResource(R.string.btn_delete)) }
                    }
                }
            }
        }
    }
}

@Composable
fun NewDocumentButton(enabled: Boolean, onConfirm: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    OutlinedButton({ asking = true }, enabled = enabled) { Text(stringResource(R.string.btn_new_doc)) }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        text = { Text(stringResource(R.string.new_doc_confirm)) },
        confirmButton = { TextButton({ asking = false; onConfirm() }) { Text(stringResource(R.string.btn_yes)) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.btn_cancel)) } },
    )
}
