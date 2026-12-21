package com.reviserevise.enhanced.data.backup

import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-first JSON backup serializer (no cloud account or external server needed).
 * Stage 3 will wire this directly to Android's Storage Access Framework (CreateDocument / OpenDocument).
 */
object LocalBackupManager {
    private const val BACKUP_FORMAT_VERSION = 1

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
}
