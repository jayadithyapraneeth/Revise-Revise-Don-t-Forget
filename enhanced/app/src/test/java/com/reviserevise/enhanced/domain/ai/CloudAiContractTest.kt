package com.reviserevise.enhanced.domain.ai

import com.reviserevise.enhanced.domain.model.AiExecutionMode
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudAiContractTest {

    @Test
    fun normalizeBaseUrl_enforcesHttpsAndNoCredentialsOrSpaces() {
        assertEquals("https://ai.example.com", CloudAiContract.normalizeBaseUrl("  https://ai.example.com/  "))
        assertNull(CloudAiContract.normalizeBaseUrl("http://ai.example.com"))
        assertNull(CloudAiContract.normalizeBaseUrl("https://user:pass@ai.example.com"))
        assertNull(CloudAiContract.normalizeBaseUrl("https://ai example.com"))
        assertNull(CloudAiContract.normalizeBaseUrl(""))
    }

    @Test
    fun buildUrls_appendsExpectedPathsCleanly() {
        assertEquals("https://ai.example.com/v1/summarize", CloudAiContract.buildSummarizeUrl("https://ai.example.com/"))
        assertEquals("https://ai.example.com/v1/summarize", CloudAiContract.buildSummarizeUrl("https://ai.example.com/v1/summarize"))
        assertEquals("https://ai.example.com/health", CloudAiContract.buildHealthUrl("https://ai.example.com/"))
        assertEquals("https://ai.example.com/health", CloudAiContract.buildHealthUrl("https://ai.example.com/v1/summarize"))
    }

    @Test
    fun buildRequestJson_serializesExpectedSchemaFields() {
        val raw = CloudAiContract.buildRequestJson("Room DB", "- Enforce foreign keys")
        val obj = JSONObject(raw)
        assertEquals(CloudAiContract.SCHEMA_VERSION, obj.getInt("schema_version"))
        assertEquals(CloudAiContract.TASK_SUMMARIZE, obj.getString("task"))
        assertEquals("Room DB", obj.getString("title"))
        assertEquals("- Enforce foreign keys", obj.getString("notes"))
    }

    @Test
    fun parseResponseJson_handlesValidInvalidAndOversizedPayloads() {
        val ok = CloudAiContract.parseResponseJson(
            """{"summary":"Key takeaway","assignments":"Read Ch.2","pending_tasks":"Practice SQL","subjects":"Android"}"""
        )
        assertTrue(ok is ParseCloudResponseResult.Success)
        val result = (ok as ParseCloudResponseResult.Success).result
        assertEquals("Key takeaway", result.summary)
        assertEquals("Read Ch.2", result.assignments)
        assertEquals("Practice SQL", result.pendingTasks)
        assertEquals("Android", result.subjects)

        val minimal = CloudAiContract.parseResponseJson("""{"summary":"Only summary"}""")
        assertTrue(minimal is ParseCloudResponseResult.Success)
        assertEquals("", (minimal as ParseCloudResponseResult.Success).result.assignments)

        assertTrue(CloudAiContract.parseResponseJson("""{"assignments":"Missing summary"}""") is ParseCloudResponseResult.Error)
        assertTrue(CloudAiContract.parseResponseJson("{invalid-json") is ParseCloudResponseResult.Error)
        assertTrue(CloudAiContract.parseResponseJson("   ") is ParseCloudResponseResult.Error)

        val huge = "x".repeat(CloudAiContract.MAX_SUMMARY_CHARS + 500)
        val clamped = CloudAiContract.parseResponseJson("""{"summary":"$huge"}""") as ParseCloudResponseResult.Success
        assertEquals(CloudAiContract.MAX_SUMMARY_CHARS, clamped.result.summary.length)
    }

    @Test
    fun coordinator_localOnlyNeverCallsCloud() = runBlocking {
        var cloudCalled = false
        val local = FakeProvider(
            name = "Local",
            available = true,
            outcome = AiInferenceOutcome.Success(
                StructuredSummaryResult("local summary", "", "", "", "Local")
            )
        )
        val cloud = object : AiInferenceProvider {
            override val name = "Cloud"
            override suspend fun isAvailable(): Boolean {
                cloudCalled = true
                return true
            }
            override suspend fun summarize(title: String, bulletPoints: String): AiInferenceOutcome {
                cloudCalled = true
                return AiInferenceOutcome.Success(StructuredSummaryResult("cloud", "", "", "", "Cloud"))
            }
        }
        val coordinator = AiInferenceCoordinator(local, cloud)
        val out = coordinator.summarize("T", "B", AiExecutionMode.LOCAL_ONLY)
        assertFalse(cloudCalled)
        assertEquals("local summary", (out as AiInferenceOutcome.Success).result.summary)
    }

    @Test
    fun coordinator_cloudSuccessReturnedAndFailureFallsBackToLocal() = runBlocking {
        val local = FakeProvider(
            name = "Local",
            available = true,
            outcome = AiInferenceOutcome.Unavailable("No native runtime yet")
        )
        val workingCloud = FakeProvider(
            name = "Cloud",
            available = true,
            outcome = AiInferenceOutcome.Success(
                StructuredSummaryResult("fast cloud summary", "", "", "", "Cloud")
            )
        )
        val cloudOkOut = AiInferenceCoordinator(local, workingCloud)
            .summarize("T", "B", AiExecutionMode.PREFER_CLOUD_OFFLOAD)
        assertEquals("fast cloud summary", (cloudOkOut as AiInferenceOutcome.Success).result.summary)

        val failingCloud = FakeProvider(
            name = "Cloud",
            available = true,
            outcome = AiInferenceOutcome.Error("Connection timed out")
        )
        val fallbackOut = AiInferenceCoordinator(local, failingCloud)
            .summarize("T", "B", AiExecutionMode.PREFER_CLOUD_OFFLOAD)
        assertTrue(fallbackOut is AiInferenceOutcome.Unavailable)
        val reason = (fallbackOut as AiInferenceOutcome.Unavailable).reason
        assertTrue(reason.contains("switched to offline mode"))
        assertTrue(reason.contains("Connection timed out"))
        assertTrue(reason.contains("No native runtime yet"))
    }

    private class FakeProvider(
        override val name: String,
        private val available: Boolean,
        private val outcome: AiInferenceOutcome
    ) : AiInferenceProvider {
        override suspend fun isAvailable(): Boolean = available
        override suspend fun summarize(title: String, bulletPoints: String): AiInferenceOutcome = outcome
    }
}
