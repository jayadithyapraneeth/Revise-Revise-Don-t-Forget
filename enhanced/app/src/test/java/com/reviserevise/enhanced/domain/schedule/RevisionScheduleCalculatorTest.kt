package com.reviserevise.enhanced.domain.schedule

import com.reviserevise.enhanced.domain.model.RevisionStage
import com.reviserevise.enhanced.domain.model.RevisionStatus
import com.reviserevise.enhanced.domain.model.TopicRevisionBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RevisionScheduleCalculatorTest {

    @Test
    fun createInitialSchedule_usesPreservedInclusiveOffsets() {
        val studyDate = LocalDate.of(2026, 1, 8)
        val schedule = RevisionScheduleCalculator.createInitialSchedule("t1", studyDate)

        // Matches original MVP: 8th + 2 = 10th (Day 3), +4 = 14th (Day 7), +7 = 21st (Day 14)
        assertEquals(studyDate, schedule.dateAdded)
        assertEquals(LocalDate.of(2026, 1, 10), schedule.firstDate)
        assertEquals(LocalDate.of(2026, 1, 14), schedule.secondDate)
        assertEquals(LocalDate.of(2026, 1, 21), schedule.thirdDate)
        assertEquals(RevisionStatus.SCHEDULED, schedule.firstStatus)
        assertEquals(RevisionStatus.SCHEDULED, schedule.secondStatus)
        assertEquals(RevisionStatus.SCHEDULED, schedule.thirdStatus)
    }

    @Test
    fun createInitialSchedule_handlesLeapYearAndYearBoundary() {
        val leapStart = LocalDate.of(2028, 2, 28)
        val leapSchedule = RevisionScheduleCalculator.createInitialSchedule("leap", leapStart)
        assertEquals(LocalDate.of(2028, 3, 1), leapSchedule.firstDate)

        val yearEnd = LocalDate.of(2026, 12, 30)
        val yearSchedule = RevisionScheduleCalculator.createInitialSchedule("ye", yearEnd)
        assertEquals(LocalDate.of(2027, 1, 1), yearSchedule.firstDate)
        assertEquals(LocalDate.of(2027, 1, 5), yearSchedule.secondDate)
        assertEquals(LocalDate.of(2027, 1, 12), yearSchedule.thirdDate)
    }

    @Test
    fun applyOverdueRollover_catchesMultiDayGap() {
        val schedule = RevisionScheduleCalculator.createInitialSchedule("t2", LocalDate.of(2026, 3, 1))
        // User opens app 10 days later (Day 3 and Day 7 are both overdue, Day 14 still future)
        val today = LocalDate.of(2026, 3, 11)
        val updated = RevisionScheduleCalculator.applyOverdueRollover(schedule, today)

        assertEquals(RevisionStatus.OVERDUE, updated.firstStatus)
        assertEquals(RevisionStatus.OVERDUE, updated.secondStatus)
        assertEquals(RevisionStatus.SCHEDULED, updated.thirdStatus)
        assertEquals(RevisionStage.FIRST, RevisionScheduleCalculator.nextActionableStage(updated, today))
    }

    @Test
    fun badgeAndStats_reportDoneTodayAccurately() {
        val studyDate = LocalDate.of(2026, 5, 1)
        val day3 = studyDate.plusDays(2)
        val schedule = RevisionScheduleCalculator.createInitialSchedule("t3", studyDate)

        assertEquals(TopicRevisionBadge.DUE_TODAY, RevisionScheduleCalculator.badgeFor(schedule, day3))

        val completed = RevisionScheduleCalculator.markStageComplete(schedule, RevisionStage.FIRST)
        assertNotNull(completed)
        assertEquals(TopicRevisionBadge.DONE_TODAY, RevisionScheduleCalculator.badgeFor(completed!!, day3))
        assertEquals("Done today", RevisionScheduleCalculator.badgeLabel(TopicRevisionBadge.DONE_TODAY))

        val stats = RevisionScheduleCalculator.computeDashboardStats(listOf(completed), day3)
        assertEquals(0, stats.dueTodayCount)
        assertEquals(0, stats.overdueCount)
        assertEquals(1, stats.completedTodayCount)
        assertTrue(RevisionScheduleCalculator.isAllDoneForToday(stats))
    }

    @Test
    fun markStageComplete_returnsNullWhenAlreadyCompleted() {
        val schedule = RevisionScheduleCalculator.createInitialSchedule("t4", LocalDate.of(2026, 6, 1))
        val once = RevisionScheduleCalculator.markStageComplete(schedule, RevisionStage.FIRST)!!
        assertNull(RevisionScheduleCalculator.markStageComplete(once, RevisionStage.FIRST))
        assertFalse(RevisionScheduleCalculator.isDueToday(once, LocalDate.of(2026, 6, 3)))
    }

    @Test
    fun nextPendingDate_returnsEarliestIncompleteDateOrNull() {
        val schedule = RevisionScheduleCalculator.createInitialSchedule("t5", LocalDate.of(2026, 7, 1))
        assertEquals(LocalDate.of(2026, 7, 3), RevisionScheduleCalculator.nextPendingDate(schedule))

        val afterFirst = RevisionScheduleCalculator.markStageComplete(schedule, RevisionStage.FIRST)!!
        assertEquals(LocalDate.of(2026, 7, 7), RevisionScheduleCalculator.nextPendingDate(afterFirst))

        val afterSecond = RevisionScheduleCalculator.markStageComplete(afterFirst, RevisionStage.SECOND)!!
        assertEquals(LocalDate.of(2026, 7, 14), RevisionScheduleCalculator.nextPendingDate(afterSecond))

        val allDone = RevisionScheduleCalculator.markStageComplete(afterSecond, RevisionStage.THIRD)!!
        assertNull(RevisionScheduleCalculator.nextPendingDate(allDone))
    }

    @Test
    fun overdueCompletionToday_countsAsDoneTodayWhenIncludedInCompletedIds() {
        val studyDate = LocalDate.of(2026, 8, 1)
        val today = LocalDate.of(2026, 8, 6) // Day 3 was Aug 3 (overdue by 3 days)
        val schedule = RevisionScheduleCalculator.createInitialSchedule("t6", studyDate)
        val rolled = RevisionScheduleCalculator.applyOverdueRollover(schedule, today)
        val completed = RevisionScheduleCalculator.markStageComplete(rolled, RevisionStage.FIRST)!!

        // Without history IDs, scheduled date != today so Done Today would be missed
        assertEquals(0, RevisionScheduleCalculator.computeDashboardStats(listOf(completed), today).completedTodayCount)

        // With revision history ID for today, badge and stats accurately show Done Today
        val ids = setOf("t6")
        assertEquals(TopicRevisionBadge.DONE_TODAY, RevisionScheduleCalculator.badgeFor(completed, today, ids))
        val stats = RevisionScheduleCalculator.computeDashboardStats(listOf(completed), today, ids)
        assertEquals(1, stats.completedTodayCount)
        assertTrue(RevisionScheduleCalculator.isAllDoneForToday(stats))
    }
}
