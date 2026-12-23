package com.reviserevise.enhanced

import android.app.Application
import android.content.Context
import com.reviserevise.enhanced.background.DailyRevisionWorker
import com.reviserevise.enhanced.background.NotificationHelper
import com.reviserevise.enhanced.data.ai.LlamaCppRuntimeBridge
import com.reviserevise.enhanced.data.ai.LocalModelManager
import com.reviserevise.enhanced.data.ai.RemoteCloudAiProvider
import com.reviserevise.enhanced.data.local.EnhancedRevisionDatabase
import com.reviserevise.enhanced.data.media.TopicImageStore
import com.reviserevise.enhanced.data.repository.TopicRepository
import com.reviserevise.enhanced.domain.ai.AiInferenceCoordinator
import com.reviserevise.enhanced.domain.ai.LocalGgufAiProvider
import com.reviserevise.enhanced.domain.model.AiExecutionMode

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
        DailyRevisionWorker.schedulePeriodic(this)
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

    companion object {
        const val PREFS_NAME = "revise_enhanced_prefs"
        private const val KEY_AI_MODE = "ai_execution_mode"
        private const val KEY_CLOUD_ENDPOINT = "optional_cloud_endpoint"
    }
}
