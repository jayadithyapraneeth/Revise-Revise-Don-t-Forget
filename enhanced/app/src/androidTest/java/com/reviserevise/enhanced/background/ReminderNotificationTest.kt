package com.reviserevise.enhanced.background

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.reviserevise.enhanced.data.local.EnhancedRevisionDatabase
import com.reviserevise.enhanced.data.repository.SaveTopicResult
import com.reviserevise.enhanced.data.repository.TopicRepository
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import com.reviserevise.enhanced.widget.RevisionWidgetProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Helper instrumented tests for previewing the daily reminder notification against the real app
 * database on an emulator or device.
 *
 * Run individual test methods from Android Studio using the gutter Play button:
 * 1. [insertTopicDueTodayForReminder] — inserts a topic whose Day 3 (+2) revision is due today,
 *    leaving it in the app database so your scheduled reminder time will pick it up.
 * 2. [triggerReminderNotificationPreview] — posts the daily digest notification immediately using
 *    the current due/overdue topics (requires notification permission to be granted).
 * 3. [cleanupReminderTestTopic] — removes only the `[Reminder Test] ` topic without adding it to Trash.
 */
@RunWith(AndroidJUnit4::class)
class ReminderNotificationTest {

    private fun appContext() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun insertTopicDueTodayForReminder() = runBlocking {
        val context = appContext()
        val db = EnhancedRevisionDatabase.getInstance(context)
        val repository = TopicRepository(db)
        val today = LocalDate.now()

        // Study date = 2 days ago -> Day 3 (+2) revision lands on TODAY.
        val result = repository.createTopic(
            title = TEST_TOPIC_TITLE,
            bulletPoints = "• Day 1 (+0): Studied\n• Day 3 (+2): Due today for reminder test\n• Check notification title, icon, and tap target",
            studyDate = today.minusDays(2)
        )
        assertTrue(
            result is SaveTopicResult.Success || result is SaveTopicResult.DuplicateTitle
        )

        repository.refreshOverdueStatuses(today)
        RevisionWidgetProvider.refreshAll(context)

        val inserted = repository.getAllTopics().firstOrNull { it.topic.title == TEST_TOPIC_TITLE }
        assertNotNull("Expected reminder test topic to exist in app database", inserted)
        assertTrue(
            "Expected reminder test topic to be due today",
            RevisionScheduleCalculator.isDueToday(inserted!!.schedule, today)
        )
    }

    @Test
    fun triggerReminderNotificationPreview() = runBlocking {
        val context = appContext()
        val db = EnhancedRevisionDatabase.getInstance(context)
        val repository = TopicRepository(db)
        val today = LocalDate.now()

        NotificationHelper.createChannel(context)
        repository.createTopic(
            title = TEST_TOPIC_TITLE,
            bulletPoints = "• Day 1 (+0): Studied\n• Day 3 (+2): Due today for reminder test\n• Check notification title, icon, and tap target",
            studyDate = today.minusDays(2)
        )
        repository.refreshOverdueStatuses(today)

        val allTopics = repository.getAllTopics()
        val completedTodayIds = db.scheduleDao().getCompletedTopicIdsForDate(today.toString()).toSet()
        val stats = RevisionScheduleCalculator.computeDashboardStats(
            allTopics.map { it.schedule },
            today,
            completedTodayIds
        )
        val dueTitles = allTopics
            .filter {
                RevisionScheduleCalculator.isOverdue(it.schedule, today) ||
                    RevisionScheduleCalculator.isDueToday(it.schedule, today)
            }
            .map { it.topic.title }

        assertTrue("Expected at least one due or overdue topic", dueTitles.isNotEmpty())
        NotificationHelper.showDailyDigest(
            context = context,
            dueCount = stats.dueTodayCount,
            overdueCount = stats.overdueCount,
            titles = dueTitles
        )
    }

    @Test
    fun cleanupReminderTestTopic() = runBlocking {
        val context = appContext()
        val db = EnhancedRevisionDatabase.getInstance(context)
        val topicDao = db.topicDao()
        var removed = 0

        db.withTransaction {
            val matches = topicDao.getAllWithSchedule()
                .filter { it.topic.title.startsWith(TEST_TOPIC_PREFIX) }
            for (item in matches) {
                topicDao.deleteById(item.topic.id)
                removed++
            }
        }
        RevisionWidgetProvider.refreshAll(context)
        assertTrue(removed >= 0)
    }

    companion object {
        private const val TEST_TOPIC_PREFIX = "[Reminder Test] "
        private const val TEST_TOPIC_TITLE = "${TEST_TOPIC_PREFIX}Spaced Repetition Digest"
    }
}
