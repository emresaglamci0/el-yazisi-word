package app.elyazisi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.elyazisi.R

@Composable
fun SetupScreen(state: UiState, onGoogle: () -> Unit, onFallback: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.weight(1f))
        Text(stringResource(R.string.uygulama_adi), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.tanitim), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.gizlilik), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.dogrulanmadi_ipucu), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.message?.let { Text(stringResource(it.res), color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.weight(1f))
        if (state.settingUp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text(stringResource(R.string.preparing))
            }
        } else {
            val google = stringResource(R.string.google_giris)
            val fallback = stringResource(R.string.baska_yol)
            // TERMS_REQUIRED / FAILED: the fallback becomes the primary button.
            val center = Modifier.align(Alignment.CenterHorizontally)
            if (state.highlightFallback) {
                PrimaryButton(fallback, onFallback)
                TextButton(onGoogle, center) { Text(google) }
            } else {
                PrimaryButton(google, onGoogle)
                TextButton(onFallback, center) { Text(fallback) }
            }
        }
    }
}

@Composable
fun FallbackScreen(state: UiState, onSubmit: (String) -> Unit, onOpenStudio: () -> Unit, readClipboard: () -> String?, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    // Only auto-submit each distinct clipboard value once, so a bad key does not loop.
    var lastClip by remember { mutableStateOf<String?>(null) }
    // A rejected key may be a transient failure: allow the next resume to retry the same clip.
    LaunchedEffect(state.message) { if (state.message == Msg.KEY_REJECTED) lastClip = null }
    val latestSubmit by rememberUpdatedState(onSubmit)
    val latestRead by rememberUpdatedState(readClipboard)
    // Android 10+ returns null clipboard until the window has focus, so read on focus, not on resume.
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        if (focused) extractKey(latestRead())?.let { if (it != lastClip) { lastClip = it; latestSubmit(it) } }
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.fallback_steps))
        PrimaryButton(stringResource(R.string.btn_open_studio), onOpenStudio)
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hint_key)) }, singleLine = true)
        state.message?.let { Text(stringResource(it.res), color = MaterialTheme.colorScheme.error) }
        if (state.settingUp) CircularProgressIndicator()
        else OutlinedButton({ onSubmit(text.trim()) }, Modifier.fillMaxWidth().height(48.dp), enabled = text.isNotBlank(), shape = cardShape()) {
            Text(stringResource(R.string.btn_save_key))
        }
        TextButton(onBack) { Text(stringResource(R.string.btn_back)) }
    }
}

val Msg.res: Int
    get() = when (this) {
        Msg.NO_INTERNET -> R.string.msg_no_internet
        Msg.QUOTA -> R.string.msg_quota
        Msg.NOT_TEST_USER -> R.string.msg_not_test_user
        Msg.AUTH_CANCELLED -> R.string.msg_auth_cancelled
        Msg.SETUP_FAILED -> R.string.msg_setup_failed
        Msg.KEY_REJECTED -> R.string.msg_key_rejected
        Msg.KEY_INVALID -> R.string.msg_key_invalid
        Msg.LOAD_FAILED -> R.string.msg_load_failed
        Msg.SAVE_FAILED -> R.string.msg_save_failed
        Msg.RECOVERED -> R.string.msg_recovered
        Msg.PROJECT_DELETED -> R.string.msg_project_deleted
        Msg.PAGES_ADDED -> R.string.n_sayfa_eklendi
        Msg.EXTEND_MAXED -> R.string.en_fazla_30
        Msg.TEMPLATE_FAILED -> R.string.msg_template_failed
    }
