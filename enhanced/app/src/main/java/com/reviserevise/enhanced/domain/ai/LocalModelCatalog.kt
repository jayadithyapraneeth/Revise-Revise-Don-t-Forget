package com.reviserevise.enhanced.domain.ai

import java.util.Locale

data class GgufModelSpec(
    val id: String,
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val approximateSizeBytes: Long,
    val expectedSha256: String? = null,
    val promptFamily: PromptFamily = PromptFamily.CHAT_ML
)

enum class PromptFamily {
    CHAT_ML, // Qwen / ChatML (<|im_start|> ... <|im_end|>)
    GEMMA    // Gemma (<start_of_turn> ... <end_of_turn>)
}

/**
 * Pure Kotlin catalog and validation helpers for on-device GGUF models
 * (zero Android dependencies — directly unit-testable).
 *
 * Single chosen runtime binding: `io.github.ljcamargo:llamacpp-kotlin:0.4.0`
 * (the exact proven library from the original MVP, exporting `org.nehuatl.llamacpp.LlamaAndroid`).
 */
object LocalModelCatalog {
    const val CHOSEN_RUNTIME_COORDINATE = "io.github.ljcamargo:llamacpp-kotlin:0.4.0"
    const val MODELS_DIR_NAME = "models"
    const val SAFETY_BUFFER_BYTES = 250L * 1024L * 1024L // 250 MB safety headroom
    const val MIN_VALID_GGUF_BYTES = 10L * 1024L * 1024L // reject tiny truncated/error files (<10 MB)

    private val SUPPORTED_64_BIT_ABIS = setOf("arm64-v8a", "x86_64")
    private val GGUF_MAGIC = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte())

    /**
     * Compact starter model matching the original MVP's preferred model choice.
     * Downloaded only on explicit user action (or imported offline via the file picker).
     */
    val starterModel = GgufModelSpec(
        id = "qwen2.5-1.5b-q4_k_m",
        displayName = "Qwen 2.5 1.5B Instruct (Q4_K_M)",
        fileName = "Qwen2.5-1.5B-Instruct-Q4_K_M.gguf",
        downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
        approximateSizeBytes = 986L * 1024L * 1024L,
        expectedSha256 = null, // Optional checksum: populate once pinned to a specific HF commit revision.
        promptFamily = PromptFamily.CHAT_ML
    )

    val curatedModels: List<GgufModelSpec> = listOf(starterModel)

    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val withoutScheme = trimmed.substringAfter("://")
        val host = withoutScheme.substringBefore('/').substringBefore('?').substringBefore(':')
        return host.isNotBlank() && host.contains('.')
    }

    fun hasGgufMagicBytes(header: ByteArray): Boolean {
        if (header.size < GGUF_MAGIC.size) return false
        for (i in GGUF_MAGIC.indices) {
            if (header[i] != GGUF_MAGIC[i]) return false
        }
        return true
    }

    /**
     * Compares SHA-256 hex digests when [expectedHex] is provided.
     * Returns true when no expected checksum is pinned (allowing magic-byte + size validation only).
     */
    fun matchesSha256(actualHex: String, expectedHex: String?): Boolean {
        val expected = expectedHex?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (expected.isEmpty()) return true
        return actualHex.trim().lowercase(Locale.ROOT) == expected
    }

    fun hasSufficientStorage(
        freeBytes: Long,
        requiredBytes: Long,
        safetyBufferBytes: Long = SAFETY_BUFFER_BYTES
    ): Boolean {
        val needed = requiredBytes.coerceAtLeast(0L) + safetyBufferBytes.coerceAtLeast(0L)
        return freeBytes >= needed
    }

    fun sanitizeFileName(rawName: String): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val withExt = if (cleaned.lowercase(Locale.ROOT).endsWith(".gguf")) cleaned else "$cleaned.gguf"
        return withExt.takeIf { it.length > 5 && !it.startsWith(".") } ?: "imported_model.gguf"
    }

    fun isAbiSupported(supportedAbis: Collection<String>): Boolean {
        return supportedAbis.any { it in SUPPORTED_64_BIT_ABIS }
    }

    fun inferPromptFamily(fileName: String): PromptFamily {
        return if (fileName.lowercase(Locale.ROOT).contains("gemma")) {
            PromptFamily.GEMMA
        } else {
            PromptFamily.CHAT_ML
        }
    }

    /**
     * Builds a non-destructive summarization prompt (preserves original MVP Qwen/Gemma formatting).
     * When [structured] is true, asks for Summary, Assignments, Pending Tasks, and Subjects sections.
     */
    fun buildSummaryPrompt(
        title: String,
        bulletPoints: String,
        family: PromptFamily,
        structured: Boolean = false
    ): Pair<String, String> {
        val system = if (structured) {
            "You are a precise study assistant. Extract facts strictly from the topic content without inventing anything. Reply using exactly these headings:\n### Summary\n### Assignments\n### Pending Tasks\n### Subjects\nWrite \"None\" for any section not present in the content."
        } else {
            "You are a precise study assistant. Summarize this revision topic into concise bullet points without inventing facts."
        }
        val user = if (structured) {
            "Topic: ${title.trim()}\n\nContent:\n${bulletPoints.trim()}\n\nFormat:\n### Summary\n\n### Assignments\n\n### Pending Tasks\n\n### Subjects"
        } else {
            "Topic: ${title.trim()}\n\nContent:\n${bulletPoints.trim()}"
        }
        return when (family) {
            PromptFamily.GEMMA -> {
                val prompt = "<start_of_turn>system\n$system<end_of_turn>\n" +
                    "<start_of_turn>user\n$user<end_of_turn>\n" +
                    "<start_of_turn>model\n"
                prompt to "<end_of_turn>"
            }
            PromptFamily.CHAT_ML -> {
                val prompt = "<|im_start|>system\n$system\n<|im_end|>\n" +
                    "<|im_start|>user\n$user\n<|im_end|>\n" +
                    "<|im_start|>assistant\n"
                prompt to "<|im_end|>"
            }
        }
    }

    /**
     * Strips model stop tokens, escaped newlines, and boilerplate prefixes from raw LLM output.
     */
    fun cleanGeneratedSummary(raw: String, stopToken: String): String {
        return raw
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace(stopToken, "")
            .replace("<end_of_turn>", "")
            .replace("<|im_end|>", "")
            .replace(Regex("(?i)^(Summary|Result|Here is the summary|Report):\\s*"), "")
            .trim()
    }

    fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.0f MB", mb)
        }
    }
}
