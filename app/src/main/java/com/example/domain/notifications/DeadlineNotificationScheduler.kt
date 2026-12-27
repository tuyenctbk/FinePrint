package com.example.domain.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.DeadlineReminder

const val DEADLINE_CHANNEL_ID = "fineprint_deadlines"
const val EXTRA_CONTRACT_ID = "extra_contract_id"
private const val EXTRA_TITLE = "extra_title"
private const val EXTRA_BODY = "extra_body"
private const val EXTRA_NOTIF_ID = "extra_notif_id"

object DeadlineNotificationScheduler {

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(DEADLINE_CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    DEADLINE_CHANNEL_ID,
                    "Contract Deadlines",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts before auto-renewal and cancellation windows close."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun schedule(context: Context, reminder: DeadlineReminder) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val requestCode = reminder.id.hashCode()
        val intent = Intent(context, DeadlineNotificationReceiver::class.java).apply {
            putExtra(EXTRA_NOTIF_ID, requestCode)
            putExtra(EXTRA_TITLE, "Contract Deadline: ${reminder.label}")
            putExtra(EXTRA_BODY, "${reminder.contractTitle} · ${reminder.valueText}")
            putExtra(EXTRA_CONTRACT_ID, reminder.contractId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                reminder.triggerAtEpochMs,
                pendingIntent
            )
        }
    }

    fun cancel(context: Context, reminderId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, DeadlineNotificationReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }
}

class DeadlineNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        DeadlineNotificationScheduler.ensureChannel(context)
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 1001)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Upcoming Contract Deadline"
        val body = intent.getStringExtra(EXTRA_BODY) ?: "Open FinePrint to review your cancellation window."
        val contractId = intent.getStringExtra(EXTRA_CONTRACT_ID)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!contractId.isNullOrBlank() && contractId != "general") {
                putExtra(EXTRA_CONTRACT_ID, contractId)
            }
        }
        val tapPending = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, DEADLINE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fineprint)
            .setColor(0xFF132B43.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tapPending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }
}
