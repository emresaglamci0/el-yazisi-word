package app.elyazisi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.ui.theme.LocalPalette
import app.elyazisi.work.Page
import app.elyazisi.work.PageStatus
import app.elyazisi.work.Project
import app.elyazisi.work.canExtend
import app.elyazisi.work.daysLeft
import app.elyazisi.work.expiresWithinDay

enum class ExportKind { WORD, PDF, SHARE, EXCEL, CSV }

@Composable
fun ProjectScreen(state: UiState, vm: AppViewModel, snackbar: SnackbarHostState, onAddPages: () -> Unit, onExport: (ExportKind) -> Unit) {
    val p = state.open ?: return
    val now = System.currentTimeMillis()
    val busy = state.readingProjectId == p.id
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deletingPage by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar(p.name, onBack = vm::closeProject, Modifier.clickable(onClickLabel = stringResource(R.string.yeniden_adlandir)) { renaming = true }) {
            var menu by remember { mutableStateOf(false) }
            Box {
                GlyphButton(GLYPH_MENU, R.string.menu, { menu = true })
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.yeniden_adlandir)) }, { menu = false; renaming = true })
                    DropdownMenuItem({ Text(stringResource(R.string.saklamaya_devam)) }, { menu = false; vm.extend() }, enabled = p.canExtend(now))
                    DropdownMenuItem({ Text(stringResource(R.string.projeyi_sil)) }, { menu = false; confirmDelete = true })
                }
            }
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(p.pages, key = { _, pg -> pg.id }) { i, page ->
                    PageRow(p, page, i, busy, vm, onDelete = { deletingPage = page.id })
                }
                item {
                    OutlinedButton(onAddPages, Modifier.fillMaxWidth().height(48.dp), enabled = !busy, shape = cardShape()) {
                        Text(stringResource(R.string.sayfa_ekle))
                    }
                }
            }
            // Above the main action, never over it.
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        MainAction(state, p, busy, vm, onExport)
        RetentionRow(p, now, vm)
    }

    if (renaming) RenameDialog(p.name, onDone = { vm.rename(it); renaming = false }, onDismiss = { renaming = false })
    if (confirmDelete) ConfirmDialog(R.string.proje_sil_onay, R.string.sil, { vm.deleteProject(p.id) }, { confirmDelete = false })
    deletingPage?.let { id -> ConfirmDialog(R.string.sayfa_sil_onay, R.string.sil, { vm.deletePage(id) }, { deletingPage = null }) }
}

@Composable
private fun PageRow(p: Project, page: Page, i: Int, busy: Boolean, vm: AppViewModel, onDelete: () -> Unit) {
    Surface(
        onClick = { vm.editPage(page.id) }, shape = cardShape(), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(LocalPalette.current.border)),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PageImage(page, { vm.imageBytes(p.id, it) }, Modifier.size(56.dp, 72.dp).clip(RoundedCornerShape(4.dp)), edge = 200)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.page_number, i + 1), style = MaterialTheme.typography.titleSmall)
                val (status, color) = when (page.status) {
                    PageStatus.DONE -> R.string.status_done to MaterialTheme.colorScheme.primary
                    PageStatus.FAILED -> R.string.status_failed to MaterialTheme.colorScheme.error
                    PageStatus.PENDING -> R.string.status_pending to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(stringResource(status), style = MaterialTheme.typography.bodySmall, color = color)
            }
            GlyphButton(GLYPH_UP, R.string.btn_up, { vm.movePage(i, i - 1) }, enabled = !busy && i > 0)
            GlyphButton(GLYPH_DOWN, R.string.btn_down, { vm.movePage(i, i + 1) }, enabled = !busy && i < p.pages.lastIndex)
            GlyphButton(GLYPH_DELETE, R.string.sil, onDelete, enabled = !busy)
        }
    }
}

/** Reading comes first while pages are unread; export is offered as soon as any page has text, and leads once all are read. */
@Composable
private fun MainAction(state: UiState, p: Project, busy: Boolean, vm: AppViewModel, onExport: (ExportKind) -> Unit) {
    val unread = p.pages.any { it.status != PageStatus.DONE }
    val exportable = p.pages.any { it.status == PageStatus.DONE || it.text.isNotBlank() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            busy -> {
                val (i, n) = state.progress ?: (0 to 0)
                Text(stringResource(R.string.okunuyor, i, n), style = MaterialTheme.typography.bodyMedium)
                if (state.waiting) Text(stringResource(R.string.kisa_bekleme), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            p.id in state.queued -> Text(stringResource(R.string.sirada), style = MaterialTheme.typography.bodyMedium)
            unread -> PrimaryButton(stringResource(R.string.oku), vm::readAll)
        }
        if (exportable) ExportRow(primary = !unread, enabled = !busy, onExport)
    }
}

@Composable
private fun ExportRow(primary: Boolean, enabled: Boolean, onExport: (ExportKind) -> Unit) {
    val h = if (primary) 56.dp else 48.dp
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (primary) PrimaryButton(stringResource(R.string.word), { onExport(ExportKind.WORD) }, Modifier.weight(1f), enabled)
        else OutlinedButton({ onExport(ExportKind.WORD) }, Modifier.weight(1f).height(h), enabled, shape = cardShape()) { Text(stringResource(R.string.word)) }
        OutlinedButton({ onExport(ExportKind.PDF) }, Modifier.weight(1f).height(h), enabled, shape = cardShape()) { Text(stringResource(R.string.pdf)) }
        OutlinedButton({ onExport(ExportKind.SHARE) }, Modifier.weight(1f).height(h), enabled, shape = cardShape()) { Text(stringResource(R.string.paylas)) }
    }
}

@Composable
internal fun RetentionRow(p: Project, now: Long, vm: AppViewModel) {
    val can = p.canExtend(now)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // Yellow text is unreadable on paper, so the last-day warning uses the badge.
            if (p.expiresWithinDay(now)) DayBadge(p, now)
            else Text(stringResource(R.string.kalan_sure, p.daysLeft(now)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!can) Text(stringResource(R.string.en_fazla_30), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(vm::extend, enabled = can) { Text(stringResource(R.string.saklamaya_devam)) }
    }
}

@Composable
internal fun RenameDialog(current: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.yeniden_adlandir)) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true) },
        confirmButton = { TextButton({ onDone(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.tamam)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.iptal)) } },
    )
}
