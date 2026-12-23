package com.reviserevise.enhanced.widget

import com.reviserevise.enhanced.domain.model.RevisionStage
import com.reviserevise.enhanced.domain.model.SummaryStatus
import com.reviserevise.enhanced.domain.model.Topic
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RevisionWidgetStateTest {

    private fun makeItem(id: String, studyDate: LocalDate): TopicWithSchedule {
        val schedule = RevisionScheduleCalculator.createInitialSchedule(id, studyDate)
        return TopicWithSchedule(
            topic = Topic(
                id = id,
                title = "Topic $id",
                bulletPoints = "Notes for $id",
                createdDate = studyDate,
                summaryText = null,
                assignments = null,
                pendingTasks = null,
                subjects = null,
                summaryStatus = SummaryStatus.NONE,
                summaryUpdatedDate = null,
                contentHash = id.hashCode()
            ),
            schedule = schedule
        )
    }

    @Test
    fun filterActionable_keepsOnlyOverdueAndDueTodayIncompleteTopics() {
        val today = LocalDate.of(2026, 4, 10)
        val overdue = makeItem("overdue", LocalDate.of(2026, 4, 5)) // Day 3 was Apr 7
        val dueToday = makeItem("dueToday", LocalDate.of(2026, 4, 8)) // Day 3 is Apr 10
        val upcoming = makeItem("upcoming", today) // Day 3 is Apr 12
        val doneTodayRaw = makeItem("doneToday", LocalDate.of(2026, 4, 8))
        val doneToday = doneTodayRaw.copy(
            schedule = RevisionScheduleCalculator.markStageComplete(doneTodayRaw.schedule, RevisionStage.FIRST)!!
        )

        val result = RevisionWidgetState.filterActionable(
            listOf(overdue, dueToday, upcoming, doneToday),
            today
        )
        assertEquals(listOf("overdue", "dueToday"), result.map { it.topic.id })
    }

    @Test
    fun wrapIndex_handlesZeroNegativeAndOverflow() {
        assertEquals(0, RevisionWidgetState.wrapIndex(5, 0))
        assertEquals(0, RevisionWidgetState.wrapIndex(0, 3))
        assertEquals(2, RevisionWidgetState.wrapIndex(-1, 3))
        assertEquals(1, RevisionWidgetState.wrapIndex(4, 3))
        assertEquals(2, RevisionWidgetState.wrapIndex(-4, 3))
    }

    @Test
    fun showNavigationControls_onlyWhenMultipleActionableItems() {
        assertFalse(RevisionWidgetState.showNavigationControls(0))
        assertFalse(RevisionWidgetState.showNavigationControls(1))
        assertTrue(RevisionWidgetState.showNavigationControls(2))
    }
}
