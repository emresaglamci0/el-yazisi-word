package app.elyazisi.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.elyazisi.R
import app.elyazisi.ui.theme.LocalPalette
import app.elyazisi.work.Project
import app.elyazisi.work.daysLeft
import app.elyazisi.work.expiresWithinDay

// No icon library is a dependency, so icons are text glyphs (U+FE0E keeps ⚙ from turning into a color emoji).
const val GLYPH_BACK = "←"
const val GLYPH_MENU = "⋮"
const val GLYPH_SETTINGS = "⚙︎"
const val GLYPH_UP = "↑"
const val GLYPH_DOWN = "↓"
const val GLYPH_DELETE = "✕"
const val GLYPH_MINUS = "−"
const val GLYPH_PLUS = "+"
const val GLYPH_DROPDOWN = " ▾"
/** Cell not read yet / unreadable. */
const val GLYPH_PENDING = "…"
const val GLYPH_UNKNOWN = "?"

/** The text color on the yellow accent; dark in every theme so it stays readable. */
private val ON_ACCENT = Color(0xFF1E2A24)

@Composable
fun cardShape() = RoundedCornerShape(LocalPalette.current.cornerDp.dp)

/** The one big main-color action of a screen. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier.fillMaxWidth().height(56.dp), enabled = enabled, shape = cardShape()) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
fun GlyphButton(glyph: String, @StringRes desc: Int, onClick: () -> Unit, enabled: Boolean = true) {
    val label = stringResource(desc)
    IconButton(onClick, Modifier.semantics { contentDescription = label }, enabled = enabled) {
        Text(glyph, Modifier.clearAndSetSemantics {}, fontSize = 22.sp)
    }
}

/** Screen header: optional back glyph, title, trailing actions. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) GlyphButton(GLYPH_BACK, R.string.btn_back, onBack)
        Text(
            title, Modifier.weight(1f).padding(start = if (onBack == null) 4.dp else 0.dp),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1,
        )
        actions()
    }
}

/** Days left on a small accent badge; "Yarın silinecek" in solid accent in the last day. */
@Composable
fun DayBadge(project: Project, now: Long) {
    val last = project.expiresWithinDay(now)
    val accent = Color(LocalPalette.current.accent)
    val bg = if (last) accent else accent.copy(alpha = 0.25f)
    val fg = if (last) ON_ACCENT else MaterialTheme.colorScheme.onSurface
    val text = if (last) stringResource(R.string.yarin_silinecek) else stringResource(R.string.gun_kaldi, project.daysLeft(now))
    Text(
        text, Modifier.background(bg, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
    )
}

/** An empty ruled sheet: the placeholder for a page with no image yet. */
@Composable
fun BlankSheet(modifier: Modifier = Modifier) {
    val line = Color(LocalPalette.current.border)
    Canvas(modifier.background(MaterialTheme.colorScheme.surface)) {
        val gap = 10.dp.toPx()
        var y = gap
        while (y < size.height) {
            drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            y += gap
        }
    }
}

@Composable
fun ConfirmDialog(@StringRes text: Int, @StringRes confirm: Int, onConfirm: () -> Unit, onDismiss: () -> Unit, @StringRes dismiss: Int = R.string.iptal) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(dismiss)) } },
    )
}

