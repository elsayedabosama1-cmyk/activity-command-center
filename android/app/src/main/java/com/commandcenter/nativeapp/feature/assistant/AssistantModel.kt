package com.commandcenter.nativeapp.feature.assistant

import org.json.JSONArray
import org.json.JSONObject

// ردود المساعد بتيجي من نفس الـWorker ونفس D1 بتاع تطبيق personal-assistant،
// فالمفاتيح هنا هي مفاتيح الخادم الحقيقية: tasks[].due_at، reminders[].fire_at،
// recordings[].hasTranscript، extractions[].content — مفيش أي تحويل ولا نسخة تانية.

data class AssistTask(
    val id: String,
    val title: String,
    val dueAt: Long?,
    val status: String,
) {
    val isOpen: Boolean get() = status != "done"
}

data class AssistReminder(val id: String, val message: String, val fireAt: Long)

data class AssistRecording(
    val id: String,
    val name: String,
    val createdAt: Long,
    val durationMs: Long,
    val hasTranscript: Boolean,
)

data class AssistCandidate(val id: String, val content: String, val quote: String)

data class AssistData(
    val tasks: List<AssistTask>,
    val reminders: List<AssistReminder>,
    val recordings: List<AssistRecording>,
) {
    val openTasks: List<AssistTask> get() = tasks.filter { it.isOpen }
    val doneTasks: List<AssistTask> get() = tasks.filter { !it.isOpen }
}

private fun longOrNull(o: JSONObject, key: String): Long? =
    if (!o.has(key) || o.isNull(key)) null else o.optLong(key, 0L)

fun parseTasks(body: String): List<AssistTask> {
    val arr = JSONObject(body).optJSONArray("tasks") ?: JSONArray()
    val out = ArrayList<AssistTask>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out += AssistTask(
            id = o.optString("id"),
            title = o.optString("title").ifBlank { "مهمة بدون عنوان" },
            dueAt = longOrNull(o, "due_at"),
            status = o.optString("status").ifBlank { "open" },
        )
    }
    return out
}

fun parseReminders(body: String): List<AssistReminder> {
    val arr = JSONObject(body).optJSONArray("reminders") ?: JSONArray()
    val out = ArrayList<AssistReminder>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out += AssistReminder(
            id = o.optString("id"),
            message = o.optString("message").ifBlank { "تذكير" },
            fireAt = o.optLong("fire_at", 0L),
        )
    }
    return out
}

fun parseRecordings(body: String): List<AssistRecording> {
    val arr = JSONObject(body).optJSONArray("recordings") ?: JSONArray()
    val out = ArrayList<AssistRecording>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out += AssistRecording(
            id = o.optString("id"),
            name = o.optString("name").ifBlank { "تسجيل" },
            createdAt = o.optLong("createdAt", 0L),
            durationMs = o.optLong("durationMs", 0L),
            hasTranscript = o.optBoolean("hasTranscript", false),
        )
    }
    return out
}

fun parseCandidates(body: String): List<AssistCandidate> {
    val arr = JSONObject(body).optJSONArray("extractions") ?: JSONArray()
    val out = ArrayList<AssistCandidate>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out += AssistCandidate(
            id = o.optString("id"),
            content = o.optString("content").ifBlank { "اقتراح" },
            quote = o.optString("quote"),
        )
    }
    return out
}
