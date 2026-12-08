package app.elyazisi.key

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.tasks.await

class AuthException(val notTestUser: Boolean, message: String) : Exception(message)

/**
 * Must be constructed before the activity reaches STARTED (e.g. as a property initialised
 * during MainActivity construction/onCreate), because it registers an ActivityResult launcher.
 */
class GoogleAuth(private val activity: ComponentActivity) {
    private var pending: CompletableDeferred<ActivityResult>? = null

    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        pending?.complete(it)
    }

    suspend fun accessToken(): String {
        val client = Identity.getAuthorizationClient(activity)
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/cloud-platform")))
            .build()
        try {
            var result = client.authorize(request).await()
            if (result.hasResolution()) {
                val deferred = CompletableDeferred<ActivityResult>().also { pending = it }
                launcher.launch(IntentSenderRequest.Builder(result.pendingIntent!!.intentSender).build())
                val r = deferred.await()
                if (r.resultCode != Activity.RESULT_OK || r.data == null) {
                    throw AuthException(false, "Giris iptal edildi")
                }
                result = client.getAuthorizationResultFromIntent(r.data)
            }
            return result.accessToken ?: throw AuthException(false, "Erisim anahtari alinamadi")
        } catch (e: AuthException) {
            throw e
        } catch (e: ApiException) {
            val denied = e.message.orEmpty().contains("access_denied", ignoreCase = true)
            throw AuthException(denied, e.message ?: "Giris hatasi")
        }
    }
}
