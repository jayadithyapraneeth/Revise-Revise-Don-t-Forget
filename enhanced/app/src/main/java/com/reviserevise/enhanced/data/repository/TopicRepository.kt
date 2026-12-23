package com.reviserevise.enhanced.data.repository

import androidx.room.withTransaction
import com.reviserevise.enhanced.data.backup.BackupTopicRecord
import com.reviserevise.enhanced.data.backup.RestoreSummary
import com.reviserevise.enhanced.data.local.DailyStatsEntity
import com.reviserevise.enhanced.data.local.DeletedTopicEntity
import com.reviserevise.enhanced.data.local.EnhancedRevisionDatabase
import com.reviserevise.enhanced.data.local.RevisionHistoryEntity
import com.reviserevise.enhanced.data.local.RevisionScheduleEntity
import com.reviserevise.enhanced.data.local.TopicAggregate
import com.reviserevise.enhanced.data.local.TopicEntity
import com.reviserevise.enhanced.data.local.TopicImageEntity
import com.reviserevise.enhanced.domain.model.RevisionSchedule
import com.reviserevise.enhanced.domain.model.RevisionStage
import com.reviserevise.enhanced.domain.model.RevisionStatus
import com.reviserevise.enhanced.domain.model.SummaryStatus
import com.reviserevise.enhanced.domain.model.Topic
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID

sealed class SaveTopicResult {
    data class Success(val topicId: String) : SaveTopicResult()
    data object EmptyFields : SaveTopicResult()
    data object DuplicateTitle : SaveTopicResult()
}

class TopicRepository(
    private val database: EnhancedRevisionDatabase
) {
    private val topicDao = database.topicDao()
    private val scheduleDao = database.scheduleDao()
    private val statsDao = database.statsDao()

    fun observeAllTopics(): Flow<List<TopicWithSchedule>> {
        return topicDao.observeAllWithSchedule().map { list -> list.map { it.toDomain() } }
    }

    suspend fun getAllTopics(): List<TopicWithSchedule> {
        return topicDao.getAllWithSchedule().map { it.toDomain() }
    }

    suspend fun getTopic(topicId: String): TopicWithSchedule? {
        return topicDao.getByIdWithSchedule(topicId)?.toDomain()
    }

    fun observeRevisionHistory(topicId: String): Flow<List<RevisionHistoryEntity>> {
        return scheduleDao.observeHistoryForTopic(topicId)
    }

    fun observeDeletedTopics(): Flow<List<DeletedTopicEntity>> {
        return topicDao.observeDeleted()
    }

    suspend fun createTopic(
        title: String,
        bulletPoints: String,
        studyDate: LocalDate = LocalDate.now(),
        imagePaths: List<String> = emptyList()
    ): SaveTopicResult {
        val cleanTitle = title.trim()
        val cleanPoints = bulletPoints.trim()
        if (cleanTitle.isEmpty() || cleanPoints.isEmpty()) return SaveTopicResult.EmptyFields
        if (topicDao.findByTitle(cleanTitle) != null) return SaveTopicResult.DuplicateTitle

        val topicId = UUID.randomUUID().toString()
        val hash = computeHash(cleanTitle, cleanPoints)
        val schedule = RevisionScheduleCalculator.createInitialSchedule(topicId, studyDate)

        database.withTransaction {
            topicDao.insert(
                TopicEntity(
                    id = topicId,
                    title = cleanTitle,
                    bulletPoints = cleanPoints,
                    createdDate = studyDate.toString(),
                    contentHash = hash
                )
            )
            scheduleDao.upsert(schedule.toEntity())
            if (imagePaths.isNotEmpty()) {
                val now = System.currentTimeMillis()
                topicDao.insertImages(imagePaths.map { TopicImageEntity(topicId = topicId, filePath = it, createdAtMs = now) })
            }
        }
        return SaveTopicResult.Success(topicId)
    }

    suspend fun updateTopic(
        topicId: String,
        title: String,
        bulletPoints: String,
        imagePaths: List<String>? = null
    ): SaveTopicResult {
        val cleanTitle = title.trim()
        val cleanPoints = bulletPoints.trim()
        if (cleanTitle.isEmpty() || cleanPoints.isEmpty()) return SaveTopicResult.EmptyFields

        val existing = topicDao.getByIdWithSchedule(topicId) ?: return SaveTopicResult.EmptyFields
        val conflicting = topicDao.findByTitle(cleanTitle)
        if (conflicting != null && conflicting.id != topicId) return SaveTopicResult.DuplicateTitle

        val newHash = computeHash(cleanTitle, cleanPoints)
        val contentChanged = newHash != existing.topic.contentHash

        database.withTransaction {
            topicDao.update(
                existing.topic.copy(
                    title = cleanTitle,
                    bulletPoints = cleanPoints,
                    contentHash = newHash,
                    summaryStatus = if (contentChanged) SummaryStatus.NONE.name else existing.topic.summaryStatus
                )
            )
            if (imagePaths != null) {
                topicDao.deleteImagesForTopic(topicId)
                if (imagePaths.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    topicDao.insertImages(imagePaths.map { TopicImageEntity(topicId = topicId, filePath = it, createdAtMs = now) })
                }
            }
        }
        return SaveTopicResult.Success(topicId)
    }

    /**
     * Moves topic text into deleted_topics for recovery and deletes the active record.
     * Returns attached image file paths so the caller can remove them from disk safely.
     */
    suspend fun deleteTopicWithUndoSnapshot(topicId: String): List<String> {
        var orphanedPaths: List<String> = emptyList()
        database.withTransaction {
            val existing = topicDao.getByIdWithSchedule(topicId) ?: return@withTransaction
            orphanedPaths = existing.images.map { it.filePath }
            topicDao.insertDeleted(
                DeletedTopicEntity(
                    id = existing.topic.id,
                    title = existing.topic.title,
                    bulletPoints = existing.topic.bulletPoints,
                    createdDate = existing.topic.createdDate,
                    deletedAtMs = System.currentTimeMillis()
                )
            )
            topicDao.deleteById(topicId)
        }
        return orphanedPaths
    }

    /**
     * Restores a soft-deleted topic back into active topics with its original Day 1 / 3 / 7 / 14 schedule
     * derived from its saved createdDate. Returns DuplicateTitle if an active topic already uses that title.
     */
    suspend fun restoreDeletedTopic(
        deleted: DeletedTopicEntity,
        today: LocalDate = LocalDate.now()
    ): SaveTopicResult {
        val cleanTitle = deleted.title.trim()
        val cleanPoints = deleted.bulletPoints.trim()
        if (cleanTitle.isEmpty() || cleanPoints.isEmpty()) return SaveTopicResult.EmptyFields
        if (topicDao.findByTitle(cleanTitle) != null) return SaveTopicResult.DuplicateTitle

        val studyDate = runCatching { LocalDate.parse(deleted.createdDate) }.getOrDefault(today)
        val restoredId = if (topicDao.getByIdWithSchedule(deleted.id) != null) {
            UUID.randomUUID().toString()
        } else {
            deleted.id
        }
        val schedule = RevisionScheduleCalculator.createInitialSchedule(restoredId, studyDate)

        database.withTransaction {
            topicDao.insert(
                TopicEntity(
                    id = restoredId,
                    title = cleanTitle,
                    bulletPoints = cleanPoints,
                    createdDate = studyDate.toString(),
                    contentHash = computeHash(cleanTitle, cleanPoints)
                )
            )
            scheduleDao.upsert(schedule.toEntity())
            topicDao.removeFromDeleted(deleted.id)
        }
        refreshOverdueStatuses(today)
        return SaveTopicResult.Success(restoredId)
    }

    suspend fun permanentlyDeleteFromTrash(topicId: String) {
        topicDao.removeFromDeleted(topicId)
    }

    /**
     * Restores validated backup records inside one transaction, skipping duplicate titles
     * so existing local notes are never silently overwritten.
     */
    suspend fun restoreFromBackup(
        records: List<BackupTopicRecord>,
        today: LocalDate = LocalDate.now()
    ): RestoreSummary {
        var restored = 0
        var skipped = 0
        database.withTransaction {
            for (record in records) {
                if (topicDao.findByTitle(record.title) != null) {
                    skipped++
                    continue
                }
                val idToUse = if (topicDao.getByIdWithSchedule(record.id) != null) {
                    UUID.randomUUID().toString()
                } else {
                    record.id
                }
                topicDao.insert(
                    TopicEntity(
                        id = idToUse,
                        title = record.title,
                        bulletPoints = record.bulletPoints,
                        createdDate = record.createdDate.toString(),
                        summaryText = record.summaryText,
                        assignments = record.assignments,
                        pendingTasks = record.pendingTasks,
                        subjects = record.subjects,
                        summaryStatus = if (record.summaryText != null) SummaryStatus.READY.name else SummaryStatus.NONE.name,
                        summaryUpdatedDate = if (record.summaryText != null) today.toString() else null,
                        contentHash = computeHash(record.title, record.bulletPoints)
                    )
                )
                scheduleDao.upsert(
                    record.schedule.copy(topicId = idToUse).toEntity()
                )
                restored++
            }
        }
        refreshOverdueStatuses(today)
        return RestoreSummary(restoredCount = restored, skippedDuplicateCount = skipped)
    }

    /**
     * Rolls over ALL overdue stages (not just yesterday's) and records daily stats snapshot.
     */
    suspend fun refreshOverdueStatuses(today: LocalDate = LocalDate.now()): Int {
        val allEntities = scheduleDao.getAll()
        val changed = mutableListOf<RevisionScheduleEntity>()
        val normalizedDomain = mutableListOf<RevisionSchedule>()

        for (entity in allEntities) {
            val domain = entity.toDomain()
            val updated = RevisionScheduleCalculator.applyOverdueRollover(domain, today)
            normalizedDomain.add(updated)
            if (updated != domain) changed.add(updated.toEntity())
        }

        val stats = RevisionScheduleCalculator.computeDashboardStats(normalizedDomain, today)
        database.withTransaction {
            if (changed.isNotEmpty()) scheduleDao.updateAll(changed)
            statsDao.upsert(
                DailyStatsEntity(
                    date = today.toString(),
                    completedCount = stats.completedTodayCount,
                    allDone = RevisionScheduleCalculator.isAllDoneForToday(stats)
                )
            )
        }
        return changed.size
    }

    suspend fun completeNextRevision(topicId: String, today: LocalDate = LocalDate.now()): RevisionStage? {
        val scheduleEntity = scheduleDao.getByTopicId(topicId) ?: return null
        val normalized = RevisionScheduleCalculator.applyOverdueRollover(scheduleEntity.toDomain(), today)
        val stage = RevisionScheduleCalculator.nextActionableStage(normalized, today) ?: return null
        val updated = RevisionScheduleCalculator.markStageComplete(normalized, stage) ?: return null

        database.withTransaction {
            scheduleDao.upsert(updated.toEntity())
            scheduleDao.insertHistory(
                RevisionHistoryEntity(
                    topicId = topicId,
                    stage = stage.name,
                    completedDate = today.toString(),
                    completedAtMs = System.currentTimeMillis()
                )
            )
        }
        refreshOverdueStatuses(today)
        return stage
    }

    suspend fun rescheduleStage(
        topicId: String,
        stage: RevisionStage,
        newDate: LocalDate,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        val current = scheduleDao.getByTopicId(topicId)?.toDomain() ?: return false
        val updated = when (stage) {
            RevisionStage.FIRST -> {
                if (current.firstStatus == RevisionStatus.COMPLETED) return false
                current.copy(firstDate = newDate, firstStatus = RevisionStatus.SCHEDULED)
            }
            RevisionStage.SECOND -> {
                if (current.secondStatus == RevisionStatus.COMPLETED) return false
                current.copy(secondDate = newDate, secondStatus = RevisionStatus.SCHEDULED)
            }
            RevisionStage.THIRD -> {
                if (current.thirdStatus == RevisionStatus.COMPLETED) return false
                current.copy(thirdDate = newDate, thirdStatus = RevisionStatus.SCHEDULED)
            }
        }
        scheduleDao.upsert(updated.toEntity())
        refreshOverdueStatuses(today)
        return true
    }

    private fun computeHash(title: String, bulletPoints: String): Int {
        return "$title\u0000$bulletPoints".hashCode()
    }

    private fun TopicAggregate.toDomain(): TopicWithSchedule = TopicWithSchedule(
        topic = Topic(
            id = topic.id,
            title = topic.title,
            bulletPoints = topic.bulletPoints,
            createdDate = LocalDate.parse(topic.createdDate),
            summaryText = topic.summaryText,
            assignments = topic.assignments,
            pendingTasks = topic.pendingTasks,
            subjects = topic.subjects,
            summaryStatus = runCatching { SummaryStatus.valueOf(topic.summaryStatus) }.getOrDefault(SummaryStatus.NONE),
            summaryUpdatedDate = topic.summaryUpdatedDate?.let { LocalDate.parse(it) },
            contentHash = topic.contentHash
        ),
        schedule = schedule.toDomain(),
        imagePaths = images.sortedBy { it.createdAtMs }.map { it.filePath }
    )

    private fun RevisionScheduleEntity.toDomain(): RevisionSchedule = RevisionSchedule(
        topicId = topicId,
        dateAdded = LocalDate.parse(dateAdded),
        firstDate = LocalDate.parse(firstDate),
        firstStatus = runCatching { RevisionStatus.valueOf(firstStatus) }.getOrDefault(RevisionStatus.SCHEDULED),
        secondDate = LocalDate.parse(secondDate),
        secondStatus = runCatching { RevisionStatus.valueOf(secondStatus) }.getOrDefault(RevisionStatus.SCHEDULED),
        thirdDate = LocalDate.parse(thirdDate),
        thirdStatus = runCatching { RevisionStatus.valueOf(thirdStatus) }.getOrDefault(RevisionStatus.SCHEDULED)
    )

    private fun RevisionSchedule.toEntity(): RevisionScheduleEntity = RevisionScheduleEntity(
        topicId = topicId,
        dateAdded = dateAdded.toString(),
        firstDate = firstDate.toString(),
        firstStatus = firstStatus.name,
        secondDate = secondDate.toString(),
        secondStatus = secondStatus.name,
        thirdDate = thirdDate.toString(),
        thirdStatus = thirdStatus.name
    )
}
