package com.reviserevise.enhanced.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelCatalogTest {

    @Test
    fun isValidHttpsUrl_enforcesHttpsAndHost() {
        assertTrue(LocalModelCatalog.isValidHttpsUrl("https://huggingface.co/model.gguf"))
        assertFalse(LocalModelCatalog.isValidHttpsUrl("http://huggingface.co/model.gguf"))
        assertFalse(LocalModelCatalog.isValidHttpsUrl("https://"))
        assertFalse(LocalModelCatalog.isValidHttpsUrl("not-a-url"))
    }

    @Test
    fun hasGgufMagicBytes_validatesExactFourByteHeader() {
        assertTrue(LocalModelCatalog.hasGgufMagicBytes("GGUF\u0003\u0000\u0000\u0000".toByteArray()))
        assertFalse(LocalModelCatalog.hasGgufMagicBytes("<!DO".toByteArray()))
        assertFalse(LocalModelCatalog.hasGgufMagicBytes("GGU".toByteArray()))
    }

    @Test
    fun matchesSha256_handlesOptionalAndCaseInsensitiveChecksums() {
        assertTrue(LocalModelCatalog.matchesSha256("abc123", null))
        assertTrue(LocalModelCatalog.matchesSha256("abc123", ""))
        assertTrue(LocalModelCatalog.matchesSha256("ABCDEF", "abcdef"))
        assertFalse(LocalModelCatalog.matchesSha256("abcdef", "123456"))
    }

    @Test
    fun hasSufficientStorage_requiresHeadroomBuffer() {
        val modelBytes = 1000L * 1024L * 1024L
        assertTrue(LocalModelCatalog.hasSufficientStorage(modelBytes + LocalModelCatalog.SAFETY_BUFFER_BYTES, modelBytes))
        assertFalse(LocalModelCatalog.hasSufficientStorage(modelBytes + 10L, modelBytes))
    }

    @Test
    fun sanitizeFileName_stripsTraversalAndEnsuresGgufExtension() {
        assertEquals("my_model.gguf", LocalModelCatalog.sanitizeFileName("../secret/my model.gguf"))
        assertEquals("qwen.gguf", LocalModelCatalog.sanitizeFileName("qwen"))
        assertEquals("imported_model.gguf", LocalModelCatalog.sanitizeFileName(""))
    }

    @Test
    fun isAbiSupported_acceptsOnly64BitAbis() {
        assertTrue(LocalModelCatalog.isAbiSupported(listOf("arm64-v8a", "armeabi-v7a")))
        assertTrue(LocalModelCatalog.isAbiSupported(listOf("x86_64")))
        assertFalse(LocalModelCatalog.isAbiSupported(listOf("armeabi-v7a", "x86")))
    }

    @Test
    fun buildSummaryPrompt_formatsQwenAndGemmaTemplates() {
        val (qwenPrompt, qwenStop) = LocalModelCatalog.buildSummaryPrompt(
            title = "SQLite FKs",
            bulletPoints = "- Enable PRAGMA foreign_keys",
            family = PromptFamily.CHAT_ML
        )
        assertTrue(qwenPrompt.contains("<|im_start|>assistant"))
        assertEquals("<|im_end|>", qwenStop)

        val (gemmaPrompt, gemmaStop) = LocalModelCatalog.buildSummaryPrompt(
            title = "SQLite FKs",
            bulletPoints = "- Enable PRAGMA foreign_keys",
            family = PromptFamily.GEMMA
        )
        assertTrue(gemmaPrompt.contains("<start_of_turn>model"))
        assertEquals("<end_of_turn>", gemmaStop)
    }

    @Test
    fun buildSummaryPrompt_structuredModeIncludesFourSections() {
        val (prompt, stop) = LocalModelCatalog.buildSummaryPrompt(
            title = "OS Lab",
            bulletPoints = "- Submit scheduling report by Friday",
            family = PromptFamily.CHAT_ML,
            structured = true
        )
        assertTrue(prompt.contains("### Summary"))
        assertTrue(prompt.contains("### Assignments"))
        assertTrue(prompt.contains("### Pending Tasks"))
        assertTrue(prompt.contains("### Subjects"))
        assertEquals("<|im_end|>", stop)
    }

    @Test
    fun cleanGeneratedSummary_stripsStopTokensAndPrefixes() {
        val raw = "Summary: • First point\\n• Second point<|im_end|>"
        assertEquals(
            "• First point\n• Second point",
            LocalModelCatalog.cleanGeneratedSummary(raw, "<|im_end|>")
        )
    }
}
