package com.reviserevise.enhanced.widget

import com.reviserevise.enhanced.domain.model.TopicRevisionBadge
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import java.time.LocalDate

/**
 * Pure Kotlin helpers for RevisionWidgetProvider (zero Android dependencies — unit-testable).
 */
object RevisionWidgetState {

    fun filterActionable(topics: List<TopicWithSchedule>, today: LocalDate): List<TopicWithSchedule> {
        return topics.filter {
            val badge = RevisionScheduleCalculator.badgeFor(it.schedule, today)
            badge == TopicRevisionBadge.OVERDUE || badge == TopicRevisionBadge.DUE_TODAY
        }
    }

    /**
     * Wraps any positive/negative index cleanly into `0 until size`.
     * Returns 0 when [size] is non-positive.
     */
    fun wrapIndex(rawIndex: Int, size: Int): Int {
        if (size <= 0) return 0
        return ((rawIndex % size) + size) % size
    }

    fun showNavigationControls(actionableCount: Int): Boolean = actionableCount > 1
}
