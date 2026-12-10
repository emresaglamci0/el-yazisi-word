package app.elyazisi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.elyazisi.R

/** Shown on every launch until the user ticks "Bir daha gösterme"; [onDone] gets that choice. */
@Composable
fun StartupNotice(onDone: (hideForever: Boolean) -> Unit) {
    var hide by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { onDone(hide) },
        title = { Text(stringResource(R.string.bilgi_baslik)) },
        text = {
            Column {
                Text(stringResource(R.string.bilgi_metin))
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.toggleable(value = hide, role = Role.Checkbox, onValueChange = { hide = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = hide, onCheckedChange = null)
                    Text(stringResource(R.string.bir_daha_gosterme))
                }
            }
        },
        confirmButton = { TextButton({ onDone(hide) }) { Text(stringResource(R.string.anladim)) } },
    )
}
