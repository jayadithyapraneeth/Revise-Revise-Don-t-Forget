package com.reviserevise.enhanced.widget

import com.reviserevise.enhanced.domain.model.TopicRevisionBadge
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import java.time.LocalDate

enum class WidgetMode {
    DUE,
    PINNED
}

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

    fun filterPinned(topics: List<TopicWithSchedule>, pinnedIds: Set<String>): List<TopicWithSchedule> {
        if (pinnedIds.isEmpty()) return emptyList()
        return topics
            .filter { it.topic.id in pinnedIds }
            .sortedBy { it.topic.title.lowercase() }
    }

    /**
     * Text-only copy payload scoped strictly to user-added topic content (never includes AI summary).
     */
    fun formatCopyText(item: TopicWithSchedule): String {
        return "${item.topic.title.trim()}\n\n${item.topic.bulletPoints.trim()}"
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
