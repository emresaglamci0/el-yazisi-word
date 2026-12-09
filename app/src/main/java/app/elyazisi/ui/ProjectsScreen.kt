package app.elyazisi.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.ui.theme.LocalPalette
import app.elyazisi.work.Project

@Composable
fun ProjectsScreen(state: UiState, vm: AppViewModel, snackbar: SnackbarHostState, onScan: () -> Unit) {
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        TopBar(stringResource(R.string.projelerim), onBack = null) {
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
                    items(state.projects, key = { it.id }) { p -> ProjectCard(p, now, vm) { vm.openProject(p.id) } }
                }
            }
            // Above the main button, never over it.
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        PrimaryButton(stringResource(R.string.sayfa_tara), onScan)
    }
}

@Composable
private fun ProjectCard(p: Project, now: Long, vm: AppViewModel, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = cardShape(), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(LocalPalette.current.border)),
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
                DayBadge(p, now)
            }
        }
    }
}
