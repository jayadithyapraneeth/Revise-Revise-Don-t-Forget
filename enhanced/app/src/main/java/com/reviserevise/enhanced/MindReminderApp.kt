package com.reviserevise.enhanced

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import com.reviserevise.enhanced.background.DailyRevisionWorker
import com.reviserevise.enhanced.background.NotificationHelper
import com.reviserevise.enhanced.widget.RevisionWidgetProvider
import com.reviserevise.enhanced.data.ai.LlamaCppRuntimeBridge
import com.reviserevise.enhanced.data.ai.LocalModelManager
import com.reviserevise.enhanced.data.ai.RemoteCloudAiProvider
import com.reviserevise.enhanced.data.local.EnhancedRevisionDatabase
import com.reviserevise.enhanced.data.media.TopicImageStore
import com.reviserevise.enhanced.data.repository.TopicRepository
import com.reviserevise.enhanced.domain.ai.AiInferenceCoordinator
import com.reviserevise.enhanced.domain.ai.LocalGgufAiProvider
import com.reviserevise.enhanced.domain.model.AiExecutionMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MindReminderApp : Application() {

    lateinit var database: EnhancedRevisionDatabase
        private set

    lateinit var repository: TopicRepository
        private set

    lateinit var imageStore: TopicImageStore
        private set

    lateinit var modelManager: LocalModelManager
        private set

    lateinit var llamaBridge: LlamaCppRuntimeBridge
        private set

    lateinit var cloudProvider: RemoteCloudAiProvider
        private set

    lateinit var aiCoordinator: AiInferenceCoordinator
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs by lazy { getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        database = EnhancedRevisionDatabase.getInstance(this)
        repository = TopicRepository(database)
        imageStore = TopicImageStore(this)
        modelManager = LocalModelManager(this)
        llamaBridge = LlamaCppRuntimeBridge(this, modelManager)

        val localProvider = LocalGgufAiProvider(
            snapshotProvider = modelManager::getSnapshot,
            runtimeBridge = llamaBridge
        )
        cloudProvider = RemoteCloudAiProvider(serverEndpointProvider = ::getOptionalCloudEndpoint)
        aiCoordinator = AiInferenceCoordinator(localProvider, cloudProvider)

        NotificationHelper.createChannel(this)
        if (areRemindersEnabled()) {
            DailyRevisionWorker.schedulePeriodic(this, getReminderHour(), getReminderMinute())
        }

        appScope.launch {
            imageStore.cleanupOrphanedTempFiles()
            modelManager.cleanupOrphanedTempFiles()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            appScope.launch {
                llamaBridge.releaseAllIfIdle()
            }
        }
    }

    fun getAiExecutionMode(): AiExecutionMode {
        val raw = prefs.getString(KEY_AI_MODE, AiExecutionMode.LOCAL_ONLY.name)
        return runCatching { AiExecutionMode.valueOf(raw.orEmpty()) }
            .getOrDefault(AiExecutionMode.LOCAL_ONLY)
    }

    fun setAiExecutionMode(mode: AiExecutionMode) {
        prefs.edit().putString(KEY_AI_MODE, mode.name).apply()
    }

    fun getOptionalCloudEndpoint(): String? = prefs.getString(KEY_CLOUD_ENDPOINT, null)

    fun setOptionalCloudEndpoint(endpoint: String) {
        prefs.edit().putString(KEY_CLOUD_ENDPOINT, endpoint.trim().ifEmpty { null }).apply()
    }

    fun cleanupDeletedTopicArtifacts(orphanedPaths: List<String>) {
        appScope.launch {
            if (orphanedPaths.isNotEmpty()) {
                runCatching { imageStore.deleteFiles(orphanedPaths) }
            }
            runCatching { RevisionWidgetProvider.refreshAll(this@MindReminderApp) }
        }
    }

    fun areRemindersEnabled(): Boolean = prefs.getBoolean(KEY_REMINDERS_ENABLED, true)

    fun getReminderHour(): Int = prefs.getInt(KEY_REMINDER_HOUR, DailyRevisionWorker.DEFAULT_REMINDER_HOUR).coerceIn(0, 23)

    fun getReminderMinute(): Int = prefs.getInt(KEY_REMINDER_MINUTE, DailyRevisionWorker.DEFAULT_REMINDER_MINUTE).coerceIn(0, 59)

    fun setReminderSettings(enabled: Boolean, hour: Int, minute: Int = 0) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        prefs.edit()
            .putBoolean(KEY_REMINDERS_ENABLED, enabled)
            .putInt(KEY_REMINDER_HOUR, safeHour)
            .putInt(KEY_REMINDER_MINUTE, safeMinute)
            .apply()
        if (enabled) {
            DailyRevisionWorker.schedulePeriodic(this, safeHour, safeMinute, forceUpdate = true)
        } else {
            DailyRevisionWorker.cancelPeriodic(this)
        }
    }

    companion object {
        const val PREFS_NAME = "revise_enhanced_prefs"
        private const val KEY_AI_MODE = "ai_execution_mode"
        private const val KEY_CLOUD_ENDPOINT = "optional_cloud_endpoint"
        const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        private const val KEY_REMINDER_HOUR = "reminder_hour"
        private const val KEY_REMINDER_MINUTE = "reminder_minute"
        const val KEY_ACTIVE_MODEL = "active_gguf_model"
    }
}
