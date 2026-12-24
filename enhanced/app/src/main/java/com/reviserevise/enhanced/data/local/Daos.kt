package com.reviserevise.enhanced.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class TopicAggregate(
    @Embedded val topic: TopicEntity,
    @Relation(parentColumn = "id", entityColumn = "topic_id")
    val schedule: RevisionScheduleEntity,
    @Relation(parentColumn = "id", entityColumn = "topic_id")
    val images: List<TopicImageEntity>
)

@Dao
interface TopicDao {
    @Transaction
    @Query("SELECT * FROM topics ORDER BY created_date DESC, title ASC")
    fun observeAllWithSchedule(): Flow<List<TopicAggregate>>

    @Transaction
    @Query("SELECT * FROM topics ORDER BY created_date DESC, title ASC")
    suspend fun getAllWithSchedule(): List<TopicAggregate>

    @Transaction
    @Query("SELECT * FROM topics WHERE id = :topicId LIMIT 1")
    suspend fun getByIdWithSchedule(topicId: String): TopicAggregate?

    @Query("SELECT * FROM topics WHERE LOWER(title) = LOWER(:title) LIMIT 1")
    suspend fun findByTitle(title: String): TopicEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(topic: TopicEntity)

    @Update
    suspend fun update(topic: TopicEntity)

    @Query("UPDATE topics SET summary_text = :summaryText, summary_status = :status, summary_updated_date = :updatedDate WHERE id = :topicId")
    suspend fun updateSummary(topicId: String, summaryText: String?, status: String, updatedDate: String?)

    @Query("UPDATE topics SET summary_text = :summaryText, assignments = :assignments, pending_tasks = :pendingTasks, subjects = :subjects, summary_status = :status, summary_updated_date = :updatedDate WHERE id = :topicId")
    suspend fun updateSummaryResult(
        topicId: String,
        summaryText: String?,
        assignments: String?,
        pendingTasks: String?,
        subjects: String?,
        status: String,
        updatedDate: String?
    )

    @Query("UPDATE topics SET summary_status = :status WHERE id = :topicId")
    suspend fun updateSummaryStatus(topicId: String, status: String)

    @Query("DELETE FROM topics WHERE id = :topicId")
    suspend fun deleteById(topicId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImages(images: List<TopicImageEntity>)

    @Query("DELETE FROM topic_images WHERE topic_id = :topicId")
    suspend fun deleteImagesForTopic(topicId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeleted(deleted: DeletedTopicEntity)

    @Query("SELECT * FROM deleted_topics ORDER BY deleted_at_ms DESC")
    fun observeDeleted(): Flow<List<DeletedTopicEntity>>

    @Query("DELETE FROM deleted_topics WHERE id = :topicId")
    suspend fun removeFromDeleted(topicId: String)
}

@Dao
interface ScheduleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(schedule: RevisionScheduleEntity)

    @Update
    suspend fun updateAll(schedules: List<RevisionScheduleEntity>)

    @Query("SELECT * FROM revision_schedules")
    suspend fun getAll(): List<RevisionScheduleEntity>

    @Query("SELECT * FROM revision_schedules WHERE topic_id = :topicId LIMIT 1")
    suspend fun getByTopicId(topicId: String): RevisionScheduleEntity?

    @Insert
    suspend fun insertHistory(entry: RevisionHistoryEntity)

    @Query("SELECT * FROM revision_history WHERE topic_id = :topicId ORDER BY completed_at_ms DESC")
    fun observeHistoryForTopic(topicId: String): Flow<List<RevisionHistoryEntity>>

    @Query("SELECT DISTINCT topic_id FROM revision_history WHERE completed_date = :date")
    fun observeCompletedTopicIdsForDate(date: String): Flow<List<String>>

    @Query("SELECT DISTINCT topic_id FROM revision_history WHERE completed_date = :date")
    suspend fun getCompletedTopicIdsForDate(date: String): List<String>

    @Query("DELETE FROM revision_history WHERE id = (SELECT id FROM revision_history WHERE topic_id = :topicId AND stage = :stage AND completed_date = :date ORDER BY completed_at_ms DESC LIMIT 1)")
    suspend fun deleteLatestHistoryEntry(topicId: String, stage: String, date: String)
}

@Dao
interface SummaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: AiSummaryEntity)

    @Query("SELECT * FROM ai_summaries WHERE summary_type = :type LIMIT 1")
    suspend fun get(type: String): AiSummaryEntity?

    @Query("DELETE FROM ai_summaries")
    suspend fun clearAll()
}

@Dao
interface StatsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stats: DailyStatsEntity)

    @Query("SELECT * FROM daily_stats WHERE date = :date LIMIT 1")
    suspend fun getForDate(date: String): DailyStatsEntity?
}
