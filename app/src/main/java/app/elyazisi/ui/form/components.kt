package app.elyazisi.ui.form

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.elyazisi.R
import app.elyazisi.form.Cell
import app.elyazisi.form.CellStatus
import app.elyazisi.form.FieldType
import app.elyazisi.form.FormField
import app.elyazisi.ui.GLYPH_PENDING
import app.elyazisi.ui.GLYPH_UNKNOWN
import app.elyazisi.ui.PageImage
import app.elyazisi.ui.cardShape
import app.elyazisi.ui.theme.LocalPalette
import app.elyazisi.work.Page

private val INT_INPUT = Regex("^-?[0-9]*$")

@StringRes
fun typeName(t: FieldType) = when (t) {
    FieldType.LIKERT -> R.string.tur_madde
    FieldType.NUMBER -> R.string.tur_sayi
    FieldType.CHOICE -> R.string.tur_secenek
    FieldType.TEXT -> R.string.tur_metin
}

/** One-line text input with a label; [number] limits it to whole numbers. */
@Composable
fun Input(value: String, @StringRes label: Int, onChange: (String) -> Unit, modifier: Modifier = Modifier, number: Boolean = false, multiline: Boolean = false) {
    OutlinedTextField(
        value, { if (!number || INT_INPUT.matches(it)) onChange(it) }, modifier, singleLine = !multiline,
        label = { Text(stringResource(label)) },
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
    )
}

/** A page photo that pinches to zoom; one finger pans only once zoomed, so the list around it still scrolls. */
@Composable
fun ZoomablePage(page: Page, load: (Page) -> ByteArray, modifier: Modifier = Modifier) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoom = rememberTransformableState { _: Offset, z: Float, pan: Offset, _: Float ->
        scale = (scale * z).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    Surface(
        modifier.clipToBounds(), shape = cardShape(), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(LocalPalette.current.border)),
    ) {
        PageImage(
            page, load,
            Modifier.fillMaxSize().transformable(zoom, canPan = { scale > 1f })
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
            edge = 2000, scale = ContentScale.Fit, atMost = true,
        )
    }
}

/** What a cell shows: the value, the marked values of a multiple mark joined by [and] ("2 ve 4"), "?" if unreadable. */
@Composable
fun cellText(c: Cell?, and: @Composable (String, String) -> String): String = when (c?.status) {
    null, CellStatus.OKUNMADI -> GLYPH_PENDING
    CellStatus.COKLU -> if (c.alternatives.isEmpty()) GLYPH_UNKNOWN else {
        var s = c.alternatives.first()
        for (v in c.alternatives.drop(1)) s = and(s, v)
        s
    }
    CellStatus.OKUNAMADI -> GLYPH_UNKNOWN
    else -> c.value.orEmpty()
}

/** Range values or option labels plus "Boş"; numbers and text get a keyboard. Null = left blank. */
@Composable
fun CellDialog(f: FormField, c: Cell?, onSet: (String?) -> Unit, onDismiss: () -> Unit) {
    val title = f.label.ifBlank { f.name }
    val choices = when {
        f.type == FieldType.CHOICE -> f.options
        f.type == FieldType.LIKERT && f.min != null && f.max != null -> (f.min..f.max).map { it.toString() }
        else -> null
    }
    if (choices != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (v in choices + listOf<String?>(null)) {
                        TextButton({ onSet(v); onDismiss() }, Modifier.fillMaxWidth()) {
                            Text(v ?: stringResource(R.string.bos_birak), fontWeight = if (v != null && v == c?.value) FontWeight.Bold else null)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.iptal)) } },
        )
        return
    }
    var text by remember { mutableStateOf(c?.value.orEmpty()) }
    val number = f.type != FieldType.TEXT
    // A number needs digits; "Boş" is the way to leave it blank.
    val ok = !number || text.trim().toIntOrNull() != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Input(text, if (number) R.string.tur_sayi else R.string.tur_metin, { text = it }, number = number) },
        confirmButton = { TextButton({ onSet(text); onDismiss() }, enabled = ok) { Text(stringResource(R.string.tamam)) } },
        dismissButton = {
            Row {
                TextButton({ onSet(null); onDismiss() }) { Text(stringResource(R.string.bos_birak)) }
                TextButton(onDismiss) { Text(stringResource(R.string.iptal)) }
            }
        },
    )
}
