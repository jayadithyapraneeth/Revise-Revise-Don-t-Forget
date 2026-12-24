package com.reviserevise.enhanced.domain.ai

import com.reviserevise.enhanced.domain.model.SummaryStatus
import com.reviserevise.enhanced.domain.model.SummaryStyle
import com.reviserevise.enhanced.domain.model.Topic
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SummaryDigestEngineTest {

    private fun makeItem(
        id: String,
        title: String,
        bulletPoints: String = "Content for $id",
        summaryText: String? = null,
        assignments: String? = null,
        pendingTasks: String? = null,
        subjects: String? = null,
        summaryStatus: SummaryStatus = SummaryStatus.NONE
    ): TopicWithSchedule {
        val studyDate = LocalDate.of(2026, 4, 10)
        return TopicWithSchedule(
            topic = Topic(
                id = id,
                title = title,
                bulletPoints = bulletPoints,
                createdDate = studyDate,
                summaryText = summaryText,
                assignments = assignments,
                pendingTasks = pendingTasks,
                subjects = subjects,
                summaryStatus = summaryStatus,
                summaryUpdatedDate = if (summaryText != null) studyDate else null,
                contentHash = (title + bulletPoints).hashCode()
            ),
            schedule = RevisionScheduleCalculator.createInitialSchedule(id, studyDate)
        )
    }

    @Test
    fun containsTaskKeywords_detectsActionItemsAndIgnoresPlainConcepts() {
        assertTrue(SummaryDigestEngine.containsTaskKeywords("DBMS Lecture", "Submit assignment by Friday"))
        assertTrue(SummaryDigestEngine.containsTaskKeywords("Quiz prep", "Review chapters 1-3"))
        assertTrue(SummaryDigestEngine.containsTaskKeywords("Lab 4", "Pending tasks: finish report"))
        assertFalse(SummaryDigestEngine.containsTaskKeywords("Binary Search", "Divide sorted array in half each step"))
    }

    @Test
    fun shouldUseStructuredPrompt_respectsAllSummaryStyles() {
        assertFalse(
            SummaryDigestEngine.shouldUseStructuredPrompt(
                SummaryStyle.CONCISE,
                "Homework 2",
                "Submit essay tomorrow"
            )
        )
        assertTrue(
            SummaryDigestEngine.shouldUseStructuredPrompt(
                SummaryStyle.STRUCTURED_4_SECTION,
                "Binary Search",
                "Logarithmic lookup in sorted arrays"
            )
        )
        assertTrue(
            SummaryDigestEngine.shouldUseStructuredPrompt(
                SummaryStyle.AUTO_SMART,
                "OS Lab",
                "Deadline is Monday"
            )
        )
        assertFalse(
            SummaryDigestEngine.shouldUseStructuredPrompt(
                SummaryStyle.AUTO_SMART,
                "OS Paging",
                "Maps virtual addresses to physical frames"
            )
        )
    }

    @Test
    fun parseStructuredOutput_parsesSectionsAndStripsPlaceholders() {
        val raw = """
            ### Summary
            Reviewed relational algebra joins and keys.
            ### Assignments
            Submit normalization worksheet on Friday.
            ### Pending Tasks
            None
            ### Subjects
            Databases
            <|im_end|>
        """.trimIndent()

        val result = SummaryDigestEngine.parseStructuredOutput(raw, "<|im_end|>", "Local")
        assertEquals("Reviewed relational algebra joins and keys.", result.summary)
        assertEquals("Submit normalization worksheet on Friday.", result.assignments)
        assertEquals("", result.pendingTasks)
        assertEquals("Databases", result.subjects)
        assertEquals("Local", result.source)
    }

    @Test
    fun parseStructuredOutput_handlesBoldAndInlineHeadings() {
        val raw = """
            **Summary:** Key graph traversal ideas.
            **Assignments:** N/A
            **Pending Tasks:**
            - Practice BFS template
            **Subjects Covered:** Algorithms
        """.trimIndent()

        val result = SummaryDigestEngine.parseStructuredOutput(raw, "<|im_end|>", "Local")
        assertEquals("Key graph traversal ideas.", result.summary)
        assertEquals("", result.assignments)
        assertEquals("- Practice BFS template", result.pendingTasks)
        assertEquals("Algorithms", result.subjects)
    }

    @Test
    fun parseStructuredOutput_fallsBackWhenHeadingsAreOmitted() {
        val raw = "Plain summary without markdown sections.<|im_end|>"
        val result = SummaryDigestEngine.parseStructuredOutput(raw, "<|im_end|>", "Local")
        assertEquals("Plain summary without markdown sections.", result.summary)
        assertEquals("", result.assignments)
        assertEquals("", result.pendingTasks)
        assertEquals("", result.subjects)
    }

    @Test
    fun buildScopedStateKey_isOrderIndependentAndSensitiveToContentChanges() {
        val a = makeItem("a", "Topic A", summaryText = "Summary A")
        val b = makeItem("b", "Topic B", summaryText = "Summary B")
        val bUpdated = makeItem("b", "Topic B", bulletPoints = "Updated content", summaryText = "Summary B")

        val keyAB = SummaryDigestEngine.buildScopedStateKey(SummaryDigestEngine.TYPE_ADDED_TODAY, listOf(a, b))
        val keyBA = SummaryDigestEngine.buildScopedStateKey(SummaryDigestEngine.TYPE_ADDED_TODAY, listOf(b, a))
        val keyOtherType = SummaryDigestEngine.buildScopedStateKey(SummaryDigestEngine.TYPE_REVISION_TODAY, listOf(a, b))
        val keyUpdated = SummaryDigestEngine.buildScopedStateKey(SummaryDigestEngine.TYPE_ADDED_TODAY, listOf(a, bUpdated))

        assertEquals(keyAB, keyBA)
        assertNotEquals(keyAB, keyOtherType)
        assertNotEquals(keyAB, keyUpdated)
    }

    @Test
    fun aggregateDigest_omitsEmptyOptionalSectionsAndTracksStatusCounts() {
        val ready = makeItem(
            id = "t1",
            title = "DBMS",
            summaryText = "Covers B-trees.",
            assignments = "Lab 2 due Tue",
            summaryStatus = SummaryStatus.READY
        )
        val generating = makeItem(
            id = "t2",
            title = "Networks",
            summaryStatus = SummaryStatus.GENERATING
        )
        val missing = makeItem(
            id = "t3",
            title = "Compilers",
            summaryStatus = SummaryStatus.NONE
        )

        val digest = SummaryDigestEngine.aggregateDigest(
            "Today's Revisions",
            listOf(ready, generating, missing)
        )

        assertEquals(3, digest.totalCount)
        assertEquals(1, digest.readyCount)
        assertEquals(1, digest.generatingCount)
        assertEquals(listOf("t3"), digest.missingTopicIds)
        assertTrue(digest.body.contains("Overview"))
        assertTrue(digest.body.contains("Upcoming Assignments"))
        assertFalse(digest.body.contains("Pending Tasks"))
        assertFalse(digest.body.contains("Subjects Covered"))
    }

    @Test
    fun aggregateDigest_handlesEmptyTopicList() {
        val digest = SummaryDigestEngine.aggregateDigest("Today's New Topics", emptyList())
        assertEquals(0, digest.totalCount)
        assertEquals(0, digest.readyCount)
        assertEquals(0, digest.generatingCount)
        assertTrue(digest.missingTopicIds.isEmpty())
    }
}
