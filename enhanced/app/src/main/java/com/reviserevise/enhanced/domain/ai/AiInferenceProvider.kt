package com.reviserevise.enhanced.domain.ai

import com.reviserevise.enhanced.domain.model.AiExecutionMode
import com.reviserevise.enhanced.domain.model.SummaryStyle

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

data class LocalModelSnapshot(
    val abiSupported: Boolean,
    val installedModelName: String?,
    val installedModelSizeBytes: Long,
    val isValidGgufHeader: Boolean
)

/**
 * Abstraction separating AI summarization from the underlying execution target.
 *
 * - Primary (default): [LocalGgufAiProvider] — offline on-device inference (no internet required).
 * - Optional: `RemoteCloudAiProvider` — stateless HTTPS compute offload to a higher-compute
 *   server for users with internet access who want lower latency than a budget phone.
 *   No cloud server is deployed or hardcoded yet, and no user account/Firebase auth is required.
 */
interface AiInferenceProvider {
    val name: String
    suspend fun isAvailable(): Boolean
    suspend fun summarize(title: String, bulletPoints: String): AiInferenceOutcome
}

/**
 * Contract for the single native llama.cpp runtime adapter (`io.github.ljcamargo:llamacpp-kotlin`).
 * Keeps prompt formatting, lifecycle, cancellation, and error reporting cleanly decoupled from UI.
 */
interface GgufRuntimeBridge {
    val isRuntimeLinked: Boolean
    suspend fun generateSummary(
        modelFileName: String,
        prompt: String,
        stopToken: String
    ): AiInferenceOutcome
}

/**
 * Default local on-device GGUF provider.
 * Verifies device ABI support, model presence, and GGUF integrity before invoking [runtimeBridge].
 * Summaries are strictly read-only/non-destructive and never overwrite saved topic content.
 */
class LocalGgufAiProvider(
    private val snapshotProvider: () -> LocalModelSnapshot,
    private val runtimeBridge: GgufRuntimeBridge? = null,
    private val summaryStyleProvider: () -> SummaryStyle = { SummaryStyle.AUTO_SMART }
) : AiInferenceProvider {
    override val name: String = "On-device GGUF"

    override suspend fun isAvailable(): Boolean {
        val snap = snapshotProvider()
        return snap.abiSupported && snap.installedModelName != null && snap.isValidGgufHeader
    }

    override suspend fun summarize(title: String, bulletPoints: String): AiInferenceOutcome {
        val snap = snapshotProvider()
        if (!snap.abiSupported) {
            return AiInferenceOutcome.Unavailable(
                "This device uses a 32-bit CPU architecture. On-device GGUF inference requires 64-bit arm64-v8a or x86_64."
            )
        }
        val modelName = snap.installedModelName
            ?: return AiInferenceOutcome.Unavailable(
                "No local GGUF model installed yet. Download or import a .gguf file in Settings."
            )
        if (!snap.isValidGgufHeader) {
            return AiInferenceOutcome.Unavailable(
                "The stored model \"$modelName\" failed GGUF header verification. Delete and re-import or re-download it in Settings."
            )
        }

        val bridge = runtimeBridge
        if (bridge == null || !bridge.isRuntimeLinked) {
            val family = LocalModelCatalog.inferPromptFamily(modelName)
            val (_, _) = LocalModelCatalog.buildSummaryPrompt(title, bulletPoints, family)
            return AiInferenceOutcome.Unavailable(
                "Verified model \"$modelName\" (${LocalModelCatalog.formatBytes(snap.installedModelSizeBytes)}) is ready offline. Attach the native runtime (${LocalModelCatalog.CHOSEN_RUNTIME_COORDINATE}) when you want to enable on-device text generation."
            )
        }

        val family = LocalModelCatalog.inferPromptFamily(modelName)
        val structured = SummaryDigestEngine.shouldUseStructuredPrompt(
            style = summaryStyleProvider(),
            title = title,
            content = bulletPoints
        )
        val (prompt, stopToken) = LocalModelCatalog.buildSummaryPrompt(
            title = title,
            bulletPoints = bulletPoints,
            family = family,
            structured = structured
        )
        val outcome = bridge.generateSummary(modelName, prompt, stopToken)
        return if (structured && outcome is AiInferenceOutcome.Success) {
            AiInferenceOutcome.Success(
                SummaryDigestEngine.parseStructuredOutput(
                    rawText = outcome.result.summary,
                    stopToken = stopToken,
                    source = outcome.result.source
                )
            )
        } else {
            outcome
        }
    }
}

/**
 * Offline-first coordinator:
 * - In [AiExecutionMode.LOCAL_ONLY] (default), never touches the network.
 * - In [AiExecutionMode.PREFER_CLOUD_OFFLOAD], tries the optional HTTPS server only if configured,
 *   and automatically falls back to [localProvider] with an explicit reason if the server fails.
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
        if (mode == AiExecutionMode.PREFER_CLOUD_OFFLOAD) {
            if (!cloudProvider.isAvailable()) {
                return prependFallbackNotice(
                    cloudReason = "no valid HTTPS cloud server configured",
                    fallback = localProvider.summarize(title, bulletPoints)
                )
            }
            return when (val cloudOutcome = cloudProvider.summarize(title, bulletPoints)) {
                is AiInferenceOutcome.Success -> cloudOutcome
                is AiInferenceOutcome.Unavailable -> prependFallbackNotice(
                    cloudReason = cloudOutcome.reason,
                    fallback = localProvider.summarize(title, bulletPoints)
                )
                is AiInferenceOutcome.Error -> prependFallbackNotice(
                    cloudReason = cloudOutcome.message,
                    fallback = localProvider.summarize(title, bulletPoints)
                )
            }
        }
        return localProvider.summarize(title, bulletPoints)
    }

    private fun prependFallbackNotice(
        cloudReason: String,
        fallback: AiInferenceOutcome
    ): AiInferenceOutcome {
        val notice = "Cloud offload unavailable ($cloudReason) — switched to offline mode."
        return when (fallback) {
            is AiInferenceOutcome.Success -> AiInferenceOutcome.Success(
                fallback.result.copy(source = "${fallback.result.source} (offline fallback)")
            )
            is AiInferenceOutcome.Unavailable -> AiInferenceOutcome.Unavailable(
                "$notice\n\n${fallback.reason}"
            )
            is AiInferenceOutcome.Error -> AiInferenceOutcome.Error(
                "$notice\n\n${fallback.message}"
            )
        }
    }
}
