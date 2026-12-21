package com.reviserevise.enhanced.domain.ai

import com.reviserevise.enhanced.domain.model.AiExecutionMode

data class StructuredSummaryResult(
    val summary: String,
    val assignments: String,
    val pendingTasks: String,
    val subjects: String,
    val source: String
)

sealed class AiInferenceOutcome {
    data class Success(val result: StructuredSummaryResult) : AiInferenceOutcome()
    data class Unavailable(val reason: String) : AiInferenceOutcome()
    data class Error(val message: String) : AiInferenceOutcome()
}

/**
 * Abstraction separating AI summarization from the underlying execution target.
 *
 * - Primary (default): [LocalGgufAiProvider] — offline on-device inference (no internet required).
 * - Optional (future): [OptionalCloudAiProvider] — stateless HTTP offload to a high-compute
 *   server for users with internet access who want lower latency than a budget phone.
 *   No cloud server is deployed or hardcoded yet, and no user account/Firebase auth is required.
 */
interface AiInferenceProvider {
    val name: String
    suspend fun isAvailable(): Boolean
    suspend fun summarize(title: String, bulletPoints: String): AiInferenceOutcome
}

/**
 * Placeholder foundation for the local on-device GGUF engine.
 * In Stage 5, wire ONE maintained llama.cpp Android binding here (fixing the original
 * LlamaAndroid vs llamacpp-kotlin dependency mismatch) with cooperative cancellation
 * and a properly typed foreground worker.
 */
class LocalGgufAiProvider(
    private val modelExists: () -> Boolean
) : AiInferenceProvider {
    override val name: String = "On-device GGUF"

    override suspend fun isAvailable(): Boolean = modelExists()

    override suspend fun summarize(title: String, bulletPoints: String): AiInferenceOutcome {
        if (!modelExists()) {
            return AiInferenceOutcome.Unavailable(
                "No local GGUF model installed yet. Download or import one in Settings."
            )
        }
        return AiInferenceOutcome.Unavailable(
            "Local GGUF runtime binding is scheduled for Stage 5 once the single llama.cpp dependency is finalized."
        )
    }
}

/**
 * Optional future remote server provider for lower-latency AI compute offload.
 * Disabled by default; never stores hardcoded server URLs, credentials, or Firebase auth.
 */
class OptionalCloudAiProvider(
    private val serverEndpointProvider: () -> String?
) : AiInferenceProvider {
    override val name: String = "Optional Cloud AI Server"

    override suspend fun isAvailable(): Boolean {
        val url = serverEndpointProvider()?.trim().orEmpty()
        return url.startsWith("https://")
    }

    override suspend fun summarize(title: String, bulletPoints: String): AiInferenceOutcome {
        val url = serverEndpointProvider()?.trim().orEmpty()
        if (!url.startsWith("https://")) {
            return AiInferenceOutcome.Unavailable(
                "No optional HTTPS Cloud AI server is configured."
            )
        }
        // Stage 6 will plug in an OkHttp HTTPS client with strict timeouts and JSON validation.
        return AiInferenceOutcome.Unavailable(
            "Cloud AI offload endpoint is configured, but the remote client will be enabled once a server is deployed."
        )
    }
}

/**
 * Offline-first coordinator: honors [AiExecutionMode] and automatically falls back
 * to on-device inference if cloud offload is unconfigured, offline, or fails.
 */
class AiInferenceCoordinator(
    private val localProvider: AiInferenceProvider,
    private val cloudProvider: AiInferenceProvider
) {
    suspend fun summarize(
        title: String,
        bulletPoints: String,
        mode: AiExecutionMode
    ): AiInferenceOutcome {
        if (mode == AiExecutionMode.PREFER_CLOUD_OFFLOAD && cloudProvider.isAvailable()) {
            val cloudResult = cloudProvider.summarize(title, bulletPoints)
            if (cloudResult is AiInferenceOutcome.Success) return cloudResult
        }
        return localProvider.summarize(title, bulletPoints)
    }
}
