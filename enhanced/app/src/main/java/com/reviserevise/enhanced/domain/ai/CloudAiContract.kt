package com.reviserevise.enhanced.domain.ai

import org.json.JSONObject

sealed class ParseCloudResponseResult {
    data class Success(val result: StructuredSummaryResult) : ParseCloudResponseResult()
    data class Error(val reason: String) : ParseCloudResponseResult()
}

/**
 * Pure Kotlin request/response contract for the optional remote Cloud AI compute offload server.
 *
 * - Strictly optional (local/offline GGUF remains the primary mode).
 * - Stateless compute offload only: no user accounts, login tokens, or Firebase auth.
 * - Zero hardcoded server URLs or API keys in source control.
 */
object CloudAiContract {
    const val SCHEMA_VERSION = 1
    const val TASK_SUMMARIZE = "summarize_study_notes"
    const val SUMMARIZE_PATH = "/v1/summarize"
    const val HEALTH_PATH = "/health"

    const val MAX_RESPONSE_BYTES = 256L * 1024L // 256 KB hard cap
    const val MAX_REQUEST_NOTES_CHARS = 16_000
    const val MAX_SUMMARY_CHARS = 8_000
    const val MAX_SECTION_CHARS = 4_000

    /**
     * Validates and normalizes an HTTPS base endpoint URL.
     * Rejects cleartext HTTP, blank strings, whitespace, or embedded userinfo credentials.
     */
    fun normalizeBaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
        if (!LocalModelCatalog.isValidHttpsUrl(trimmed)) return null
        val authority = trimmed.substringAfter("://").substringBefore('/')
        if (authority.contains('@')) return null
        return trimmed
    }

    fun buildSummarizeUrl(rawBaseUrl: String): String? {
        val base = normalizeBaseUrl(rawBaseUrl) ?: return null
        return if (base.endsWith(SUMMARIZE_PATH)) base else "$base$SUMMARIZE_PATH"
    }

    fun buildHealthUrl(rawBaseUrl: String): String? {
        val base = normalizeBaseUrl(rawBaseUrl) ?: return null
        val root = if (base.endsWith(SUMMARIZE_PATH)) base.removeSuffix(SUMMARIZE_PATH) else base
        return "$root$HEALTH_PATH"
    }

    fun buildRequestJson(title: String, bulletPoints: String): String {
        val safeTitle = title.trim().take(300)
        val safeNotes = bulletPoints.trim().take(MAX_REQUEST_NOTES_CHARS)
        return JSONObject()
            .put("schema_version", SCHEMA_VERSION)
            .put("task", TASK_SUMMARIZE)
            .put("title", safeTitle)
            .put("notes", safeNotes)
            .toString()
    }

    fun parseResponseJson(
        rawJson: String,
        sourceLabel: String = "Optional Cloud AI Server"
    ): ParseCloudResponseResult {
        if (rawJson.isBlank()) {
            return ParseCloudResponseResult.Error("Cloud server returned an empty response.")
        }
        return try {
            val obj = JSONObject(rawJson)
            val summary = obj.optString("summary", "").trim()
            if (summary.isEmpty()) {
                return ParseCloudResponseResult.Error("Cloud response did not include a summary field.")
            }
            ParseCloudResponseResult.Success(
                StructuredSummaryResult(
                    summary = summary.take(MAX_SUMMARY_CHARS),
                    assignments = obj.optString("assignments", "").trim().take(MAX_SECTION_CHARS),
                    pendingTasks = obj.optString("pending_tasks", "").trim().take(MAX_SECTION_CHARS),
                    subjects = obj.optString("subjects", "").trim().take(MAX_SECTION_CHARS),
                    source = sourceLabel
                )
            )
        } catch (e: Exception) {
            ParseCloudResponseResult.Error("Cloud server returned invalid JSON.")
        }
    }
}
