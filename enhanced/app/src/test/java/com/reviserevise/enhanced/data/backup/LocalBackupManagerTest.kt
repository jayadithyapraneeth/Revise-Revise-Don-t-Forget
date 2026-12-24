package com.reviserevise.enhanced.data.backup

import com.reviserevise.enhanced.domain.model.RevisionStatus
import com.reviserevise.enhanced.domain.model.SummaryStatus
import com.reviserevise.enhanced.domain.model.Topic
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LocalBackupManagerTest {

    @Test
    fun serializeAndParse_roundTripsTopicAndExactSchedule() {
        val studyDate = LocalDate.of(2026, 4, 1)
        val schedule = RevisionScheduleCalculator.createInitialSchedule("topic-1", studyDate)
            .copy(firstStatus = RevisionStatus.COMPLETED)
        val topic = Topic(
            id = "topic-1",
            title = "SQLite Foreign Keys",
            bulletPoints = "Enable PRAGMA foreign_keys = ON.",
            createdDate = studyDate,
            summaryText = "Foreign keys keep relational tables consistent.",
            assignments = null,
            pendingTasks = "Add migration test",
            subjects = "Databases",
            summaryStatus = SummaryStatus.READY,
            summaryUpdatedDate = studyDate,
            contentHash = 42
        )

        val json = LocalBackupManager.serializeToJson(
            listOf(TopicWithSchedule(topic, schedule)),
            exportedAtIsoDate = "2026-04-03"
        )
        val parsed = LocalBackupManager.parseFromJson(json)
        assertTrue(parsed is ParseBackupResult.Success)
        val success = parsed as ParseBackupResult.Success
        assertEquals("2026-04-03", success.exportedAt)
        assertEquals(1, success.records.size)

        val record = success.records.first()
        assertEquals("SQLite Foreign Keys", record.title)
        assertEquals(LocalDate.of(2026, 4, 3), record.schedule.firstDate)
        assertEquals(RevisionStatus.COMPLETED, record.schedule.firstStatus)
        assertEquals(LocalDate.of(2026, 4, 7), record.schedule.secondDate)
        assertEquals(LocalDate.of(2026, 4, 14), record.schedule.thirdDate)
        assertEquals("Databases", record.subjects)
    }

    @Test
    fun parseFromJson_rejectsUnsupportedVersion() {
        val bad = """{"formatVersion":99,"exportedAt":"2026-04-03","topics":[]}"""
        val result = LocalBackupManager.parseFromJson(bad)
        assertTrue(result is ParseBackupResult.Error)
        assertTrue((result as ParseBackupResult.Error).message.contains("Unsupported backup version"))
    }

    @Test
    fun parseFromJson_rejectsCorruptJson() {
        val result = LocalBackupManager.parseFromJson("{not-valid-json")
        assertTrue(result is ParseBackupResult.Error)
    }

    @Test
    fun parseFromJson_rejectsTopicMissingNotes() {
        val missingNotes = """
            {
              "formatVersion": 1,
              "exportedAt": "2026-04-03",
              "topics": [{"id":"1","title":"No body","bulletPoints":"","createdDate":"2026-04-01","schedule":{}}]
            }
        """.trimIndent()
        val result = LocalBackupManager.parseFromJson(missingNotes)
        assertTrue(result is ParseBackupResult.Error)
    }

    @Test
    fun parseFromJson_rejectsInvalidDateWithClearTopicMessage() {
        val badDate = """
            {
              "formatVersion": 1,
              "exportedAt": "2026-04-03",
              "topics": [{
                "id": "1",
                "title": "Bad Date Topic",
                "bulletPoints": "Some notes",
                "createdDate": "not-a-date",
                "schedule": {
                  "dateAdded": "2026-04-01",
                  "firstDate": "2026-04-03",
                  "firstStatus": "SCHEDULED",
                  "secondDate": "2026-04-07",
                  "secondStatus": "SCHEDULED",
                  "thirdDate": "2026-04-14",
                  "thirdStatus": "SCHEDULED"
                }
              }]
            }
        """.trimIndent()
        val result = LocalBackupManager.parseFromJson(badDate)
        assertTrue(result is ParseBackupResult.Error)
        assertTrue((result as ParseBackupResult.Error).message.contains("Bad Date Topic"))
    }
}
