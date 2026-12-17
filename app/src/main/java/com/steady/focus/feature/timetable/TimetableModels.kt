package com.steady.focus.feature.timetable

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

@Serializable
enum class SubjectDifficulty(
    val label: String,
    val sortRank: Int,
    val defaultDurationMinutes: Int
) {
    HARD("HARD", 0, 60),
    MEDIUM("MEDIUM", 1, 45),
    EASY("EASY", 2, 25)
}

@Serializable
enum class TimetableSortMode {
    HARD_TO_EASY,
    BY_TIME
}

@Serializable
data class StudyScheduleSlot(
    val id: String = UUID.randomUUID().toString(),
    val alarmRequestCode: Int = abs(UUID.randomUUID().hashCode()).coerceAtLeast(1000),
    val subject: String,
    val topicHint: String = "",
    val difficulty: SubjectDifficulty = SubjectDifficulty.HARD,
    val hour24: Int = 18,
    val minute: Int = 30,
    val durationMinutes: Int = difficulty.defaultDurationMinutes,
    val daysOfWeek: List<Int> = emptyList(), // 1=Mon..7=Sun; empty = Daily
    val enabled: Boolean = true,
    val autoStrictMode: Boolean = false
) {
    fun formattedTime(): String {
        val time = LocalTime.of(hour24.coerceIn(0, 23), minute.coerceIn(0, 59))
        return time.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US))
    }

    fun formattedDays(): String {
        val clean = daysOfWeek.filter { it in 1..7 }.distinct().sorted()
        if (clean.isEmpty() || clean.size == 7) return "Daily"
        if (clean == listOf(1, 2, 3, 4, 5)) return "Mon–Fri"
        if (clean == listOf(6, 7)) return "Weekends"
        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        return clean.joinToString(", ") { names[it - 1] }
    }

    fun nextTriggerAfter(now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
        val activeDays = daysOfWeek.filter { it in 1..7 }.distinct().ifEmpty { (1..7).toList() }
        val targetTime = LocalTime.of(hour24.coerceIn(0, 23), minute.coerceIn(0, 59))
        for (offsetDays in 0L..7L) {
            val candidateDate = now.toLocalDate().plusDays(offsetDays)
            if (candidateDate.dayOfWeek.value in activeDays) {
                val candidate = ZonedDateTime.of(candidateDate, targetTime, now.zone)
                if (candidate.isAfter(now)) {
                    return candidate
                }
            }
        }
        return ZonedDateTime.of(now.toLocalDate().plusDays(1), targetTime, now.zone)
    }

    companion object {
        fun sampleEveningPlan(): List<StudyScheduleSlot> = listOf(
            StudyScheduleSlot(
                subject = "Accountancy",
                topicHint = "Hard problems & ledger balance first",
                difficulty = SubjectDifficulty.HARD,
                hour24 = 18,
                minute = 30,
                durationMinutes = 45,
                autoStrictMode = true
            ),
            StudyScheduleSlot(
                subject = "Economics",
                topicHint = "Diagrams & key concepts",
                difficulty = SubjectDifficulty.MEDIUM,
                hour24 = 19,
                minute = 30,
                durationMinutes = 35
            ),
            StudyScheduleSlot(
                subject = "English",
                topicHint = "Quick revision & summaries",
                difficulty = SubjectDifficulty.EASY,
                hour24 = 20,
                minute = 30,
                durationMinutes = 25
            )
        )
    }
}

data class NextSchedulePreview(
    val slot: StudyScheduleSlot,
    val triggerAt: ZonedDateTime,
    val countdownLabel: String
)

object TimetableSortHelper {
    fun sort(slots: List<StudyScheduleSlot>, mode: TimetableSortMode): List<StudyScheduleSlot> {
        return when (mode) {
            TimetableSortMode.HARD_TO_EASY -> slots.sortedWith(
                compareBy<StudyScheduleSlot> { it.difficulty.sortRank }
                    .thenBy { it.hour24 * 60 + it.minute }
            )
            TimetableSortMode.BY_TIME -> slots.sortedWith(
                compareBy<StudyScheduleSlot> { it.hour24 * 60 + it.minute }
                    .thenBy { it.difficulty.sortRank }
            )
        }
    }

    fun findNextUpcoming(
        slots: List<StudyScheduleSlot>,
        now: ZonedDateTime = ZonedDateTime.now()
    ): NextSchedulePreview? {
        val enabled = slots.filter { it.enabled }
        if (enabled.isEmpty()) return null
        val best = enabled
            .map { it to it.nextTriggerAfter(now) }
            .minByOrNull { it.second.toInstant().toEpochMilli() }
            ?: return null

        val minutesUntil = Duration.between(now, best.second).toMinutes().coerceAtLeast(1L)
        val hours = minutesUntil / 60L
        val mins = minutesUntil % 60L
        val countdown = when {
            hours >= 24L -> "in ${hours / 24L}d ${hours % 24L}h"
            hours > 0L -> "in ${hours}h ${mins}m"
            else -> "in ${mins}m"
        }
        return NextSchedulePreview(
            slot = best.first,
            triggerAt = best.second,
            countdownLabel = countdown
        )
    }

    fun dayLabels(): List<Pair<Int, String>> = listOf(
        DayOfWeek.MONDAY.value to "M",
        DayOfWeek.TUESDAY.value to "T",
        DayOfWeek.WEDNESDAY.value to "W",
        DayOfWeek.THURSDAY.value to "T",
        DayOfWeek.FRIDAY.value to "F",
        DayOfWeek.SATURDAY.value to "S",
        DayOfWeek.SUNDAY.value to "S"
    )
}
