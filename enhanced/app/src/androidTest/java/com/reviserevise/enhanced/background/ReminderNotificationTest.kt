package com.reviserevise.enhanced.background

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reviserevise.enhanced.data.local.EnhancedRevisionDatabase
import com.reviserevise.enhanced.data.repository.SaveTopicResult
import com.reviserevise.enhanced.data.repository.TopicRepository
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Self-contained instrumented test for reminder digest eligibility using an in-memory Room DB.
 *
 * IMPORTANT: Android Gradle Plugin automatically uninstalls the app APK after any `androidTest`
 * finishes, so do NOT use instrumented tests to seed manual data into your installed app.
 * To preview the reminder notification or insert due topics on your phone without uninstalling
 * the app, use **Settings → Debug Testing (Debug Builds Only)** inside the running debug app.
 */
@RunWith(AndroidJUnit4::class)
class ReminderNotificationTest {

    private lateinit var db: EnhancedRevisionDatabase
    private lateinit var repository: TopicRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, EnhancedRevisionDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TopicRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun dueTodayTopic_isIncludedInReminderDigestStatsAndExcludedAfterCompletion() = runBlocking {
        val today = LocalDate.of(2026, 12, 23)
        // Study date = 2 days ago -> Day 3 (+2) revision lands on today.
        val created = repository.createTopic(
            title = "Spaced Repetition Digest",
            bulletPoints = "• Day 1 (+0): Studied\n• Day 3 (+2): Due today",
            studyDate = today.minusDays(2)
        )
        assertTrue(created is SaveTopicResult.Success)
        val id = (created as SaveTopicResult.Success).topicId

        repository.refreshOverdueStatuses(today)
        val before = repository.getAllTopics()
        val beforeStats = RevisionScheduleCalculator.computeDashboardStats(
            before.map { it.schedule },
            today,
            db.scheduleDao().getCompletedTopicIdsForDate(today.toString()).toSet()
        )
        assertEquals(1, beforeStats.dueTodayCount)
        assertEquals(0, beforeStats.overdueCount)

        repository.completeNextRevision(id, today)
        val after = repository.getAllTopics()
        val afterStats = RevisionScheduleCalculator.computeDashboardStats(
            after.map { it.schedule },
            today,
            db.scheduleDao().getCompletedTopicIdsForDate(today.toString()).toSet()
        )
        assertEquals(0, afterStats.dueTodayCount)
        assertEquals(1, afterStats.completedTodayCount)
    }
}
