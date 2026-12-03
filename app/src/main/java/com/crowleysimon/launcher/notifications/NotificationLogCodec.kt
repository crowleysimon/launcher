package com.crowleysimon.launcher.notifications

import org.json.JSONArray
import org.json.JSONObject

/** The log persists as one JSON array string; anything unreadable decodes to empty. */
object NotificationLogCodec {
    fun encode(entries: List<FilteredNotification>): String = JSONArray().apply {
        entries.forEach { entry ->
            put(
                JSONObject().apply {
                    put("key", entry.key)
                    put("package", entry.packageName)
                    entry.title?.let { put("title", it) }
                    entry.text?.let { put("text", it) }
                    put("postedAt", entry.postedAt)
                },
            )
        }
    }.toString()

    fun decode(raw: String?): List<FilteredNotification> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        FilteredNotification(
                            key = item.getString("key"),
                            packageName = item.getString("package"),
                            title = if (item.isNull("title")) null else item.optString("title"),
                            text = if (item.isNull("text")) null else item.optString("text"),
                            postedAt = item.optLong("postedAt"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
