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
}
