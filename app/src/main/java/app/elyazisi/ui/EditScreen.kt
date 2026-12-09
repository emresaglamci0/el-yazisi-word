package app.elyazisi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.ui.theme.LocalPalette
import app.elyazisi.work.PageStatus

@Composable
fun EditScreen(state: UiState, vm: AppViewModel, snackbar: SnackbarHostState) {
    val p = state.open ?: return
    val index = p.pages.indexOfFirst { it.id == state.editingPageId }
    val page = p.pages.getOrNull(index) ?: return
    val busy = state.readingProjectId == p.id
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoom = rememberTransformableState { _: Offset, z: Float, pan: Offset, _: Float ->
        scale = (scale * z).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar(stringResource(R.string.page_number, index + 1), onBack = { vm.show(Screen.PROJECT) })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Surface(
                Modifier.fillMaxSize().clipToBounds(), shape = cardShape(),
                color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, Color(LocalPalette.current.border)),
            ) {
                PageImage(
                    page, { vm.imageBytes(p.id, it) },
                    Modifier.fillMaxSize().transformable(zoom)
                        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                    edge = 2000, scale = ContentScale.Fit, atMost = true,
                )
            }
            // Over the photo, not over the text being typed.
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedTextField(
            value = page.text,
            onValueChange = { vm.editText(page.id, it) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // A read in flight would overwrite edits to its page.
            enabled = !busy,
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = { if (page.status == PageStatus.PENDING) Text(stringResource(R.string.status_pending)) },
        )
        if (page.status == PageStatus.FAILED) PrimaryButton(stringResource(R.string.tekrar_oku), { vm.retry(page.id) }, enabled = !busy)
    }
}
