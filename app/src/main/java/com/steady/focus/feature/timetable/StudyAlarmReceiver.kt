package com.steady.focus.feature.timetable

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.feature.blocker.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StudyAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val slotId = intent.getStringExtra(StudyAlarmScheduler.EXTRA_SLOT_ID).orEmpty()
                val isSnooze = intent.getBooleanExtra(StudyAlarmScheduler.EXTRA_IS_SNOOZE, false)
                val prefs = SteadyPreferences(appContext)
                val storedSlot = if (slotId.isNotBlank()) {
                    prefs.getTimetableSlots().firstOrNull { it.id == slotId }
                } else {
                    null
                }

                if (!isSnooze && storedSlot != null) {
                    if (!storedSlot.enabled) {
                        return@launch
                    }
                    // Reschedule the next weekly/daily occurrence automatically
                    StudyAlarmScheduler.scheduleSlot(appContext, storedSlot)
                }

                val slot = storedSlot ?: slotFromIntent(intent)
                val notificationId = slot.alarmRequestCode

                val wakeIntent = Intent(appContext, StudyAlarmActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(StudyAlarmScheduler.EXTRA_SLOT_ID, slot.id)
                    putExtra(StudyAlarmScheduler.EXTRA_ALARM_REQUEST_CODE, slot.alarmRequestCode)
                    putExtra(StudyAlarmScheduler.EXTRA_SUBJECT, slot.subject)
                    putExtra(StudyAlarmScheduler.EXTRA_TOPIC_HINT, slot.topicHint)
                    putExtra(StudyAlarmScheduler.EXTRA_DIFFICULTY, slot.difficulty.name)
                    putExtra(StudyAlarmScheduler.EXTRA_HOUR24, slot.hour24)
                    putExtra(StudyAlarmScheduler.EXTRA_MINUTE, slot.minute)
                    putExtra(StudyAlarmScheduler.EXTRA_DURATION_MINUTES, slot.durationMinutes)
                    putExtra(StudyAlarmScheduler.EXTRA_AUTO_STRICT_MODE, slot.autoStrictMode)
                    putExtra(StudyAlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
                    putExtra(StudyAlarmScheduler.EXTRA_NOTIFICATION_ID, notificationId)
                }

                val fullScreenPendingIntent = PendingIntent.getActivity(
                    appContext,
                    notificationId,
                    wakeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                showAlarmNotification(
                    context = appContext,
                    slot = slot,
                    isSnooze = isSnooze,
                    notificationId = notificationId,
                    fullScreenPendingIntent = fullScreenPendingIntent
                )

                // Direct launch when permitted (e.g., overlay permission or foreground state)
                runCatching {
                    appContext.startActivity(wakeIntent)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun slotFromIntent(intent: Intent): StudyScheduleSlot {
        val diffName = intent.getStringExtra(StudyAlarmScheduler.EXTRA_DIFFICULTY)
        val difficulty = SubjectDifficulty.entries.firstOrNull { it.name == diffName }
            ?: SubjectDifficulty.HARD
        return StudyScheduleSlot(
            id = intent.getStringExtra(StudyAlarmScheduler.EXTRA_SLOT_ID).orEmpty(),
            alarmRequestCode = intent.getIntExtra(StudyAlarmScheduler.EXTRA_ALARM_REQUEST_CODE, 1001),
            subject = intent.getStringExtra(StudyAlarmScheduler.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }
                ?: "Study Session",
            topicHint = intent.getStringExtra(StudyAlarmScheduler.EXTRA_TOPIC_HINT).orEmpty(),
            difficulty = difficulty,
            hour24 = intent.getIntExtra(StudyAlarmScheduler.EXTRA_HOUR24, 18),
            minute = intent.getIntExtra(StudyAlarmScheduler.EXTRA_MINUTE, 30),
            durationMinutes = intent.getIntExtra(
                StudyAlarmScheduler.EXTRA_DURATION_MINUTES,
                difficulty.defaultDurationMinutes
            ),
            autoStrictMode = intent.getBooleanExtra(StudyAlarmScheduler.EXTRA_AUTO_STRICT_MODE, false)
        )
    }

    private fun showAlarmNotification(
        context: Context,
        slot: StudyScheduleSlot,
        isSnooze: Boolean,
        notificationId: Int,
        fullScreenPendingIntent: PendingIntent
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Study Timetable Alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Full-screen alarms for scheduled Hard-to-Easy study blocks"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            setBypassDnd(true)
        }
        notificationManager.createNotificationChannel(channel)

        val title = if (isSnooze) {
            "Snooze Over • ${slot.subject} [${slot.difficulty.label}]"
        } else {
            "${slot.subject} [${slot.difficulty.label}] • ${slot.durationMinutes}m"
        }
        val body = slot.topicHint.ifBlank {
            "Samayam aayi mone! Tap to start your ${slot.durationMinutes}-minute focus block."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        if (PermissionUtils.hasNotificationPermission(context)) {
            runCatching {
                notificationManager.notify(notificationId, notification)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "study_alarm_channel"
    }
}
