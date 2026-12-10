package app.elyazisi.ui.form

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import app.elyazisi.form.FormData
import app.elyazisi.form.Participant
import app.elyazisi.form.duplicatePaperNumbers
import app.elyazisi.form.suspicious
import app.elyazisi.ui.AppViewModel
import app.elyazisi.ui.ConfirmDialog
import app.elyazisi.ui.ExportKind
import app.elyazisi.ui.GLYPH_MENU
import app.elyazisi.ui.GlyphButton
import app.elyazisi.ui.PageImage
import app.elyazisi.ui.PrimaryButton
import app.elyazisi.ui.RenameDialog
import app.elyazisi.ui.RetentionRow
import app.elyazisi.ui.Screen
import app.elyazisi.ui.TopBar
import app.elyazisi.ui.UiState
import app.elyazisi.ui.cardShape
import app.elyazisi.ui.missing
import app.elyazisi.ui.theme.LocalPalette
import app.elyazisi.work.Project
import app.elyazisi.work.canExtend

private fun Participant.bad() = cells.values.count { it.status.suspicious }

/** Participants to check (suspicious first, approved last), reading progress, and the table exports. */
@Composable
fun FormReviewScreen(state: UiState, vm: AppViewModel, snackbar: SnackbarHostState, onAddForms: () -> Unit, onExport: (ExportKind) -> Unit) {
    val p = state.open ?: return
    val form = p.form ?: return
    val now = System.currentTimeMillis()
    val busy = state.readingProjectId == p.id
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var warnExport by remember { mutableStateOf<ExportKind?>(null) }
    val ordered = form.participants.sortedBy { when { it.bad() > 0 -> 0; !it.approved -> 1; else -> 2 } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar(p.name, onBack = vm::closeProject, Modifier.clickable(onClickLabel = stringResource(R.string.yeniden_adlandir)) { renaming = true }) {
            var menu by remember { mutableStateOf(false) }
            Box {
                GlyphButton(GLYPH_MENU, R.string.menu, { menu = true })
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.formu_duzenle)) }, { menu = false; vm.show(Screen.TEMPLATE) }, enabled = !busy)
                    DropdownMenuItem({ Text(stringResource(R.string.yeniden_adlandir)) }, { menu = false; renaming = true })
                    DropdownMenuItem({ Text(stringResource(R.string.saklamaya_devam)) }, { menu = false; vm.extend() }, enabled = p.canExtend(now))
                    DropdownMenuItem({ Text(stringResource(R.string.projeyi_sil)) }, { menu = false; confirmDelete = true })
                }
            }
        }
        val bad = form.participants.map { it.bad() }
        Text(stringResource(R.string.n_supheli, bad.count { it > 0 }, bad.sum()), style = MaterialTheme.typography.titleSmall)
        if (duplicatePaperNumbers(form.participants).isNotEmpty())
            Text(stringResource(R.string.ayni_kagit_no), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ordered, key = { it.id }) { part -> ParticipantRow(p, part, vm) }
                item {
                    OutlinedButton(onAddForms, Modifier.fillMaxWidth().height(48.dp), enabled = !busy, shape = cardShape()) {
                        Text(stringResource(R.string.form_ekle))
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        MainAction(state, p, form, busy, vm) { kind ->
            if (form.missing().isNotEmpty() || form.participants.any { !it.approved || it.bad() > 0 }) warnExport = kind else onExport(kind)
        }
        RetentionRow(p, now, vm)
    }

    if (renaming) RenameDialog(p.name, onDone = { vm.rename(it); renaming = false }, onDismiss = { renaming = false })
    if (confirmDelete) ConfirmDialog(R.string.proje_sil_onay, R.string.sil, { vm.deleteProject(p.id) }, { confirmDelete = false })
    warnExport?.let { k -> ConfirmDialog(R.string.aktarma_uyarisi, R.string.yine_de_aktar, { onExport(k) }, { warnExport = null }) }
}

@Composable
private fun ParticipantRow(p: Project, part: Participant, vm: AppViewModel) {
    val bad = part.bad()
    Surface(
        onClick = { vm.openParticipant(part.id) }, shape = cardShape(), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(LocalPalette.current.border)),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PageImage(p.pages.find { it.id == part.pageIds.firstOrNull() }, { vm.imageBytes(p.id, it) }, Modifier.size(56.dp, 72.dp).clip(RoundedCornerShape(4.dp)), edge = 200)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(part.id, style = MaterialTheme.typography.titleSmall)
                val (text, color) = when {
                    !part.read -> stringResource(R.string.status_pending) to MaterialTheme.colorScheme.onSurfaceVariant
                    bad > 0 -> stringResource(R.string.n_supheli_hucre, bad) to MaterialTheme.colorScheme.error
                    part.approved -> stringResource(R.string.onayli) to MaterialTheme.colorScheme.primary
                    else -> stringResource(R.string.bakilmadi) to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(text, style = MaterialTheme.typography.bodySmall, color = color)
                if (part.incompletePages) Text(stringResource(R.string.eksik_sayfa), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Reading first while forms are unread; exports lead once nothing is left to read. */
@Composable
private fun MainAction(state: UiState, p: Project, form: FormData, busy: Boolean, vm: AppViewModel, onExport: (ExportKind) -> Unit) {
    val missing = form.missing().isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            busy -> {
                val (i, n) = state.progress ?: (0 to 0)
                Text(stringResource(R.string.okunuyor, i, n), style = MaterialTheme.typography.bodyMedium)
                if (state.waiting) Text(stringResource(R.string.kisa_bekleme), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            p.id in state.queued -> Text(stringResource(R.string.sirada), style = MaterialTheme.typography.bodyMedium)
            missing -> PrimaryButton(
                stringResource(if (form.participants.any { !it.read }) R.string.oku else R.string.eksik_alanlari_oku), vm::readMissingFields,
            )
        }
        if (form.participants.any { it.read }) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((kind, label) in listOf(ExportKind.EXCEL to R.string.excel, ExportKind.CSV to R.string.csv, ExportKind.WORD to R.string.word, ExportKind.SHARE to R.string.paylas)) {
                val m = Modifier.weight(1f).height(if (missing) 48.dp else 56.dp)
                val text: @Composable () -> Unit = { Text(stringResource(label), maxLines = 1) }
                // Excel is the main result once everything is read.
                if (kind == ExportKind.EXCEL && !missing) Button({ onExport(kind) }, m, !busy, shape = cardShape(), contentPadding = PaddingValues(4.dp)) { text() }
                else OutlinedButton({ onExport(kind) }, m, !busy, shape = cardShape(), contentPadding = PaddingValues(4.dp)) { text() }
            }
        }
    }
}
