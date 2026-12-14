package app.elyazisi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.elyazisi.R
import app.elyazisi.ui.theme.LocalPalette
import app.elyazisi.work.Project

@Composable
fun ProjectsScreen(
    state: UiState, vm: AppViewModel, snackbar: SnackbarHostState, onScan: () -> Unit,
    research: Boolean, prefs: ResearchPrefs, onFormScan: (pagesPerForm: Int) -> Unit,
) {
    // 1 = privacy note (first time only), 2 = pages per form
    var formStep by rememberSaveable { mutableIntStateOf(0) }
    // Long press starts selection; deleting happens only from the top bar.
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val selecting = selected.isNotEmpty()
    BackHandler(selecting) { selected = emptyList() }
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        if (selecting) TopBar(stringResource(R.string.n_secildi, selected.size), onBack = { selected = emptyList() }) {
            GlyphButton(GLYPH_DELETE, R.string.sil, { confirmDelete = true })
        } else TopBar(stringResource(R.string.projelerim), onBack = null) {
            GlyphButton(GLYPH_SETTINGS, R.string.ayarlar, { vm.show(Screen.SETTINGS) })
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 12.dp)) {
            if (state.projects.isEmpty()) {
                Text(
                    stringResource(R.string.ilk_sayfa_tara), Modifier.align(Alignment.Center).padding(24.dp),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyVerticalGrid(
                    GridCells.Fixed(2), Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.projects, key = { it.id }) { p ->
                        val toggle = { selected = if (p.id in selected) selected - p.id else selected + p.id }
                        ProjectCard(p, now, vm, p.id in selected, onLongClick = toggle) {
                            if (selecting) toggle() else vm.openProject(p.id)
                        }
                    }
                }
            }
            // Above the main button, never over it.
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        if (!research) PrimaryButton(stringResource(R.string.sayfa_tara), onScan)
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(stringResource(R.string.sayfa_tara), onScan, Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.form_verisi), { formStep = if (prefs.privacySeen()) 2 else 1 }, Modifier.weight(1f))
        }
    }
    if (confirmDelete) ConfirmDialog(R.string.projeler_sil_onay, R.string.sil, {
        selected.forEach(vm::deleteProject); selected = emptyList(); confirmDelete = false
    }, { confirmDelete = false })
    when (formStep) {
        1 -> AlertDialog(
            onDismissRequest = { formStep = 0 },
            text = { Text(stringResource(R.string.form_gizlilik)) },
            confirmButton = { TextButton({ prefs.setPrivacySeen(); formStep = 2 }) { Text(stringResource(R.string.anladim)) } },
        )
        2 -> PagesDialog({ formStep = 0; onFormScan(it) }, { formStep = 0 })
    }
}

/** "Kaç sayfa?" with − / + between 1 and 10. */
@Composable
private fun PagesDialog(onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    var n by rememberSaveable { mutableIntStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.kac_sayfa)) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                GlyphButton(GLYPH_MINUS, R.string.azalt, { n-- }, enabled = n > 1)
                Text("$n", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                GlyphButton(GLYPH_PLUS, R.string.artir, { n++ }, enabled = n < 10)
            }
        },
        confirmButton = { TextButton({ onDone(n) }) { Text(stringResource(R.string.tamam)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.iptal)) } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectCard(p: Project, now: Long, vm: AppViewModel, selected: Boolean, onLongClick: () -> Unit, onClick: () -> Unit) {
    Surface(
        Modifier.clip(cardShape()).combinedClickable(onLongClick = onLongClick, onClick = onClick),
        shape = cardShape(), color = MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, Color(LocalPalette.current.border)),
    ) {
        Column(Modifier.padding(8.dp)) {
            PageImage(
                p.pages.firstOrNull(), { vm.imageBytes(p.id, it) },
                Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(6.dp)),
            )
            Text(
                p.name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.n_sayfa, p.pages.size), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (p.form != null) Text(
                    stringResource(R.string.form_etiketi),
                    Modifier.padding(end = 4.dp).border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
                DayBadge(p, now)
            }
        }
    }
}
