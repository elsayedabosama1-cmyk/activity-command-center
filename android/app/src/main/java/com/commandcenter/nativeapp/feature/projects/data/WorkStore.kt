package com.commandcenter.nativeapp.feature.projects.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// مصدر بيانات المحور: لقطة السجل (WorkSeed) + تعديلات المستخدم المحفوظة على الجهاز.
// كل كتابة (إضافة مهمة، إغلاق مهمة) بتتحفظ في SharedPreferences وبتعيد بناء الحالة،
// فبتفضل موجودة بعد قفل التطبيق وفتحه تاني.
object WorkStore {

    private const val PREFS = "cc_work_v1"
    private const val KEY_OPS = "ops"

    private val _state = MutableStateFlow(WorkState(emptyList(), emptyList(), false))
    val state: StateFlow<WorkState> = _state

    fun ensureLoaded(ctx: Context) {
        if (!_state.value.loaded) reload(ctx)
    }

    fun reload(ctx: Context) {
        _state.value = buildState(prefs(ctx).getString(KEY_OPS, null))
    }

    fun addTask(ctx: Context, projectId: String, description: String, due: Long?): String? {
        val text = description.trim()
        if (text.isEmpty() || projectId.isBlank()) return null
        val p = prefs(ctx)
        val ops = JSONObject(p.getString(KEY_OPS, null) ?: "{}")
        val added = ops.optJSONArray("added") ?: JSONArray()
        val id = "L" + System.currentTimeMillis()
        val row = JSONObject()
        row.put("id", id)
        row.put("description", text)
        row.put("project", projectId)
        row.put("created", iso(System.currentTimeMillis()))
        if (due != null) row.put("due", iso(due))
        added.put(row)
        ops.put("added", added)
        p.edit().putString(KEY_OPS, ops.toString()).apply()
        reload(ctx)
        return id
    }

    fun closeTask(ctx: Context, taskId: String) {
        val p = prefs(ctx)
        val ops = JSONObject(p.getString(KEY_OPS, null) ?: "{}")
        val closed = ops.optJSONObject("closed") ?: JSONObject()
        closed.put(taskId, iso(System.currentTimeMillis()))
        ops.put("closed", closed)
        p.edit().putString(KEY_OPS, ops.toString()).apply()
        reload(ctx)
    }

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun buildState(opsRaw: String?): WorkState {
        val ops = if (opsRaw.isNullOrBlank()) JSONObject() else JSONObject(opsRaw)
        val closed = ops.optJSONObject("closed") ?: JSONObject()

        val projects = mutableListOf<Project>()
        val pArr = JSONArray(WorkSeed.PROJECTS_JSON)
        for (i in 0 until pArr.length()) {
            val o = pArr.optJSONObject(i) ?: continue
            projects += Project(
                id = o.optString("id"),
                name = o.optString("name"),
                status = o.optString("status"),
                category = o.optString("category"),
                priority = o.optString("priority"),
                startDate = parseIso(o.optString("startDate")),
                lastActivity = parseIso(o.optString("lastActivity")),
                nextAction = o.optString("nextAction"),
                description = o.optString("description"),
                notes = o.optString("notes"),
            )
        }

        val tasks = mutableListOf<Task>()
        val tArr = JSONArray(WorkSeed.TASKS_JSON)
        for (i in 0 until tArr.length()) {
            val o = tArr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            val closedAt = closed.optString(id).takeIf { it.isNotBlank() && it != "null" }
            tasks += Task(
                id = id,
                description = o.optString("description"),
                projectId = o.optString("project"),
                status = if (closedAt != null) ST_DONE else o.optString("status"),
                due = parseIso(o.optString("due")),
                created = parseIso(o.optString("created")),
                updated = parseIso(closedAt ?: o.optString("updated")),
                completed = parseIso(closedAt ?: o.optString("completed")),
                nextAction = o.optString("nextAction"),
                confirmed = o.optBoolean("confirmed", true),
                local = false,
            )
        }

        val added = ops.optJSONArray("added") ?: JSONArray()
        for (i in 0 until added.length()) {
            val o = added.optJSONObject(i) ?: continue
            tasks += Task(
                id = o.optString("id"),
                description = o.optString("description"),
                projectId = o.optString("project"),
                status = ST_OPEN,
                due = parseIso(o.optString("due")),
                created = parseIso(o.optString("created")),
                updated = parseIso(o.optString("created")),
                completed = null,
                nextAction = "",
                confirmed = true,
                local = true,
            )
        }

        return WorkState(projects, tasks, true)
    }

    private fun iso(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date(ms))

    private fun parseIso(s: String?): Long? {
        if (s.isNullOrBlank() || s == "null") return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd",
        )
        for (p in patterns) {
            try {
                return SimpleDateFormat(p, Locale.US).parse(s)?.time
            } catch (_: Exception) {
            }
        }
        return null
    }
}
