package app.greenhead.android.hunt

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.greenhead.android.GreenheadApp
import app.greenhead.android.MainActivity
import app.greenhead.android.R
import app.greenhead.android.data.Hunt
import app.greenhead.android.data.Tally
import app.greenhead.android.data.tally
import app.greenhead.core.LatLon
import app.greenhead.core.SunCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Ongoing lock-screen notification for an active hunt: elapsed timer, end of legal light,
 * and seen / worked / bagged counts with quick-tap buttons.
 */
object HuntNotifier {
    private const val CHANNEL = "active_hunt"
    private const val ID = 1001
    const val ACTION_SEEN = "app.greenhead.SEEN"
    const val ACTION_WORKED = "app.greenhead.WORKED"
    const val ACTION_BAGGED = "app.greenhead.BAGGED"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.hunt_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
            description = context.getString(R.string.hunt_channel_desc)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun show(context: Context, hunt: Hunt) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val zone = ZoneId.systemDefault()
        val sun = SunCalculator.compute(LocalDate.now(zone), LatLon(hunt.lat, hunt.lon), zone)
        val legalEnd = sun?.legalEnd?.format(DateTimeFormatter.ofPattern("h:mm a")) ?: "unknown"
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${hunt.spotName}: ${hunt.bagged}/${hunt.dailyLimit} bagged")
            .setContentText("Seen ${hunt.seen} · Worked ${hunt.worked} · Legal light ends $legalEnd")
            .setWhen(hunt.startedAt)
            .setUsesChronometer(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(open)
            .addAction(0, "Seen +1", action(context, ACTION_SEEN, 1))
            .addAction(0, "Worked +1", action(context, ACTION_WORKED, 2))
            .addAction(0, "Bagged +1", action(context, ACTION_BAGGED, 3))
            .build()
        NotificationManagerCompat.from(context).notify(ID, n)
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)

    private fun action(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
        context, code, Intent(context, HuntActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class HuntActionReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as GreenheadApp
        val pending = goAsync()
        scope.launch {
            try {
                val dao = app.db.hunts()
                val hunt = dao.activeNow() ?: return@launch
                val what = when (intent.action) {
                    HuntNotifier.ACTION_SEEN -> Tally.SEEN
                    HuntNotifier.ACTION_WORKED -> Tally.WORKED
                    HuntNotifier.ACTION_BAGGED -> Tally.BAGGED
                    else -> return@launch
                }
                dao.tally(hunt.id, what, 1)
                dao.activeNow()?.let { HuntNotifier.show(app, it) }
            } finally {
                pending.finish()
            }
        }
    }
}

fun Long.toLocalTimeText(zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(this).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a"))
