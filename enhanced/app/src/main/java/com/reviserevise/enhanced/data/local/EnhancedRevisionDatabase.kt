package com.reviserevise.enhanced.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TopicEntity::class,
        RevisionScheduleEntity::class,
        TopicImageEntity::class,
        RevisionHistoryEntity::class,
        AiSummaryEntity::class,
        DeletedTopicEntity::class,
        DailyStatsEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class EnhancedRevisionDatabase : RoomDatabase() {
    abstract fun topicDao(): TopicDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun summaryDao(): SummaryDao
    abstract fun statsDao(): StatsDao

    companion object {
        private const val DB_NAME = "revise_enhanced.db"

        @Volatile
        private var instance: EnhancedRevisionDatabase? = null

        fun getInstance(context: Context): EnhancedRevisionDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    EnhancedRevisionDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
        }
    }
}
