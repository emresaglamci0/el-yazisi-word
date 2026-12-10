package app.elyazisi.ui.form

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.form.Cell
import app.elyazisi.form.CellStatus
import app.elyazisi.form.FormField
import app.elyazisi.form.suspicious
import app.elyazisi.ui.AppViewModel
import app.elyazisi.ui.ConfirmDialog
import app.elyazisi.ui.GLYPH_MENU
import app.elyazisi.ui.GlyphButton
import app.elyazisi.ui.PrimaryButton
import app.elyazisi.ui.Screen
import app.elyazisi.ui.TopBar
import app.elyazisi.ui.UiState
import app.elyazisi.ui.cardShape
import app.elyazisi.ui.theme.LocalPalette

/** One participant: its page photos over its field grid; tap a cell to correct it, then approve and go on. */
@Composable
fun ParticipantScreen(state: UiState, vm: AppViewModel, snackbar: SnackbarHostState) {
    val p = state.open ?: return
    val form = p.form ?: return
    val fields = form.template?.allFields() ?: return
    val list = form.participants
    val i = list.indexOfFirst { it.id == state.editingParticipantId }
    val part = list.getOrNull(i) ?: return
    var editing by remember { mutableStateOf<FormField?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TopBar(part.id, onBack = { vm.show(Screen.FORM_REVIEW) }) {
            var menu by remember { mutableStateOf(false) }
            Box {
                GlyphButton(GLYPH_MENU, R.string.menu, { menu = true })
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.katilimciyi_sil)) }, { menu = false; confirmDelete = true })
                }
            }
        }
        if (part.incompletePages) Text(stringResource(R.string.eksik_sayfa), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(part.pageIds.mapNotNull { id -> p.pages.find { it.id == id } }, key = { it.id }) { page ->
                    ZoomablePage(page, { vm.imageBytes(p.id, it) }, Modifier.fillMaxWidth().aspectRatio(0.72f))
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        LazyVerticalGrid(
            GridCells.Adaptive(84.dp), Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(fields, key = { it.name }) { f -> FieldCell(f, part.cells[f.name]) { editing = f } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton({ vm.openParticipant(list[i - 1].id) }, Modifier.height(56.dp), enabled = i > 0, shape = cardShape()) {
                Text(stringResource(R.string.onceki))
            }
            PrimaryButton(stringResource(R.string.bu_form_dogru), {
                vm.approve(part.id)
                list.getOrNull(i + 1)?.let { vm.openParticipant(it.id) } ?: vm.show(Screen.FORM_REVIEW)
            }, Modifier.weight(1f), enabled = part.read)
        }
    }

    editing?.let { f -> CellDialog(f, part.cells[f.name], { vm.setCell(part.id, f.name, it) }, { editing = null }) }
    if (confirmDelete) ConfirmDialog(R.string.katilimci_sil_onay, R.string.sil, { vm.deleteParticipant(part.id) }, { confirmDelete = false })
}

/** Suspicious cells in the accent color, blank ones grey. */
@Composable
private fun FieldCell(f: FormField, c: Cell?, onClick: () -> Unit) {
    val accent = Color(LocalPalette.current.accent)
    val blank = c?.status == CellStatus.BOS || (c?.status == CellStatus.KULLANICI && c.value == null)
    val bg = when {
        c?.status?.suspicious == true -> accent.copy(alpha = 0.45f)
        blank -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    Surface(onClick = onClick, shape = cardShape(), color = bg, border = BorderStroke(1.dp, Color(LocalPalette.current.border))) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(f.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(cellText(c) { a, b -> stringResource(R.string.coklu_isaret, a, b) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
