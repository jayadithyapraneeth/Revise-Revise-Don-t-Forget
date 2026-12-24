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
import com.reviserevise.enhanced.domain.ai.AiInferenceOutcome
import com.reviserevise.enhanced.domain.ai.LocalGgufAiProvider
import com.reviserevise.enhanced.domain.model.AiExecutionMode
import com.reviserevise.enhanced.domain.model.SummaryStatus
import com.reviserevise.enhanced.domain.model.SummaryStyle
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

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
    private val summaryQueueMutex = Mutex()
    private val cancelledTopicIds = ConcurrentHashMap.newKeySet<String>()

    private val _activeGeneratingTopicId = MutableStateFlow<String?>(null)
    val activeGeneratingTopicId: StateFlow<String?> = _activeGeneratingTopicId.asStateFlow()

    private val _summaryFeedbackByTopic = MutableStateFlow<Map<String, String>>(emptyMap())
    val summaryFeedbackByTopic: StateFlow<Map<String, String>> = _summaryFeedbackByTopic.asStateFlow()

    private val _pinnedTopicIds = MutableStateFlow<Set<String>>(emptySet())
    val pinnedTopicIds: StateFlow<Set<String>> = _pinnedTopicIds.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        database = EnhancedRevisionDatabase.getInstance(this)
        repository = TopicRepository(database)
        imageStore = TopicImageStore(this)
        modelManager = LocalModelManager(this)
        llamaBridge = LlamaCppRuntimeBridge(this, modelManager)
        _pinnedTopicIds.value = getPinnedTopicIds()

        val localProvider = LocalGgufAiProvider(
            snapshotProvider = modelManager::getSnapshot,
            runtimeBridge = llamaBridge,
            summaryStyleProvider = ::getSummaryStyle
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

    fun cleanupDeletedTopicArtifacts(orphanedPaths: List<String>, deletedTopicId: String? = null) {
        if (deletedTopicId != null) {
            unpinTopic(deletedTopicId)
            cancelledTopicIds.add(deletedTopicId)
        }
        appScope.launch {
            if (orphanedPaths.isNotEmpty()) {
                runCatching { imageStore.deleteFiles(orphanedPaths) }
            }
            runCatching { RevisionWidgetProvider.refreshAll(this@MindReminderApp) }
        }
    }

    fun isAutoSummarizeEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SUMMARIZE, false)

    fun setAutoSummarizeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SUMMARIZE, enabled).apply()
    }

    fun getSummaryStyle(): SummaryStyle {
        val raw = prefs.getString(KEY_SUMMARY_STYLE, SummaryStyle.AUTO_SMART.name)
        return runCatching { SummaryStyle.valueOf(raw.orEmpty()) }
            .getOrDefault(SummaryStyle.AUTO_SMART)
    }

    fun setSummaryStyle(style: SummaryStyle) {
        prefs.edit().putString(KEY_SUMMARY_STYLE, style.name).apply()
    }

    fun getPinnedTopicIds(): Set<String> {
        return prefs.getStringSet(KEY_PINNED_TOPIC_IDS, emptySet())?.toSet().orEmpty()
    }

    fun togglePinTopic(topicId: String): Boolean {
        val current = getPinnedTopicIds().toMutableSet()
        val nowPinned = if (topicId in current) {
            current.remove(topicId)
            false
        } else {
            current.add(topicId)
            true
        }
        prefs.edit().putStringSet(KEY_PINNED_TOPIC_IDS, current.toSet()).apply()
        _pinnedTopicIds.value = current.toSet()
        runCatching { RevisionWidgetProvider.refreshAll(this) }
        return nowPinned
    }

    fun unpinTopic(topicId: String) {
        val current = getPinnedTopicIds()
        if (topicId !in current) return
        val updated = current - topicId
        prefs.edit().putStringSet(KEY_PINNED_TOPIC_IDS, updated).apply()
        _pinnedTopicIds.value = updated
    }

    fun clearSummaryFeedback(topicId: String) {
        _summaryFeedbackByTopic.update { it - topicId }
    }

    /**
     * Serialized app-scoped AI summary queue:
     * - Keeps running smoothly while switching screens or rotating inside the app
     * - Never overlaps native llama.cpp calls (prevents SIGSEGV)
     * - Discards stale results if the topic was edited or deleted mid-generation
     */
    fun enqueueTopicSummary(
        topicId: String,
        title: String,
        content: String,
        today: LocalDate = LocalDate.now()
    ) {
        cancelledTopicIds.remove(topicId)
        _summaryFeedbackByTopic.update { it - topicId }

        appScope.launch {
            val initialTopic = repository.getTopic(topicId) ?: return@launch
            val expectedHash = initialTopic.topic.contentHash
            repository.updateTopicSummaryStatus(topicId, SummaryStatus.GENERATING)

            summaryQueueMutex.withLock {
                if (cancelledTopicIds.remove(topicId)) {
                    repository.updateTopicSummaryStatus(topicId, SummaryStatus.NONE)
                    return@withLock
                }
                val current = repository.getTopic(topicId) ?: return@withLock
                if (current.topic.contentHash != expectedHash) {
                    return@withLock
                }

                _activeGeneratingTopicId.value = topicId
                try {
                    val outcome = aiCoordinator.summarize(title, content, getAiExecutionMode())
                    if (cancelledTopicIds.remove(topicId)) {
                        repository.updateTopicSummaryStatus(topicId, SummaryStatus.NONE)
                        _summaryFeedbackByTopic.update { it + (topicId to "Summary generation cancelled.") }
                        return@withLock
                    }
                    val after = repository.getTopic(topicId)
                    if (after == null || after.topic.contentHash != expectedHash) {
                        return@withLock
                    }

                    when (outcome) {
                        is AiInferenceOutcome.Success -> {
                            repository.saveStructuredTopicSummary(topicId, outcome.result, today)
                            _summaryFeedbackByTopic.update { it - topicId }
                        }
                        is AiInferenceOutcome.Unavailable -> {
                            repository.updateTopicSummaryStatus(topicId, SummaryStatus.NONE)
                            _summaryFeedbackByTopic.update { it + (topicId to outcome.reason) }
                        }
                        is AiInferenceOutcome.Error -> {
                            repository.updateTopicSummaryStatus(topicId, SummaryStatus.FAILED)
                            _summaryFeedbackByTopic.update { it + (topicId to outcome.message) }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    repository.updateTopicSummaryStatus(topicId, SummaryStatus.FAILED)
                    _summaryFeedbackByTopic.update {
                        it + (topicId to "Summary failed (${e.message ?: e.javaClass.simpleName}).")
                    }
                } finally {
                    if (_activeGeneratingTopicId.value == topicId) {
                        _activeGeneratingTopicId.value = null
                    }
                }
            }
        }
    }

    fun enqueueMissingSummaries(topics: List<TopicWithSchedule>, today: LocalDate = LocalDate.now()) {
        topics
            .filter {
                it.topic.summaryText.isNullOrBlank() &&
                    it.topic.summaryStatus != SummaryStatus.GENERATING
            }
            .forEach { item ->
                enqueueTopicSummary(item.topic.id, item.topic.title, item.topic.bulletPoints, today)
            }
    }

    fun cancelTopicSummary(topicId: String) {
        cancelledTopicIds.add(topicId)
        if (_activeGeneratingTopicId.value == topicId) {
            llamaBridge.requestCancel()
        }
        appScope.launch {
            repository.updateTopicSummaryStatus(topicId, SummaryStatus.NONE)
            _summaryFeedbackByTopic.update { it + (topicId to "Summary generation cancelled.") }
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
        private const val KEY_AUTO_SUMMARIZE = "auto_summarize_on_save"
        private const val KEY_SUMMARY_STYLE = "summary_style"
        const val KEY_PINNED_TOPIC_IDS = "pinned_topic_ids"
        const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        private const val KEY_REMINDER_HOUR = "reminder_hour"
        private const val KEY_REMINDER_MINUTE = "reminder_minute"
        const val KEY_ACTIVE_MODEL = "active_gguf_model"
    }
}
