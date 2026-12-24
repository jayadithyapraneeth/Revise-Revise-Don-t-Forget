package com.reviserevise.enhanced.domain.ai

import com.reviserevise.enhanced.domain.model.SummaryStatus
import com.reviserevise.enhanced.domain.model.SummaryStyle
import com.reviserevise.enhanced.domain.model.TopicWithSchedule

data class AggregatedDigest(
    val title: String,
    val body: String,
    val totalCount: Int,
    val readyCount: Int,
    val generatingCount: Int,
    val missingTopicIds: List<String>
)

/**
 * Pure Kotlin helpers for:
 * - Zero-overhead task keyword detection (<1 ms) to choose concise vs 4-section prompts
 * - Resilient parsing of 4-section model output (handles drifted markdown & strips "None")
 * - Scoped cache keys and instant aggregation for Today's New Topics / Today's Revisions digests
 */
object SummaryDigestEngine {

    const val TYPE_ADDED_TODAY = "added_today"
    const val TYPE_REVISION_TODAY = "revision_today"

    private val TASK_KEYWORD_REGEX = Regex(
        pattern = """\b(assignments?|homeworks?|submit(?:ted|ting|s|sion)?|deadlines?|due|exams?|quizzes|quiz|projects?|labs?|todos?|to-do|pending|reminders?|deliverables?|worksheets?|presentations?|reports?|essays?|must\s+finish|need\s+to\s+complete)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val HEADING_REGEX = Regex(
        pattern = """^(?:#{1,4}\s*|\*{1,2}|_{1,2})?(?:\d+\.\s*)?(summary|overview|assignments?|upcoming\s+assignments?|pending\s+tasks?|tasks?|subjects?(?:\s+covered)?)(?:\s*:\s*|\*{1,2}|_{1,2})?\s*:?\s*$""",
        option = RegexOption.IGNORE_CASE
    )

    private val INLINE_HEADING_REGEX = Regex(
        pattern = """^(?:#{1,4}\s*|\*{1,2})?(?:\d+\.\s*)?(summary|overview|assignments?|upcoming\s+assignments?|pending\s+tasks?|tasks?|subjects?(?:\s+covered)?)(?:\*{1,2})?\s*:\s*(.+)$""",
        option = RegexOption.IGNORE_CASE
    )

    fun containsTaskKeywords(title: String, content: String): Boolean {
        return TASK_KEYWORD_REGEX.containsMatchIn(title) || TASK_KEYWORD_REGEX.containsMatchIn(content)
    }

    fun shouldUseStructuredPrompt(
        style: SummaryStyle,
        title: String,
        content: String
    ): Boolean = when (style) {
        SummaryStyle.CONCISE -> false
        SummaryStyle.STRUCTURED_4_SECTION -> true
        SummaryStyle.AUTO_SMART -> containsTaskKeywords(title, content)
    }

    /**
     * Parses raw model output into structured fields without throwing on small-model formatting drift.
     * Falls back cleanly to placing the whole cleaned output into [StructuredSummaryResult.summary].
     */
    fun parseStructuredOutput(
        rawText: String,
        stopToken: String,
        source: String
    ): StructuredSummaryResult {
        val cleaned = LocalModelCatalog.cleanGeneratedSummary(rawText, stopToken)
        if (cleaned.isEmpty()) {
            return StructuredSummaryResult("", "", "", "", source)
        }

        val sections = mutableMapOf<String, MutableList<String>>()
        var currentKey: String? = null
        var sawAnyHeading = false

        for (rawLine in cleaned.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                if (currentKey != null && sections[currentKey]?.isNotEmpty() == true) {
                    sections.getOrPut(currentKey!!) { mutableListOf() }.add("")
                }
                continue
            }

            val headingMatch = HEADING_REGEX.matchEntire(line)
            if (headingMatch != null) {
                currentKey = normalizeSectionKey(headingMatch.groupValues[1])
                sawAnyHeading = true
                sections.getOrPut(currentKey!!) { mutableListOf() }
                continue
            }

            val inlineMatch = INLINE_HEADING_REGEX.matchEntire(line)
            if (inlineMatch != null) {
                currentKey = normalizeSectionKey(inlineMatch.groupValues[1])
                sawAnyHeading = true
                val inlineValue = inlineMatch.groupValues[2].trim()
                if (inlineValue.isNotEmpty()) {
                    sections.getOrPut(currentKey!!) { mutableListOf() }.add(inlineValue)
                }
                continue
            }

            if (currentKey != null) {
                sections.getOrPut(currentKey!!) { mutableListOf() }.add(line)
            } else {
                sections.getOrPut("summary") { mutableListOf() }.add(line)
            }
        }

        if (!sawAnyHeading) {
            return StructuredSummaryResult(
                summary = cleaned,
                assignments = "",
                pendingTasks = "",
                subjects = "",
                source = source
            )
        }

        val summary = sanitizeSectionText(sections["summary"].orEmpty())
        val assignments = sanitizeOptionalSection(sections["assignments"].orEmpty())
        val pendingTasks = sanitizeOptionalSection(sections["pending_tasks"].orEmpty())
        val subjects = sanitizeOptionalSection(sections["subjects"].orEmpty())

        return StructuredSummaryResult(
            summary = summary.ifBlank { cleaned },
            assignments = assignments,
            pendingTasks = pendingTasks,
            subjects = subjects,
            source = source
        )
    }

    private fun normalizeSectionKey(raw: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("assignment") -> "assignments"
            lower.contains("task") -> "pending_tasks"
            lower.contains("subject") -> "subjects"
            else -> "summary"
        }
    }

    private fun sanitizeSectionText(lines: List<String>): String {
        return lines.joinToString("\n").trim()
    }

    private fun sanitizeOptionalSection(lines: List<String>): String {
        val joined = lines
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { isPlaceholderValue(it) }
            .joinToString("\n")
            .trim()
        return if (isPlaceholderValue(joined)) "" else joined
    }

    private fun isPlaceholderValue(raw: String): Boolean {
        val normalized = raw
            .replace(Regex("""^[•\-*]\s*"""), "")
            .trim()
            .trimEnd('.', ',', ';')
            .lowercase()
        return normalized.isEmpty() ||
            normalized == "none" ||
            normalized == "none listed" ||
            normalized == "none mentioned" ||
            normalized == "no assignments" ||
            normalized == "no pending tasks" ||
            normalized == "n/a" ||
            normalized == "na" ||
            normalized == "not applicable" ||
            normalized == "not specified" ||
            normalized == "nil" ||
            normalized == "-"
    }

    /**
     * Scoped cache key covering ONLY the topics participating in the digest, fixing the original
     * MVP's overly broad table scan on unrelated edits.
     */
    fun buildScopedStateKey(type: String, topics: List<TopicWithSchedule>): String {
        val sortedSignature = topics
            .sortedBy { it.topic.id }
            .joinToString("|") { item ->
                val t = item.topic
                "${t.id}:${t.contentHash}:${t.summaryStatus.name}:${t.summaryUpdatedDate ?: ""}:${t.summaryText?.length ?: 0}:${t.assignments?.length ?: 0}:${t.pendingTasks?.length ?: 0}:${t.subjects?.length ?: 0}"
            }
        return "v1:$type:${topics.size}:${sortedSignature.hashCode()}"
    }

    /**
     * Instantly aggregates saved per-topic AI summaries into a clean read-only daily digest
     * without running an extra multi-topic LLM call.
     */
    fun aggregateDigest(title: String, targetTopics: List<TopicWithSchedule>): AggregatedDigest {
        if (targetTopics.isEmpty()) {
            return AggregatedDigest(
                title = title,
                body = "No topics match this digest right now.",
                totalCount = 0,
                readyCount = 0,
                generatingCount = 0,
                missingTopicIds = emptyList()
            )
        }

        val ready = targetTopics.filter { !it.topic.summaryText.isNullOrBlank() }
        val generating = targetTopics.filter { it.topic.summaryStatus == SummaryStatus.GENERATING }
        val missing = targetTopics.filter {
            it.topic.summaryText.isNullOrBlank() && it.topic.summaryStatus != SummaryStatus.GENERATING
        }

        val sb = StringBuilder()
        if (ready.isNotEmpty()) {
            sb.append("Overview\n")
            for (item in ready) {
                sb.append("• ").append(item.topic.title).append(": ")
                    .append(item.topic.summaryText.orEmpty().trim())
                    .append("\n\n")
            }

            val assignments = ready.filter { !it.topic.assignments.isNullOrBlank() }
            if (assignments.isNotEmpty()) {
                sb.append("Upcoming Assignments\n")
                for (item in assignments) {
                    sb.append("• ").append(item.topic.title).append(": ")
                        .append(item.topic.assignments.orEmpty().trim())
                        .append("\n")
                }
                sb.append("\n")
            }

            val tasks = ready.filter { !it.topic.pendingTasks.isNullOrBlank() }
            if (tasks.isNotEmpty()) {
                sb.append("Pending Tasks\n")
                for (item in tasks) {
                    sb.append("• ").append(item.topic.title).append(": ")
                        .append(item.topic.pendingTasks.orEmpty().trim())
                        .append("\n")
                }
                sb.append("\n")
            }

            val subjects = ready.filter { !it.topic.subjects.isNullOrBlank() }
            if (subjects.isNotEmpty()) {
                sb.append("Subjects Covered\n")
                for (item in subjects) {
                    sb.append("• ").append(item.topic.title).append(": ")
                        .append(item.topic.subjects.orEmpty().trim())
                        .append("\n")
                }
                sb.append("\n")
            }
        } else if (generating.isNotEmpty()) {
            sb.append("Generating AI summaries in the background. Check back shortly.")
        } else {
            sb.append("No AI summaries have been generated for these topics yet.")
        }

        if (generating.isNotEmpty() && ready.isNotEmpty()) {
            sb.append("\n${generating.size} topic(s) currently generating...")
        }
        if (missing.isNotEmpty()) {
            sb.append("\n${missing.size} topic(s) do not have a saved summary yet.")
        }

        return AggregatedDigest(
            title = title,
            body = sb.toString().trim(),
            totalCount = targetTopics.size,
            readyCount = ready.size,
            generatingCount = generating.size,
            missingTopicIds = missing.map { it.topic.id }
        )
    }
}
