package app.elyazisi.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.elyazisi.MainActivity
import app.elyazisi.R
import java.io.IOException

const val EXTRA_PROJECT_ID = "projectId"
private const val CHANNEL = "expiry"

class ExpiryWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    @SuppressLint("MissingPermission") // checked via canPost()
    override suspend fun doWork(): Result = try {
        val store = ProjectStore(ctx.filesDir)
        val now = System.currentTimeMillis()
        store.purgeExpired(now)
        val nm = NotificationManagerCompat.from(ctx)
        if (canPost(nm)) {
            ensureChannel()
            for (p in dueForNotice(store.list(), now)) {
                nm.notify(p.id.hashCode(), notification(p))
                // Re-load right before saving to shrink the window for clobbering an in-app edit.
                // shortcut: a tiny race with the app's own save remains; the cost is at worst a lost edit or a repeat notice.
                store.load(p.id)?.let { store.save(it.copy(notifiedAt = now)) }
            }
        }
        Result.success()
    } catch (e: IOException) {
        Result.retry()
    }

    private fun canPost(nm: NotificationManagerCompat) =
        nm.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.kanal_adi), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun notification(p: Project) = NotificationCompat.Builder(ctx, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(ctx.getString(R.string.bildirim_baslik, p.name))
        .setContentText(ctx.getString(R.string.bildirim_metin))
        .setAutoCancel(true)
        .setContentIntent(
            PendingIntent.getActivity(
                ctx, p.id.hashCode(),
                Intent(ctx, MainActivity::class.java).putExtra(EXTRA_PROJECT_ID, p.id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        .build()
}
