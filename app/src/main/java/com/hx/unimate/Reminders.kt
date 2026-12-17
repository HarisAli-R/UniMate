package com.hx.unimate

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Calendar

object NotificationHelper {

    val TONES = listOf("Soft chime", "Alarm", "Ringtone", "Vibrate only")

    fun channelId(tone: Int) = "study_tone_$tone"

    fun soundUri(tone: Int): Uri? = when (tone) {
        0 -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        1 -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        2 -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        else -> null
    }

    // A channel's sound cannot change after it is created, so each tone has its own channel
    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val nm = context.getSystemService(NotificationManager::class.java)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        TONES.forEachIndexed { tone, name ->
            val channel = NotificationChannel(
                channelId(tone),
                "Study reminders - $name",
                NotificationManager.IMPORTANCE_HIGH
            )
            channel.description = "Study plan reminders with the \"$name\" tone"
            val uri = soundUri(tone)
            if (uri != null) channel.setSound(uri, attrs) else channel.setSound(null, null)
            channel.enableVibration(true)
            nm.createNotificationChannel(channel)
        }
    }
}

object ReminderScheduler {

    private fun pendingIntent(context: Context, task: StudyTask): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("id", task.id)
            putExtra("title", task.title)
            putExtra("subject", task.subject)
            putExtra("tone", task.tone)
        }
        return PendingIntent.getBroadcast(
            context,
            task.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(context: Context, task: StudyTask) {
        if (task.done || task.timeMinutes < 0) return

        val cal = StudyDates.parse(task.date) ?: return
        cal.set(Calendar.HOUR_OF_DAY, task.timeMinutes / 60)
        cal.set(Calendar.MINUTE, task.timeMinutes % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        val triggerAt = cal.timeInMillis
        if (triggerAt <= System.currentTimeMillis()) return

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, task)

        try {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    am.canScheduleExactAlarms()
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun cancel(context: Context, task: StudyTask) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context, task))
    }

    fun rescheduleAll(context: Context) {
        StudyStore.load(context).forEach { schedule(context, it) }
    }

    fun cancelAll(context: Context) {
        StudyStore.load(context).forEach { cancel(context, it) }
    }
}

class ReminderReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0L)
        val title = intent.getStringExtra("title") ?: "Study time"
        val subject = intent.getStringExtra("subject") ?: ""
        val tone = intent.getIntExtra("tone", 0)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        NotificationHelper.ensureChannels(context)

        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, StudyPlanActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, NotificationHelper.channelId(tone))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(
                if (subject.isNotEmpty()) "Time to study $subject"
                else "Time for your study task"
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)

        // Android 7 and older take the sound from the notification itself
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            NotificationHelper.soundUri(tone)?.let { builder.setSound(it) }
        }

        NotificationManagerCompat.from(context).notify(id.hashCode(), builder.build())
    }
}

// Alarms are cleared when the phone restarts, so schedule them again
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderScheduler.rescheduleAll(context)
        }
    }
}