package com.reviserevise.enhanced.background

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class DailyRevisionWorkerTest {

    @Test
    fun computeInitialDelayMinutes_beforeTargetHourSchedulesSameDay() {
        val now = LocalDateTime.of(2026, 5, 1, 6, 30)
        assertEquals(90L, DailyRevisionWorker.computeInitialDelayMinutes(now, reminderHour = 8))
    }

    @Test
    fun computeInitialDelayMinutes_atOrAfterTargetHourSchedulesNextDay() {
        val exact = LocalDateTime.of(2026, 5, 1, 8, 0)
        assertEquals(24L * 60L, DailyRevisionWorker.computeInitialDelayMinutes(exact, reminderHour = 8))

        val later = LocalDateTime.of(2026, 5, 1, 9, 15)
        assertEquals((22L * 60L) + 45L, DailyRevisionWorker.computeInitialDelayMinutes(later, reminderHour = 8))
    }

    @Test
    fun computeInitialDelayMinutes_handlesLateNightAndClampsInvalidHours() {
        val late = LocalDateTime.of(2026, 5, 1, 23, 59)
        assertEquals(481L, DailyRevisionWorker.computeInitialDelayMinutes(late, reminderHour = 8))

        // Out-of-range hours clamp safely to 0..23 instead of throwing DateTimeException
        assertEquals(1L, DailyRevisionWorker.computeInitialDelayMinutes(late, reminderHour = -5))
        assertEquals((23L * 60L) + 1L, DailyRevisionWorker.computeInitialDelayMinutes(late, reminderHour = 29))
    }

    @Test
    fun computeInitialDelayMinutes_supportsMinutesAndClampsInvalidMinutes() {
        val now = LocalDateTime.of(2026, 5, 1, 6, 30)
        assertEquals(135L, DailyRevisionWorker.computeInitialDelayMinutes(now, reminderHour = 8, reminderMinute = 45))

        val sameMinute = LocalDateTime.of(2026, 5, 1, 8, 45)
        assertEquals(24L * 60L, DailyRevisionWorker.computeInitialDelayMinutes(sameMinute, reminderHour = 8, reminderMinute = 45))

        val oneMinPast = LocalDateTime.of(2026, 5, 1, 8, 46)
        assertEquals((23L * 60L) + 59L, DailyRevisionWorker.computeInitialDelayMinutes(oneMinPast, reminderHour = 8, reminderMinute = 45))

        // Invalid minutes clamp safely to 0..59
        assertEquals(90L, DailyRevisionWorker.computeInitialDelayMinutes(now, reminderHour = 8, reminderMinute = -10))
        assertEquals(149L, DailyRevisionWorker.computeInitialDelayMinutes(now, reminderHour = 8, reminderMinute = 95))
    }

    @Test
    fun computeInitialDelaySeconds_preservesSubMinutePrecision() {
        val now = LocalDateTime.of(2026, 5, 1, 20, 9, 45)
        assertEquals(75L, DailyRevisionWorker.computeInitialDelaySeconds(now, reminderHour = 20, reminderMinute = 11))

        val exactSecond = LocalDateTime.of(2026, 5, 1, 20, 11, 0)
        assertEquals(24L * 60L * 60L, DailyRevisionWorker.computeInitialDelaySeconds(exactSecond, reminderHour = 20, reminderMinute = 11))
    }
}
