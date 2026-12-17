package com.steady.focus.feature.timetable

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.ZonedDateTime

object StudyAlarmScheduler {

    const val EXTRA_SLOT_ID = "extra_slot_id"
    const val EXTRA_ALARM_REQUEST_CODE = "extra_alarm_request_code"
    const val EXTRA_SUBJECT = "extra_subject"
    const val EXTRA_TOPIC_HINT = "extra_topic_hint"
    const val EXTRA_DIFFICULTY = "extra_difficulty"
    const val EXTRA_HOUR24 = "extra_hour24"
    const val EXTRA_MINUTE = "extra_minute"
    const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
    const val EXTRA_AUTO_STRICT_MODE = "extra_auto_strict_mode"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    private const val SNOOZE_CODE_OFFSET = 500_000

    fun canScheduleExact(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleSlot(context: Context, slot: StudyScheduleSlot) {
        if (!slot.enabled) {
            cancelSlot(context, slot)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAtMillis = slot.nextTriggerAfter(ZonedDateTime.now())
            .toInstant()
            .toEpochMilli()
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            slot = slot,
            requestCode = slot.alarmRequestCode,
            isSnooze = false
        )
        scheduleExactOrFallback(alarmManager, triggerAtMillis, pendingIntent)
    }

    fun scheduleSnooze(context: Context, slot: StudyScheduleSlot, snoozeMinutes: Int = 10) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAtMillis = System.currentTimeMillis() + snoozeMinutes.coerceAtLeast(1) * 60_000L
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            slot = slot,
            requestCode = snoozeRequestCode(slot.alarmRequestCode),
            isSnooze = true
        )
        scheduleExactOrFallback(alarmManager, triggerAtMillis, pendingIntent)
    }

    fun cancelSlot(context: Context, slot: StudyScheduleSlot) {
        cancelByRequestCode(context, slot.alarmRequestCode)
        cancelByRequestCode(context, snoozeRequestCode(slot.alarmRequestCode))
    }

    fun cancelByRequestCode(context: Context, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, StudyAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun syncAll(context: Context, slots: List<StudyScheduleSlot>) {
        slots.forEach { slot ->
            if (slot.enabled) {
                scheduleSlot(context, slot)
            } else {
                cancelSlot(context, slot)
            }
        }
    }

    private fun snoozeRequestCode(baseRequestCode: Int): Int {
        return baseRequestCode + SNOOZE_CODE_OFFSET
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        slot: StudyScheduleSlot,
        requestCode: Int,
        isSnooze: Boolean
    ): PendingIntent {
        val intent = Intent(context, StudyAlarmReceiver::class.java).apply {
            putExtra(EXTRA_SLOT_ID, slot.id)
            putExtra(EXTRA_ALARM_REQUEST_CODE, slot.alarmRequestCode)
            putExtra(EXTRA_SUBJECT, slot.subject)
            putExtra(EXTRA_TOPIC_HINT, slot.topicHint)
            putExtra(EXTRA_DIFFICULTY, slot.difficulty.name)
            putExtra(EXTRA_HOUR24, slot.hour24)
            putExtra(EXTRA_MINUTE, slot.minute)
            putExtra(EXTRA_DURATION_MINUTES, slot.durationMinutes)
            putExtra(EXTRA_AUTO_STRICT_MODE, slot.autoStrictMode)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleExactOrFallback(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Fall through to inexact allow-while-idle
            }
        }
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }
}
