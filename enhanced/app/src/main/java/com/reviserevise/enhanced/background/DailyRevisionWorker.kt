package com.reviserevise.enhanced.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.reviserevise.enhanced.data.local.EnhancedRevisionDatabase
import com.reviserevise.enhanced.data.repository.TopicRepository
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import com.reviserevise.enhanced.widget.RevisionWidgetProvider
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Play-policy-safe daily maintenance worker (replaces USE_EXACT_ALARM midnight wake-up).
 * Survives reboots and Doze mode via WorkManager persistence.
 */
class DailyRevisionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = EnhancedRevisionDatabase.getInstance(applicationContext)
        val repository = TopicRepository(db)
        val today = LocalDate.now()

        repository.refreshOverdueStatuses(today)
        val allTopics = repository.getAllTopics()
        val stats = RevisionScheduleCalculator.computeDashboardStats(allTopics.map { it.schedule }, today)
        val dueTitles = allTopics
            .filter {
                RevisionScheduleCalculator.isOverdue(it.schedule, today) ||
                    RevisionScheduleCalculator.isDueToday(it.schedule, today)
            }
            .map { it.topic.title }

        val prefs = applicationContext.getSharedPreferences("revise_enhanced_prefs", Context.MODE_PRIVATE)
        val remindersEnabled = prefs.getBoolean("reminders_enabled", true)
        if (remindersEnabled && (stats.dueTodayCount > 0 || stats.overdueCount > 0)) {
            NotificationHelper.showDailyDigest(
                applicationContext,
                dueCount = stats.dueTodayCount,
                overdueCount = stats.overdueCount,
                titles = dueTitles
            )
        }

        RevisionWidgetProvider.refreshAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "daily_revision_check"
        const val DEFAULT_REMINDER_HOUR = 8 // 8:00 AM instead of midnight

        /**
         * Pure scheduling helper returning the positive minute delay until the next [reminderHour]:00.
         */
        internal fun computeInitialDelayMinutes(
            now: LocalDateTime,
            reminderHour: Int = DEFAULT_REMINDER_HOUR
        ): Long {
            val safeHour = reminderHour.coerceIn(0, 23)
            var nextRun = now.withHour(safeHour).withMinute(0).withSecond(0).withNano(0)
            if (!nextRun.isAfter(now)) nextRun = nextRun.plusDays(1)
            return Duration.between(now, nextRun).toMinutes().coerceAtLeast(1L)
        }

        fun schedulePeriodic(
            context: Context,
            reminderHour: Int = DEFAULT_REMINDER_HOUR,
            forceUpdate: Boolean = false
        ) {
            val initialDelayMinutes = computeInitialDelayMinutes(LocalDateTime.now(), reminderHour)
            val request = PeriodicWorkRequestBuilder<DailyRevisionWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                .build()

            val policy = if (forceUpdate) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                policy,
                request
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
