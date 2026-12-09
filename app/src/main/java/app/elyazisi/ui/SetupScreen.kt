package app.elyazisi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import app.elyazisi.R

@Composable
fun SetupScreen(state: UiState, onGoogle: () -> Unit, onFallback: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.intro), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.privacy), style = MaterialTheme.typography.bodyMedium)
        state.message?.let { Text(stringResource(it.res), color = MaterialTheme.colorScheme.error) }
        if (state.settingUp) {
            CircularProgressIndicator()
            Text(stringResource(R.string.preparing))
        } else {
            val google: @Composable () -> Unit = { Text(stringResource(R.string.btn_google)) }
            val fallback: @Composable () -> Unit = { Text(stringResource(R.string.btn_fallback)) }
            // TERMS_REQUIRED / FAILED: the fallback becomes the primary button.
            if (state.highlightFallback) {
                Button(onFallback, Modifier.fillMaxWidth()) { fallback() }
                OutlinedButton(onGoogle, Modifier.fillMaxWidth()) { google() }
            } else {
                Button(onGoogle, Modifier.fillMaxWidth()) { google() }
                OutlinedButton(onFallback, Modifier.fillMaxWidth()) { fallback() }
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
        Button(onOpenStudio, Modifier.fillMaxWidth()) { Text(stringResource(R.string.btn_open_studio)) }
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hint_key)) }, singleLine = true)
        state.message?.let { Text(stringResource(it.res), color = MaterialTheme.colorScheme.error) }
        if (state.settingUp) CircularProgressIndicator()
        else Button({ onSubmit(text.trim()) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank()) { Text(stringResource(R.string.btn_save_key)) }
        OutlinedButton(onBack) { Text(stringResource(R.string.btn_back)) }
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
        Msg.PAGES_ADDED -> R.string.msg_pages_added
        Msg.EXTEND_MAXED -> R.string.msg_extend_maxed
    }
