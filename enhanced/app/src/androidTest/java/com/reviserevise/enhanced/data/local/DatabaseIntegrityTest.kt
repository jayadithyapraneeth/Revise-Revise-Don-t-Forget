package com.reviserevise.enhanced.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reviserevise.enhanced.data.backup.BackupTopicRecord
import com.reviserevise.enhanced.data.repository.SaveTopicResult
import com.reviserevise.enhanced.data.repository.TopicRepository
import com.reviserevise.enhanced.domain.model.RevisionStage
import com.reviserevise.enhanced.domain.model.RevisionStatus
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Instrumented Room integrity tests verifying the database guarantees fixed from the original MVP:
 * - Enforced foreign key ON DELETE CASCADE
 * - Friendly duplicate-title rejection
 * - Soft-delete snapshot preservation + orphaned image path return
 * - Multi-day overdue rollover persisted in SQLite
 * - Backup restore skips duplicate titles without overwriting existing notes
 */
@RunWith(AndroidJUnit4::class)
class DatabaseIntegrityTest {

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
    fun deleteTopic_cascadesScheduleAndImagesButPreservesDeletedSnapshot() = runBlocking {
        val created = repository.createTopic(
            title = "Jetpack Compose",
            bulletPoints = "Declarative UI toolkit",
            studyDate = LocalDate.of(2026, 2, 1),
            imagePaths = listOf("/data/local/topic_images/sample.jpg")
        )
        assertTrue(created is SaveTopicResult.Success)
        val id = (created as SaveTopicResult.Success).topicId

        val orphaned = repository.deleteTopicWithUndoSnapshot(id)
        assertEquals(listOf("/data/local/topic_images/sample.jpg"), orphaned)
        assertNull(db.scheduleDao().getByTopicId(id))

        val deletedRows = db.topicDao().observeDeleted().first()
        assertEquals(1, deletedRows.size)
        assertEquals("Jetpack Compose", deletedRows.first().title)
    }

    @Test
    fun createTopic_rejectsDuplicateTitleCaseInsensitively() = runBlocking {
        val first = repository.createTopic("Graphs", "BFS and DFS")
        val duplicate = repository.createTopic("graphs", "Shortest path")
        assertTrue(first is SaveTopicResult.Success)
        assertEquals(SaveTopicResult.DuplicateTitle, duplicate)
    }

    @Test
    fun refreshOverdueStatuses_marksMultiDayMissedStagesOverdue() = runBlocking {
        val studyDate = LocalDate.of(2026, 3, 1)
        val id = (repository.createTopic("Networking", "TCP vs UDP", studyDate) as SaveTopicResult.Success).topicId

        // Skip 10 days -> Day 3 (Mar 3) and Day 7 (Mar 7) must both become OVERDUE
        val changed = repository.refreshOverdueStatuses(LocalDate.of(2026, 3, 11))
        assertEquals(1, changed)

        val loaded = repository.getTopic(id)!!
        assertEquals(RevisionStatus.OVERDUE, loaded.schedule.firstStatus)
        assertEquals(RevisionStatus.OVERDUE, loaded.schedule.secondStatus)
        assertEquals(RevisionStatus.SCHEDULED, loaded.schedule.thirdStatus)

        val completedStage = repository.completeNextRevision(id, LocalDate.of(2026, 3, 11))
        assertEquals(RevisionStage.FIRST, completedStage)
    }

    @Test
    fun restoreFromBackup_skipsDuplicatesAndPreservesSchedule() = runBlocking {
        val studyDate = LocalDate.of(2026, 1, 8)
        repository.createTopic("Existing Topic", "Keep this content", studyDate)

        val records = listOf(
            BackupTopicRecord(
                id = "dup-id",
                title = "Existing Topic",
                bulletPoints = "Should not overwrite",
                createdDate = studyDate,
                summaryText = null,
                assignments = null,
                pendingTasks = null,
                subjects = null,
                schedule = RevisionScheduleCalculator.createInitialSchedule("dup-id", studyDate)
            ),
            BackupTopicRecord(
                id = "new-id",
                title = "Restored Topic",
                bulletPoints = "Imported cleanly",
                createdDate = studyDate,
                summaryText = "Short summary",
                assignments = null,
                pendingTasks = null,
                subjects = "CS",
                schedule = RevisionScheduleCalculator.createInitialSchedule("new-id", studyDate)
            )
        )

        val summary = repository.restoreFromBackup(records, today = LocalDate.of(2026, 1, 10))
        assertEquals(1, summary.restoredCount)
        assertEquals(1, summary.skippedDuplicateCount)

        val restored = repository.getTopic("new-id")!!
        assertEquals(LocalDate.of(2026, 1, 10), restored.schedule.firstDate)
        assertEquals(LocalDate.of(2026, 1, 14), restored.schedule.secondDate)
        assertEquals(LocalDate.of(2026, 1, 21), restored.schedule.thirdDate)
    }

    @Test
    fun restoreDeletedTopic_restoresOriginalScheduleAndLogsRevisionHistory() = runBlocking {
        val studyDate = LocalDate.of(2026, 2, 10)
        val id = (repository.createTopic("Coroutines", "Structured concurrency", studyDate) as SaveTopicResult.Success).topicId

        val day3 = LocalDate.of(2026, 2, 12)
        val completed = repository.completeNextRevision(id, day3)
        assertEquals(RevisionStage.FIRST, completed)
        val historyBeforeDelete = repository.observeRevisionHistory(id).first()
        assertEquals(1, historyBeforeDelete.size)
        assertEquals(RevisionStage.FIRST.name, historyBeforeDelete.first().stage)

        repository.deleteTopicWithUndoSnapshot(id)
        val deleted = repository.observeDeletedTopics().first().single()

        val restoreResult = repository.restoreDeletedTopic(deleted, today = LocalDate.of(2026, 2, 14))
        assertTrue(restoreResult is SaveTopicResult.Success)
        assertTrue(repository.observeDeletedTopics().first().isEmpty())

        val restoredTopic = repository.getTopic((restoreResult as SaveTopicResult.Success).topicId)!!
        assertEquals(studyDate, restoredTopic.schedule.dateAdded)
        assertEquals(LocalDate.of(2026, 2, 12), restoredTopic.schedule.firstDate)
        assertEquals(LocalDate.of(2026, 2, 16), restoredTopic.schedule.secondDate)
        assertEquals(LocalDate.of(2026, 2, 23), restoredTopic.schedule.thirdDate)
    }

    @Test
    fun restoreDeletedTopic_rejectsDuplicateActiveTitle() = runBlocking {
        val id = (repository.createTopic("KMP", "Kotlin Multiplatform", LocalDate.of(2026, 3, 1)) as SaveTopicResult.Success).topicId
        repository.deleteTopicWithUndoSnapshot(id)
        val deleted = repository.observeDeletedTopics().first().single()

        // Create a new active topic with the same title (different case)
        repository.createTopic("kmp", "New notes", LocalDate.of(2026, 3, 2))

        val restoreResult = repository.restoreDeletedTopic(deleted, LocalDate.of(2026, 3, 2))
        assertEquals(SaveTopicResult.DuplicateTitle, restoreResult)
        assertEquals(1, repository.observeDeletedTopics().first().size)
    }

    @Test
    fun seedDebugWidgetTestTopics_createsThreeActionableTopicsAndClearsCleanly() = runBlocking {
        val today = LocalDate.of(2026, 6, 15)
        repository.createTopic("Real User Topic", "Do not remove this", today)

        val added = repository.seedDebugWidgetTestTopics(today)
        assertEquals(3, added)

        val all = repository.getAllTopics()
        val stats = RevisionScheduleCalculator.computeDashboardStats(all.map { it.schedule }, today)
        assertEquals(1, stats.overdueCount)
        assertEquals(2, stats.dueTodayCount)

        val removed = repository.clearDebugWidgetTestTopics()
        assertEquals(3, removed)
        assertEquals(listOf("Real User Topic"), repository.getAllTopics().map { it.topic.title })
        assertTrue(repository.observeDeletedTopics().first().isEmpty())
    }

    @Test
    fun saveSummary_persistsClearsAndInvalidatesOnContentEdit() = runBlocking {
        val today = LocalDate.of(2026, 7, 1)
        val id = (repository.createTopic("HTTP/2", "Multiplexed streams", today) as SaveTopicResult.Success).topicId

        repository.saveTopicSummary(id, "• Multiplexed\n• Header compression", today)
        val saved = repository.getTopic(id)!!
        assertEquals("• Multiplexed\n• Header compression", saved.topic.summaryText)
        assertEquals(today, saved.topic.summaryUpdatedDate)

        // Editing notes invalidates stale summary automatically
        repository.updateTopic(id, "HTTP/2", "Multiplexed streams + server push")
        val afterEdit = repository.getTopic(id)!!
        assertNull(afterEdit.topic.summaryText)
        assertNull(afterEdit.topic.summaryUpdatedDate)

        // Re-save and clear explicitly
        repository.saveTopicSummary(id, "Updated summary", today)
        repository.clearTopicSummary(id)
        assertNull(repository.getTopic(id)!!.topic.summaryText)
    }

    @Test
    fun undoCompletedRevision_restoresExactPreviousStatusAndRemovesHistory() = runBlocking {
        val studyDate = LocalDate.of(2026, 7, 1)
        val today = LocalDate.of(2026, 7, 6) // Day 3 (Jul 3) is OVERDUE
        val id = (repository.createTopic("Caching", "LRU vs LFU", studyDate) as SaveTopicResult.Success).topicId

        val token = repository.completeNextRevisionWithUndo(id, today)!!
        assertEquals(RevisionStage.FIRST, token.stage)
        assertEquals(RevisionStatus.OVERDUE, token.previousStatus)
        assertEquals(RevisionStatus.COMPLETED, repository.getTopic(id)!!.schedule.firstStatus)
        assertTrue(id in repository.observeCompletedTodayTopicIds(today).first())

        assertTrue(repository.undoCompletedRevision(token, today))
        val reverted = repository.getTopic(id)!!
        assertEquals(RevisionStatus.OVERDUE, reverted.schedule.firstStatus)
        assertEquals(LocalDate.of(2026, 7, 3), reverted.schedule.firstDate)
        assertTrue(repository.observeRevisionHistory(id).first().isEmpty())
    }
}
