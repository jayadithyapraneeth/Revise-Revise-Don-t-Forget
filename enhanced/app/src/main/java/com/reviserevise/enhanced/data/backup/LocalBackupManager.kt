package com.reviserevise.enhanced.data.backup

import com.reviserevise.enhanced.domain.model.RevisionSchedule
import com.reviserevise.enhanced.domain.model.RevisionStatus
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

data class BackupTopicRecord(
    val id: String,
    val title: String,
    val bulletPoints: String,
    val createdDate: LocalDate,
    val summaryText: String?,
    val assignments: String?,
    val pendingTasks: String?,
    val subjects: String?,
    val schedule: RevisionSchedule
)

sealed class ParseBackupResult {
    data class Success(val exportedAt: String, val records: List<BackupTopicRecord>) : ParseBackupResult()
    data class Error(val message: String) : ParseBackupResult()
}

data class RestoreSummary(
    val restoredCount: Int,
    val skippedDuplicateCount: Int
)

/**
 * Local-first JSON backup serializer & validator (no cloud account or external server needed).
 * Preserves all topics, topic content, AI summaries, and exact Day 1 / 3 / 7 / 14 schedule dates/statuses.
 */
object LocalBackupManager {
    const val BACKUP_FORMAT_VERSION = 1

    fun serializeToJson(topics: List<TopicWithSchedule>, exportedAtIsoDate: String): String {
        val root = JSONObject()
        root.put("formatVersion", BACKUP_FORMAT_VERSION)
        root.put("exportedAt", exportedAtIsoDate)

        val items = JSONArray()
        for (item in topics) {
            val obj = JSONObject()
            obj.put("id", item.topic.id)
            obj.put("title", item.topic.title)
            obj.put("bulletPoints", item.topic.bulletPoints)
            obj.put("createdDate", item.topic.createdDate.toString())
            obj.put("summaryText", item.topic.summaryText ?: JSONObject.NULL)
            obj.put("assignments", item.topic.assignments ?: JSONObject.NULL)
            obj.put("pendingTasks", item.topic.pendingTasks ?: JSONObject.NULL)
            obj.put("subjects", item.topic.subjects ?: JSONObject.NULL)

            val schedule = JSONObject()
            schedule.put("dateAdded", item.schedule.dateAdded.toString())
            schedule.put("firstDate", item.schedule.firstDate.toString())
            schedule.put("firstStatus", item.schedule.firstStatus.name)
            schedule.put("secondDate", item.schedule.secondDate.toString())
            schedule.put("secondStatus", item.schedule.secondStatus.name)
            schedule.put("thirdDate", item.schedule.thirdDate.toString())
            schedule.put("thirdStatus", item.schedule.thirdStatus.name)
            obj.put("schedule", schedule)
            items.put(obj)
        }
        root.put("topics", items)
        return root.toString(2)
    }

    fun parseFromJson(json: String): ParseBackupResult {
        return try {
            val root = JSONObject(json)
            val version = root.optInt("formatVersion", -1)
            if (version != BACKUP_FORMAT_VERSION) {
                return ParseBackupResult.Error(
                    "Unsupported backup version ($version). Expected version $BACKUP_FORMAT_VERSION."
                )
            }
            val exportedAt = root.optString("exportedAt", "")
            val items = root.optJSONArray("topics")
                ?: return ParseBackupResult.Error("Backup file is missing the 'topics' array.")

            val records = mutableListOf<BackupTopicRecord>()
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i)
                    ?: return ParseBackupResult.Error("Invalid entry at index $i.")

                val title = obj.optString("title", "").trim()
                val bulletPoints = obj.optString("bulletPoints", "").trim()
                if (title.isEmpty() || bulletPoints.isEmpty()) {
                    return ParseBackupResult.Error("Topic at index $i is missing a title or content.")
                }

                val id = obj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() }
                val createdDate = try {
                    LocalDate.parse(obj.getString("createdDate"))
                } catch (_: Exception) {
                    return ParseBackupResult.Error("Topic '$title' has an invalid createdDate.")
                }
                val schedObj = obj.optJSONObject("schedule")
                    ?: return ParseBackupResult.Error("Topic '$title' is missing its schedule object.")

                val schedule = try {
                    RevisionSchedule(
                        topicId = id,
                        dateAdded = LocalDate.parse(schedObj.getString("dateAdded")),
                        firstDate = LocalDate.parse(schedObj.getString("firstDate")),
                        firstStatus = parseStatus(schedObj.optString("firstStatus", "SCHEDULED")),
                        secondDate = LocalDate.parse(schedObj.getString("secondDate")),
                        secondStatus = parseStatus(schedObj.optString("secondStatus", "SCHEDULED")),
                        thirdDate = LocalDate.parse(schedObj.getString("thirdDate")),
                        thirdStatus = parseStatus(schedObj.optString("thirdStatus", "SCHEDULED"))
                    )
                } catch (_: Exception) {
                    return ParseBackupResult.Error("Topic '$title' has an invalid schedule date.")
                }

                records.add(
                    BackupTopicRecord(
                        id = id,
                        title = title,
                        bulletPoints = bulletPoints,
                        createdDate = createdDate,
                        summaryText = obj.optNullableString("summaryText"),
                        assignments = obj.optNullableString("assignments"),
                        pendingTasks = obj.optNullableString("pendingTasks"),
                        subjects = obj.optNullableString("subjects"),
                        schedule = schedule
                    )
                )
            }
            ParseBackupResult.Success(exportedAt = exportedAt, records = records)
        } catch (e: Exception) {
            ParseBackupResult.Error("Could not read backup file: ${e.message ?: "invalid JSON"}")
        }
    }

    private fun parseStatus(raw: String): RevisionStatus {
        return runCatching { RevisionStatus.valueOf(raw) }.getOrDefault(RevisionStatus.SCHEDULED)
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").takeIf { it.isNotEmpty() }
    }
}
