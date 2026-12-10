package app.elyazisi.ui.form

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.form.FieldType
import app.elyazisi.ui.AppViewModel
import app.elyazisi.ui.GLYPH_DELETE
import app.elyazisi.ui.GLYPH_DROPDOWN
import app.elyazisi.ui.GlyphButton
import app.elyazisi.ui.PrimaryButton
import app.elyazisi.ui.Screen
import app.elyazisi.ui.TopBar
import app.elyazisi.ui.UiState
import app.elyazisi.ui.cardShape
import app.elyazisi.ui.theme.LocalPalette

private fun problemText(p: DraftProblem) = when (p) {
    DraftProblem.EMPTY -> R.string.sablon_bos
    DraftProblem.NAME -> R.string.sablon_ad
    DraftProblem.NUMBERS -> R.string.sablon_sayi
    DraftProblem.NO_OPTIONS -> R.string.sablon_secenek
    DraftProblem.GROUP_TOO_BIG -> R.string.sablon_buyuk_grup
}

private fun <T> List<T>.with(i: Int, v: T) = toMutableList().also { it[i] = v }
private fun <T> List<T>.without(i: Int) = filterIndexed { j, _ -> j != i }

/** The proposed (or locked) template as editable rows; "Onayla" locks it and starts reading. */
@Composable
fun TemplateScreen(state: UiState, vm: AppViewModel, snackbar: SnackbarHostState) {
    val p = state.open ?: return
    val locked = p.form?.template
    val source = state.proposal ?: locked
    var draft by remember(source) { mutableStateOf(TemplateDraft.of(source)) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar(stringResource(R.string.formu_tanidim), onBack = { if (locked != null) vm.show(Screen.FORM_REVIEW) else vm.closeProject() })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                source != null -> Editor(draft) { draft = it }
                state.proposing -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.sablon_hazirlaniyor), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                }
                else -> Text(
                    stringResource(R.string.msg_template_failed), Modifier.align(Alignment.Center).padding(24.dp),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        when {
            source != null -> {
                draft.problem?.let { Text(stringResource(problemText(it)), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                PrimaryButton(stringResource(R.string.onayla), { vm.confirmTemplate(draft.toTemplate(), draft.renames(), draft.dropped()) }, enabled = draft.valid)
            }
            !state.proposing -> PrimaryButton(stringResource(R.string.tekrar_dene), vm::retryProposal)
        }
    }
}

@Composable
private fun Editor(d: TemplateDraft, onChange: (TemplateDraft) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(stringResource(R.string.demografik_alanlar), style = MaterialTheme.typography.titleMedium) }
        itemsIndexed(d.fields) { i, f ->
            RowCard(d.fieldProblem(f) == null, onDelete = { onChange(d.copy(fields = d.fields.without(i))) }) {
                fun set(n: DraftField) = onChange(d.copy(fields = d.fields.with(i, n)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Input(f.name, R.string.alan_adi, { set(f.copy(name = it)) }, Modifier.weight(1f))
                    TypePicker(f.type) { set(f.copy(type = it)) }
                }
                Input(f.label, R.string.soru_metni, { set(f.copy(label = it)) }, Modifier.fillMaxWidth())
                when (f.type) {
                    FieldType.CHOICE -> Input(f.options, R.string.secenekler_satir, { set(f.copy(options = it)) }, Modifier.fillMaxWidth(), multiline = true)
                    FieldType.TEXT -> {}
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Input(f.min, R.string.en_az, { set(f.copy(min = it)) }, Modifier.weight(1f), number = true)
                        Input(f.max, R.string.en_cok, { set(f.copy(max = it)) }, Modifier.weight(1f), number = true)
                    }
                }
            }
        }
        item { AddButton(R.string.alan_ekle) { onChange(d.copy(fields = d.fields + DraftField(null, "", "", FieldType.NUMBER))) } }
        item { Text(stringResource(R.string.madde_gruplari), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium) }
        itemsIndexed(d.groups) { i, g ->
            RowCard(d.groupProblem(g) == null, onDelete = { onChange(d.copy(groups = d.groups.without(i))) }) {
                fun set(n: DraftGroup) = onChange(d.copy(groups = d.groups.with(i, n)))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Input(g.prefix, R.string.grup_oneki, { set(g.copy(prefix = it)) }, Modifier.weight(1f))
                    Input(g.from, R.string.ilk_madde, { set(g.copy(from = it)) }, Modifier.weight(1f), number = true)
                    Input(g.to, R.string.son_madde, { set(g.copy(to = it)) }, Modifier.weight(1f), number = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Input(g.min, R.string.en_az, { set(g.copy(min = it)) }, Modifier.weight(1f), number = true)
                    Input(g.max, R.string.en_cok, { set(g.copy(max = it)) }, Modifier.weight(1f), number = true)
                }
            }
        }
        item { AddButton(R.string.grup_ekle) { onChange(d.copy(groups = d.groups + DraftGroup(null, "", "1", "10", "1", "5"))) } }
    }
}

/** A bordered row card; a red border marks a row that blocks "Onayla". */
@Composable
private fun RowCard(ok: Boolean, onDelete: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        shape = cardShape(), color = MaterialTheme.colorScheme.surface,
        border = if (ok) BorderStroke(1.dp, Color(LocalPalette.current.border)) else BorderStroke(2.dp, MaterialTheme.colorScheme.error),
    ) {
        Row(Modifier.padding(start = 8.dp, top = 4.dp, bottom = 8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
            GlyphButton(GLYPH_DELETE, R.string.sil, onDelete)
        }
    }
}

@Composable
private fun TypePicker(t: FieldType, onPick: (FieldType) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }) { Text(stringResource(typeName(t)) + GLYPH_DROPDOWN) }
        DropdownMenu(open, { open = false }) {
            FieldType.entries.forEach { e -> DropdownMenuItem({ Text(stringResource(typeName(e))) }, { open = false; onPick(e) }) }
        }
    }
}

@Composable
private fun AddButton(text: Int, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.fillMaxWidth().height(48.dp), shape = cardShape()) { Text(stringResource(text)) }
}
