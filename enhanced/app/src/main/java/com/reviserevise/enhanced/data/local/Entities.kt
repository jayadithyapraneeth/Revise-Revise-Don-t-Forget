package com.reviserevise.enhanced.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "topics",
    indices = [
        Index(value = ["title"], unique = true),
        Index(value = ["created_date"])
    ]
)
data class TopicEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "bullet_points") val bulletPoints: String,
    @ColumnInfo(name = "created_date") val createdDate: String, // ISO-8601 yyyy-MM-dd
    @ColumnInfo(name = "summary_text") val summaryText: String? = null,
    val assignments: String? = null,
    @ColumnInfo(name = "pending_tasks") val pendingTasks: String? = null,
    val subjects: String? = null,
    @ColumnInfo(name = "summary_status") val summaryStatus: String = "NONE",
    @ColumnInfo(name = "summary_updated_date") val summaryUpdatedDate: String? = null,
    @ColumnInfo(name = "content_hash") val contentHash: Int
)

@Entity(
    tableName = "revision_schedules",
    foreignKeys = [
        ForeignKey(
            entity = TopicEntity::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["first_date"]),
        Index(value = ["second_date"]),
        Index(value = ["third_date"])
    ]
)
data class RevisionScheduleEntity(
    @PrimaryKey @ColumnInfo(name = "topic_id") val topicId: String,
    @ColumnInfo(name = "date_added") val dateAdded: String,
    @ColumnInfo(name = "first_date") val firstDate: String,
    @ColumnInfo(name = "first_status") val firstStatus: String,
    @ColumnInfo(name = "second_date") val secondDate: String,
    @ColumnInfo(name = "second_status") val secondStatus: String,
    @ColumnInfo(name = "third_date") val thirdDate: String,
    @ColumnInfo(name = "third_status") val thirdStatus: String
)

/**
 * Stores app-private file paths instead of raw BLOBs, eliminating SQLite CursorWindow (~2 MB)
 * and Binder TransactionTooLargeException crash risks.
 */
@Entity(
    tableName = "topic_images",
    foreignKeys = [
        ForeignKey(
            entity = TopicEntity::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["topic_id"])]
)
data class TopicImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "topic_id") val topicId: String,
    @ColumnInfo(name = "file_path") val filePath: String,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long
)

@Entity(
    tableName = "revision_history",
    foreignKeys = [
        ForeignKey(
            entity = TopicEntity::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["topic_id"]), Index(value = ["completed_date"])]
)
data class RevisionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "topic_id") val topicId: String,
    val stage: String,
    @ColumnInfo(name = "completed_date") val completedDate: String,
    @ColumnInfo(name = "completed_at_ms") val completedAtMs: Long
)

@Entity(tableName = "ai_summaries")
data class AiSummaryEntity(
    @PrimaryKey @ColumnInfo(name = "summary_type") val summaryType: String,
    @ColumnInfo(name = "summary_text") val summaryText: String,
    @ColumnInfo(name = "state_key") val stateKey: String,
    @ColumnInfo(name = "updated_date") val updatedDate: String
)

/** Preserves deleted topics for local recovery (unlike original's write-only table). */
@Entity(tableName = "deleted_topics")
data class DeletedTopicEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "bullet_points") val bulletPoints: String,
    @ColumnInfo(name = "created_date") val createdDate: String,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long
)

@Entity(tableName = "daily_stats")
data class DailyStatsEntity(
    @PrimaryKey val date: String,
    @ColumnInfo(name = "completed_count") val completedCount: Int,
    @ColumnInfo(name = "all_done") val allDone: Boolean
)
