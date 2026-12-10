package app.elyazisi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.ui.theme.LocalPalette
import app.elyazisi.ui.theme.ThemeChoice
import app.elyazisi.ui.theme.paletteOf

@Composable
fun SettingsScreen(
    vm: AppViewModel, snackbar: SnackbarHostState, current: ThemeChoice, onTheme: (ThemeChoice) -> Unit,
    research: Boolean, onResearch: (Boolean) -> Unit, onChangeKey: () -> Unit,
) {
    var confirmSignOut by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TopBar(stringResource(R.string.ayarlar), onBack = { vm.show(Screen.PROJECTS) })
        Text(stringResource(R.string.tema), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemeChoice.entries.forEach { t ->
                ThemeCard(t, t == current, Modifier.weight(1f)) { onTheme(t) }
            }
        }
        Row(Modifier.fillMaxWidth().toggleable(research, role = Role.Switch, onValueChange = onResearch), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.arastirmaci_modu), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.arastirmaci_aciklama), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(research, onCheckedChange = null)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) }
        OutlinedButton(onChangeKey, Modifier.fillMaxWidth().height(48.dp), shape = cardShape()) { Text(stringResource(R.string.anahtari_degistir)) }
        OutlinedButton({ confirmSignOut = true }, Modifier.fillMaxWidth().height(48.dp), shape = cardShape()) {
            Text(stringResource(R.string.cikis_yap), color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirmSignOut) ConfirmDialog(R.string.cikis_onay, R.string.cikis_yap, vm::signOut, { confirmSignOut = false })
}

/** A tiny screen in the theme's own colors: a card with a highlighted line and its main button. */
@Composable
private fun ThemeCard(t: ThemeChoice, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = paletteOf(t)
    val accent = Color(LocalPalette.current.accent)
    val name = when (t) {
        ThemeChoice.LIGHT -> R.string.tema_acik
        ThemeChoice.DARK -> R.string.tema_koyu
        ThemeChoice.ACADEMIC -> R.string.tema_akademik
    }
    Surface(
        modifier = modifier.selectable(selected, role = Role.RadioButton, onClick = onClick), shape = cardShape(), color = MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(3.dp, accent) else BorderStroke(1.dp, Color(LocalPalette.current.border)),
    ) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val r = RoundedCornerShape(p.cornerDp.dp / 2)
            Column(
                Modifier.fillMaxWidth().aspectRatio(0.75f).background(Color(p.background), r).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.fillMaxWidth().weight(1f).background(Color(p.surface), r).padding(5.dp)) {
                    Box(Modifier.fillMaxWidth(0.7f).height(5.dp).background(Color(p.accent), CircleShape).align(Alignment.Center))
                }
                Box(Modifier.fillMaxWidth().height(12.dp).background(Color(p.primary), r))
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selected) Box(Modifier.size(8.dp).background(accent, CircleShape))
                Text(
                    stringResource(name), Modifier.padding(start = if (selected) 6.dp else 0.dp),
                    style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}
