package com.reviserevise.enhanced.domain.model

import java.time.LocalDate

enum class RevisionStage(val dayNumber: Int, val offsetDaysFromStudy: Long) {
    /** Exposure 2: Day 3 (added date + 2 days — preserved from original MVP) */
    FIRST(dayNumber = 3, offsetDaysFromStudy = 2),

    /** Exposure 3: Day 7 (added date + 6 days — preserved from original MVP) */
    SECOND(dayNumber = 7, offsetDaysFromStudy = 6),

    /** Exposure 4: Day 14 (added date + 13 days — preserved from original MVP) */
    THIRD(dayNumber = 14, offsetDaysFromStudy = 13)
}

enum class RevisionStatus {
    SCHEDULED,
    COMPLETED,
    OVERDUE
}

enum class SummaryStatus {
    NONE,
    GENERATING,
    READY,
    FAILED
}

enum class AiExecutionMode {
    /** Default: strictly offline on-device GGUF inference */
    LOCAL_ONLY,

    /** Optional future mode: try remote high-compute server first for lower latency, fallback to local */
    PREFER_CLOUD_OFFLOAD
}

enum class SummaryStyle(val label: String, val description: String) {
    AUTO_SMART(
        label = "Auto (Smart)",
        description = "Uses a short prompt for theory topics and 4-section extraction when task keywords appear."
    ),
    CONCISE(
        label = "Concise",
        description = "Always generates a quick overview and subjects (fastest, lowest battery use)."
    ),
    STRUCTURED_4_SECTION(
        label = "Structured 4-Section",
        description = "Always requests Summary, Assignments, Pending Tasks, and Subjects."
    )
}

enum class TopicRevisionBadge {
    OVERDUE,
    DUE_TODAY,
    DONE_TODAY,
    ALL_COMPLETED,
    UPCOMING
}

data class Topic(
    val id: String,
    val title: String,
    val bulletPoints: String,
    val createdDate: LocalDate,
    val summaryText: String?,
    val assignments: String?,
    val pendingTasks: String?,
    val subjects: String?,
    val summaryStatus: SummaryStatus,
    val summaryUpdatedDate: LocalDate?,
    val contentHash: Int
)

data class RevisionSchedule(
    val topicId: String,
    val dateAdded: LocalDate,
    val firstDate: LocalDate,
    val firstStatus: RevisionStatus,
    val secondDate: LocalDate,
    val secondStatus: RevisionStatus,
    val thirdDate: LocalDate,
    val thirdStatus: RevisionStatus
)

data class TopicWithSchedule(
    val topic: Topic,
    val schedule: RevisionSchedule,
    val imagePaths: List<String> = emptyList()
)

data class DashboardStats(
    val dueTodayCount: Int,
    val overdueCount: Int,
    val completedTodayCount: Int,
    val addedTodayCount: Int
)
