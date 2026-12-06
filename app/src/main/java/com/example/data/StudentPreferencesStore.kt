package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.model.StudentNotificationItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object StudentPreferencesSerializer {
    fun encodeClasses(classes: Set<String>): String {
        val array = JSONArray()
        SchoolClasses.classes.filter { it in classes }.forEach { array.put(it) }
        return array.toString()
    }

    fun decodeClasses(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val array = JSONArray(raw)
            buildSet {
                for (i in 0 until array.length()) {
                    val value = array.optString(i)
                    if (value in SchoolClasses.classes) add(value)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun encodeNotifications(items: List<StudentNotificationItem>): String {
        val array = JSONArray()
        items.take(MAX_NOTIFICATIONS).forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("message", item.message)
                    put("targetClass", item.targetClass)
                    put("section", item.section.name)
                    put("date", item.date)
                    put("timestampMillis", item.timestampMillis)
                    put("isRead", item.isRead)
                }
            )
        }
        return array.toString()
    }

    fun decodeNotifications(raw: String?): List<StudentNotificationItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val title = obj.optString("title")
                    if (id.isBlank() || title.isBlank()) continue
                    val section = SchoolSection.entries.firstOrNull {
                        it.name == obj.optString("section")
                    } ?: SchoolSection.ANNOUNCEMENTS
                    add(
                        StudentNotificationItem(
                            id = id,
                            title = title,
                            message = obj.optString("message"),
                            targetClass = obj.optString("targetClass", SchoolClasses.ALL_CLASSES),
                            section = section,
                            date = obj.optString("date"),
                            timestampMillis = obj.optLong("timestampMillis", 0L),
                            isRead = obj.optBoolean("isRead", false)
                        )
                    )
                }
            }.sortedByDescending { it.timestampMillis }
        }.getOrDefault(emptyList())
    }

    const val MAX_NOTIFICATIONS = 60
}

class StudentPreferencesStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _markedClasses = MutableStateFlow(
        StudentPreferencesSerializer.decodeClasses(prefs.getString(KEY_MARKED_CLASSES, null))
    )
    val markedClasses: StateFlow<Set<String>> = _markedClasses.asStateFlow()

    private val _notifications = MutableStateFlow(
        StudentPreferencesSerializer.decodeNotifications(prefs.getString(KEY_NOTIFICATIONS, null))
    )
    val notifications: StateFlow<List<StudentNotificationItem>> = _notifications.asStateFlow()

    fun toggleMarkedClass(className: String): Set<String> {
        if (className !in SchoolClasses.classes) return _markedClasses.value
        val updated = _markedClasses.value.toMutableSet().apply {
            if (!add(className)) remove(className)
        }.toSet()
        _markedClasses.value = updated
        prefs.edit()
            .putString(KEY_MARKED_CLASSES, StudentPreferencesSerializer.encodeClasses(updated))
            .apply()
        return updated
    }

    fun recordNotification(item: StudentNotificationItem) {
        synchronized(this) {
            val current = _notifications.value
            val existing = current.firstOrNull { it.id == item.id }
            val mergedItem = if (existing != null) {
                item.copy(
                    isRead = existing.isRead && item.isRead,
                    timestampMillis = maxOf(existing.timestampMillis, item.timestampMillis)
                )
            } else {
                item
            }
            val updated = (listOf(mergedItem) + current.filterNot { it.id == item.id })
                .sortedByDescending { it.timestampMillis }
                .take(StudentPreferencesSerializer.MAX_NOTIFICATIONS)
            _notifications.value = updated
            prefs.edit()
                .putString(KEY_NOTIFICATIONS, StudentPreferencesSerializer.encodeNotifications(updated))
                .apply()
        }
    }

    fun recordNotificationsBatch(items: List<StudentNotificationItem>) {
        if (items.isEmpty()) return
        synchronized(this) {
            val byId = _notifications.value.associateBy { it.id }.toMutableMap()
            items.forEach { incoming ->
                val existing = byId[incoming.id]
                byId[incoming.id] = if (existing != null) {
                    incoming.copy(
                        isRead = existing.isRead,
                        timestampMillis = maxOf(existing.timestampMillis, incoming.timestampMillis)
                    )
                } else {
                    incoming
                }
            }
            val updated = byId.values
                .sortedByDescending { it.timestampMillis }
                .take(StudentPreferencesSerializer.MAX_NOTIFICATIONS)
            _notifications.value = updated
            prefs.edit()
                .putString(KEY_NOTIFICATIONS, StudentPreferencesSerializer.encodeNotifications(updated))
                .apply()
        }
    }

    fun markAllNotificationsRead() {
        synchronized(this) {
            val updated = _notifications.value.map { it.copy(isRead = true) }
            _notifications.value = updated
            prefs.edit()
                .putString(KEY_NOTIFICATIONS, StudentPreferencesSerializer.encodeNotifications(updated))
                .apply()
        }
    }

    fun markNotificationRead(id: String) {
        synchronized(this) {
            val updated = _notifications.value.map {
                if (it.id == id) it.copy(isRead = true) else it
            }
            _notifications.value = updated
            prefs.edit()
                .putString(KEY_NOTIFICATIONS, StudentPreferencesSerializer.encodeNotifications(updated))
                .apply()
        }
    }

    fun clearNotifications() {
        synchronized(this) {
            _notifications.value = emptyList()
            prefs.edit().remove(KEY_NOTIFICATIONS).apply()
        }
    }

    private companion object {
        const val PREFS_NAME = "saqib_student_prefs"
        const val KEY_MARKED_CLASSES = "marked_classes"
        const val KEY_NOTIFICATIONS = "student_notifications"
    }
}
