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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/** Placeholder until Task 10 implements the manual key flow. */
@Composable
fun FallbackScreen(onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.fallback_soon))
        Button(onBack) { Text(stringResource(R.string.btn_back)) }
    }
}

val Msg.res: Int
    get() = when (this) {
        Msg.NO_INTERNET -> R.string.msg_no_internet
        Msg.QUOTA -> R.string.msg_quota
        Msg.NOT_TEST_USER -> R.string.msg_not_test_user
        Msg.AUTH_CANCELLED -> R.string.msg_auth_cancelled
        Msg.SETUP_FAILED -> R.string.msg_setup_failed
        Msg.KEY_INVALID -> R.string.msg_key_invalid
        Msg.LOAD_FAILED -> R.string.msg_load_failed
        Msg.SAVE_FAILED -> R.string.msg_save_failed
    }
