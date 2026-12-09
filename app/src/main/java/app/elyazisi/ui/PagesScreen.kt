package app.elyazisi.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.work.PageStatus

// Temporary v1 layout for PROJECTS and PROJECT until Task 4: with no open project the list is empty and scanning starts a new one.
@Composable
fun PagesScreen(state: UiState, vm: AppViewModel, onScan: () -> Unit) {
    val open = state.open
    val pages = open?.pages.orEmpty()
    val busy = open != null && state.readingProjectId == open.id
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onScan, enabled = !busy) { Text(stringResource(R.string.btn_scan)) }
            Button(vm::readAll, enabled = !busy && pages.isNotEmpty()) { Text(stringResource(R.string.btn_read)) }
            if (open != null) TextButton(vm::closeProject) { Text(stringResource(R.string.btn_back)) }
        }
        state.progress?.takeIf { busy }?.let { (i, n) ->
            Text(stringResource(R.string.progress, i, n))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        state.message?.let { Text(stringResource(it.res, state.addedCount), color = MaterialTheme.colorScheme.error) }
        if (pages.isEmpty()) Text(stringResource(R.string.empty_pages))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(pages, key = { _, p -> p.id }) { i, page ->
                Row(Modifier.clickable { vm.editPage(page.id) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Thumbnail(page) { vm.imageBytes(open!!.id, it) }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.page_number, i + 1))
                        when (page.status) {
                            PageStatus.DONE -> Text(stringResource(R.string.status_done))
                            PageStatus.FAILED -> Text(stringResource(R.string.status_failed), color = MaterialTheme.colorScheme.error)
                            PageStatus.PENDING -> {}
                        }
                    }
                    Column {
                        TextButton({ vm.movePage(i, i - 1) }, enabled = !busy && i > 0) { Text(stringResource(R.string.btn_up)) }
                        TextButton({ vm.movePage(i, i + 1) }, enabled = !busy && i < pages.lastIndex) { Text(stringResource(R.string.btn_down)) }
                        TextButton({ vm.deletePage(page.id) }, enabled = !busy) { Text(stringResource(R.string.btn_delete)) }
                    }
                }
            }
        }
    }
}
