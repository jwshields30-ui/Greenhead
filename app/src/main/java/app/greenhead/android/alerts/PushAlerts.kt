package app.greenhead.android.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.greenhead.android.GreenheadApp
import app.greenhead.android.MainActivity
import app.greenhead.android.R
import app.greenhead.core.LatLon
import app.greenhead.core.MigrationRadar
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Evening heads-up when the migration radar shows a strong push for tomorrow. */
object PushAlerts {
    private const val PREFS = "push_alerts"
    private const val WORK = "evening_push_alert"
    const val CHANNEL = "push_alerts"
    const val THRESHOLD = 7

    data class Settings(val enabled: Boolean, val spotName: String?, val home: LatLon?)

    fun settings(context: Context): Settings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val home = if (p.contains("lat")) LatLon(p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble()) else null
        return Settings(p.getBoolean("enabled", false), p.getString("spot", null), home)
    }

    fun enable(context: Context, spotName: String, home: LatLon) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("enabled", true)
            putString("spot", spotName)
            putFloat("lat", home.lat.toFloat())
            putFloat("lon", home.lon.toFloat())
        }
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(18, 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<PushAlertWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun disable(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("enabled", false) }
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.push_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun notify(context: Context, title: String, body: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(
            context, 20, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(2001, n)
    }
}

class PushAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val s = PushAlerts.settings(applicationContext)
        val home = s.home ?: return Result.success()
        if (!s.enabled) return Result.success()
        val app = applicationContext as GreenheadApp
        return try {
            val result = app.weather.migration(home, maxAgeMs = 60 * 60 * 1000L)
            val tomorrow = MigrationRadar.scoreDay(result.points, LocalDate.now().plusDays(1))
            if (tomorrow != null && tomorrow.score >= PushAlerts.THRESHOLD) {
                PushAlerts.notify(
                    applicationContext,
                    "${MigrationRadar.label(tomorrow.score)} tomorrow (${tomorrow.score}/10)",
                    "Near ${s.spotName ?: "your spot"}: " + tomorrow.reasons.joinToString(". ") + ". New birds could be on the way.",
                )
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
