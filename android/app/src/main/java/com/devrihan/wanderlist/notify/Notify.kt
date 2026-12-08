package com.devrihan.wanderlist.notify

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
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
import com.devrihan.wanderlist.MainActivity
import com.devrihan.wanderlist.R
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.JsonCodec
import com.devrihan.wanderlist.data.Prefs
import com.devrihan.wanderlist.data.Settings
import com.devrihan.wanderlist.logic.Overrides
import com.devrihan.wanderlist.logic.cal
import com.devrihan.wanderlist.logic.dateKey
import com.devrihan.wanderlist.logic.joinNames
import com.devrihan.wanderlist.logic.picksFor
import com.devrihan.wanderlist.logic.reminderDates
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.util.Calendar

/** The weekly "weekend is coming" nudge (was Capacitor Local Notifications). */
object Notify {
    private const val WEEKS = 12
    private const val BASE_ID = 7000
    private const val TEST_ID = 6999
    const val CHANNEL = "weekend"
    const val EXTRA_TAB = "tab"

    private val TITLES = listOf(
        "Weekend is coming ✨",
        "Almost the weekend 🎉",
        "Your weekend, sorted 🗺️",
        "Plans for the weekend? 👀",
        "Weekend mode: loading… ☀️",
    )

    @Serializable
    data class Scheduled(val id: Int, val at: Long, val title: String, val body: String, val big: String? = null)

    private val listSer = ListSerializer(Scheduled.serializer())
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
        ensureChannel()
    }

    /** granted | denied | prompt — the names the web app used. */
    fun permissionState(activity: Activity?): String {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (granted) return if (NotificationManagerCompat.from(app).areNotificationsEnabled()) "granted" else "denied"
            val asked = Prefs.getString("notif-asked") == "1"
            val rationale = activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
            return if (asked && !rationale) "denied" else "prompt"
        }
        return if (NotificationManagerCompat.from(app).areNotificationsEnabled()) "granted" else "denied"
    }

    fun markAsked() = Prefs.putString("notif-asked", "1")

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = app.getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL, "Weekend ideas", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Your weekly nudge with places to go"
            enableVibration(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    private fun body(picks: List<Item>) =
        if (picks.isEmpty()) "Your list is empty — add a few spots for the weekend." else "How about ${joinNames(picks.map { it.title })}?"

    private fun largeBody(picks: List<Item>): String? {
        if (picks.isEmpty()) return null
        return "You could go to:\n" + picks.joinToString("\n") { p -> "• ${p.title}${p.location?.let { " — $it" } ?: ""}" }
    }

    private fun canPost() = permissionState(null) == "granted"

    fun reschedule(items: List<Item>, settings: Settings, overrides: Overrides) {
        cancelAll()
        if (!settings.enabled || !canPost()) {
            Prefs.save("scheduled", listSer, emptyList())
            return
        }
        val list = reminderDates(settings, WEEKS).mapIndexed { i, d ->
            val picks = picksFor(items, settings, dateKey(d), overrides)
            val c = cal(d)
            Scheduled(BASE_ID + i, d, TITLES[(c.get(Calendar.DAY_OF_MONTH) + c.get(Calendar.MONTH)) % TITLES.size], body(picks), largeBody(picks))
        }
        list.forEach(::arm)
        Prefs.save("scheduled", listSer, list)
    }

    /** After a reboot: put back the reminders that are still ahead. */
    fun restore() {
        val now = System.currentTimeMillis()
        Prefs.load("scheduled", listSer, emptyList()).filter { it.at > now }.forEach(::arm)
    }

    fun sendTest(picks: List<Item>): Boolean {
        if (!canPost()) return false
        arm(Scheduled(TEST_ID, System.currentTimeMillis() + 3000, TITLES[0], body(picks), largeBody(picks)))
        return true
    }

    private fun pending(id: Int, s: Scheduled?, flags: Int): PendingIntent? {
        val intent = Intent(app, NudgeReceiver::class.java).setAction("com.devrihan.wanderlist.NUDGE.$id")
        if (s != null) intent.putExtra("payload", JsonCodec.encodeToString(Scheduled.serializer(), s))
        return PendingIntent.getBroadcast(app, id, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun arm(s: Scheduled) {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(s.id, s, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.at, pi)
    }

    private fun cancelAll() {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        for (id in BASE_ID until BASE_ID + 100) {
            pending(id, null, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it); it.cancel() }
        }
    }

    fun post(context: Context, s: Scheduled) {
        init(context)
        if (!canPost()) return
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_TAB, "weekend")
        val content = PendingIntent.getActivity(context, s.id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(0xFFFF4F8B.toInt())
            .setContentTitle(s.title)
            .setContentText(s.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(s.big ?: s.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(content)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(s.id, n)
        } catch (_: SecurityException) {
        }
    }
}

class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Prefs.init(context)
        val raw = intent.getStringExtra("payload") ?: return
        val s = runCatching { JsonCodec.decodeFromString(Notify.Scheduled.serializer(), raw) }.getOrNull() ?: return
        Notify.post(context, s)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Prefs.init(context)
        Notify.init(context)
        Notify.restore()
    }
}
