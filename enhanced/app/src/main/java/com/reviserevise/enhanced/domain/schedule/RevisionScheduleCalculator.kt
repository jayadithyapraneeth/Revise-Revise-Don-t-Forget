package com.reviserevise.enhanced.domain.schedule

import com.reviserevise.enhanced.domain.model.DashboardStats
import com.reviserevise.enhanced.domain.model.RevisionSchedule
import com.reviserevise.enhanced.domain.model.RevisionStage
import com.reviserevise.enhanced.domain.model.RevisionStatus
import com.reviserevise.enhanced.domain.model.TopicRevisionBadge
import java.time.LocalDate

/**
 * Pure Kotlin spaced-repetition schedule engine (zero Android dependencies — directly unit-testable).
 *
 * Preserves the original application's exact 1-based inclusive offsets:
 * - Exposure 1 (Initial Study): Day 1 (+0 days)
 * - Exposure 2 (1st Revision):  Day 3 (+2 days)
 * - Exposure 3 (2nd Revision):  Day 7 (+6 days)
 * - Exposure 4 (3rd Revision):  Day 14 (+13 days)
 *
 * Fixes original MVP bugs:
 * - Multi-day gap rollover (handles 2+ missed days, not just yesterday)
 * - Accurate "Done today" vs "All completed" vs "Overdue" status badges
 * - Accurate daily completion counts (does not drop completed topics when computing allDone)
 */
object RevisionScheduleCalculator {

    fun createInitialSchedule(topicId: String, studyDate: LocalDate): RevisionSchedule {
        return RevisionSchedule(
            topicId = topicId,
            dateAdded = studyDate,
            firstDate = studyDate.plusDays(RevisionStage.FIRST.offsetDaysFromStudy),
            firstStatus = RevisionStatus.SCHEDULED,
            secondDate = studyDate.plusDays(RevisionStage.SECOND.offsetDaysFromStudy),
            secondStatus = RevisionStatus.SCHEDULED,
            thirdDate = studyDate.plusDays(RevisionStage.THIRD.offsetDaysFromStudy),
            thirdStatus = RevisionStatus.SCHEDULED
        )
    }

    /**
     * Marks any incomplete revision stage whose scheduled date is strictly before [today]
     * as [RevisionStatus.OVERDUE] regardless of how many days have elapsed.
     */
    fun applyOverdueRollover(schedule: RevisionSchedule, today: LocalDate): RevisionSchedule {
        return schedule.copy(
            firstStatus = if (schedule.firstStatus == RevisionStatus.SCHEDULED && schedule.firstDate.isBefore(today)) {
                RevisionStatus.OVERDUE
            } else {
                schedule.firstStatus
            },
            secondStatus = if (schedule.secondStatus == RevisionStatus.SCHEDULED && schedule.secondDate.isBefore(today)) {
                RevisionStatus.OVERDUE
            } else {
                schedule.secondStatus
            },
            thirdStatus = if (schedule.thirdStatus == RevisionStatus.SCHEDULED && schedule.thirdDate.isBefore(today)) {
                RevisionStatus.OVERDUE
            } else {
                schedule.thirdStatus
            }
        )
    }

    /**
     * Determines the active revision stage to mark complete when the user completes a review on [today].
     * Prioritizes overdue stages first (earliest missed), then any stage scheduled for [today].
     * Returns null if nothing is due or overdue.
     */
    fun nextActionableStage(schedule: RevisionSchedule, today: LocalDate): RevisionStage? {
        val normalized = applyOverdueRollover(schedule, today)
        val candidates = listOf(
            Triple(RevisionStage.FIRST, normalized.firstDate, normalized.firstStatus),
            Triple(RevisionStage.SECOND, normalized.secondDate, normalized.secondStatus),
            Triple(RevisionStage.THIRD, normalized.thirdDate, normalized.thirdStatus)
        )
        candidates.firstOrNull { (_, _, status) -> status == RevisionStatus.OVERDUE }?.let { return it.first }
        return candidates.firstOrNull { (_, date, status) ->
            status == RevisionStatus.SCHEDULED && date == today
        }?.first
    }

    /**
     * Marks the given [stage] complete. Returns null if the stage was already completed.
     */
    fun markStageComplete(schedule: RevisionSchedule, stage: RevisionStage): RevisionSchedule? {
        return when (stage) {
            RevisionStage.FIRST -> if (schedule.firstStatus == RevisionStatus.COMPLETED) null else schedule.copy(firstStatus = RevisionStatus.COMPLETED)
            RevisionStage.SECOND -> if (schedule.secondStatus == RevisionStatus.COMPLETED) null else schedule.copy(secondStatus = RevisionStatus.COMPLETED)
            RevisionStage.THIRD -> if (schedule.thirdStatus == RevisionStatus.COMPLETED) null else schedule.copy(thirdStatus = RevisionStatus.COMPLETED)
        }
    }

    fun isDueToday(schedule: RevisionSchedule, today: LocalDate): Boolean {
        return (schedule.firstDate == today && schedule.firstStatus == RevisionStatus.SCHEDULED) ||
            (schedule.secondDate == today && schedule.secondStatus == RevisionStatus.SCHEDULED) ||
            (schedule.thirdDate == today && schedule.thirdStatus == RevisionStatus.SCHEDULED)
    }

    fun isOverdue(schedule: RevisionSchedule, today: LocalDate): Boolean {
        val normalized = applyOverdueRollover(schedule, today)
        return normalized.firstStatus == RevisionStatus.OVERDUE ||
            normalized.secondStatus == RevisionStatus.OVERDUE ||
            normalized.thirdStatus == RevisionStatus.OVERDUE
    }

    fun isCompletedToday(schedule: RevisionSchedule, today: LocalDate): Boolean {
        return (schedule.firstDate == today && schedule.firstStatus == RevisionStatus.COMPLETED) ||
            (schedule.secondDate == today && schedule.secondStatus == RevisionStatus.COMPLETED) ||
            (schedule.thirdDate == today && schedule.thirdStatus == RevisionStatus.COMPLETED)
    }

    fun badgeFor(
        schedule: RevisionSchedule,
        today: LocalDate,
        completedTodayTopicIds: Set<String> = emptySet()
    ): TopicRevisionBadge {
        val normalized = applyOverdueRollover(schedule, today)
        if (isOverdue(normalized, today)) return TopicRevisionBadge.OVERDUE
        if (isDueToday(normalized, today)) return TopicRevisionBadge.DUE_TODAY
        val allCompleted = normalized.firstStatus == RevisionStatus.COMPLETED &&
            normalized.secondStatus == RevisionStatus.COMPLETED &&
            normalized.thirdStatus == RevisionStatus.COMPLETED
        if (allCompleted) return TopicRevisionBadge.ALL_COMPLETED
        if (isCompletedToday(normalized, today) || schedule.topicId in completedTodayTopicIds) {
            return TopicRevisionBadge.DONE_TODAY
        }
        return TopicRevisionBadge.UPCOMING
    }

    fun badgeLabel(badge: TopicRevisionBadge): String = when (badge) {
        TopicRevisionBadge.OVERDUE -> "Overdue"
        TopicRevisionBadge.DUE_TODAY -> "Due today"
        TopicRevisionBadge.DONE_TODAY -> "Done today"
        TopicRevisionBadge.ALL_COMPLETED -> "All revisions done"
        TopicRevisionBadge.UPCOMING -> "Upcoming"
    }

    fun computeDashboardStats(
        schedules: List<RevisionSchedule>,
        today: LocalDate,
        completedTodayTopicIds: Set<String> = emptySet()
    ): DashboardStats {
        var dueToday = 0
        var overdue = 0
        var completedToday = 0
        var addedToday = 0
        for (raw in schedules) {
            val s = applyOverdueRollover(raw, today)
            if (s.dateAdded == today) addedToday++
            if (isOverdue(s, today)) overdue++
            else if (isDueToday(s, today)) dueToday++
            if (isCompletedToday(s, today) || s.topicId in completedTodayTopicIds) completedToday++
        }
        return DashboardStats(
            dueTodayCount = dueToday,
            overdueCount = overdue,
            completedTodayCount = completedToday,
            addedTodayCount = addedToday
        )
    }

    fun isAllDoneForToday(stats: DashboardStats): Boolean {
        return stats.dueTodayCount == 0 && stats.overdueCount == 0 && stats.completedTodayCount > 0
    }

    fun stageLabel(stage: RevisionStage): String = when (stage) {
        RevisionStage.FIRST -> "Day 3 (+2) — 1st Revision"
        RevisionStage.SECOND -> "Day 7 (+6) — 2nd Revision"
        RevisionStage.THIRD -> "Day 14 (+13) — 3rd Revision"
    }

    /**
     * Earliest incomplete revision date for sorting topics by "Next Due".
     * Returns null when all three revision stages are completed.
     */
    fun nextPendingDate(schedule: RevisionSchedule): LocalDate? {
        val pending = mutableListOf<LocalDate>()
        if (schedule.firstStatus != RevisionStatus.COMPLETED) pending.add(schedule.firstDate)
        if (schedule.secondStatus != RevisionStatus.COMPLETED) pending.add(schedule.secondDate)
        if (schedule.thirdStatus != RevisionStatus.COMPLETED) pending.add(schedule.thirdDate)
        return pending.minOrNull()
    }
}
