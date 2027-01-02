package com.commandcenter.nativeapp.feature.projects.data

import com.commandcenter.nativeapp.ui.ar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// حالات المهام زي ما هي مسجلة في سجل التطبيق (src/data.ts / engine.ts).
const val ST_OPEN = "مفتوح"
const val ST_DOING = "قيد التنفيذ"
const val ST_DECISION = "بانتظار قرار"
const val ST_STUCK = "متعثر"
const val ST_DONE = "مكتمل"
const val ST_CANCELLED = "ملغي"
const val ST_UNSURE = "غير مؤكد"

// حالات المشاريع.
const val PJ_ACTIVE = "نشط"
const val PJ_PAUSED = "متوقف"
const val PJ_HOLD = "معلّق"
const val PJ_IDLE = "غير مفعّل"
const val PJ_CLOSED = "مغلق"

data class Project(
    val id: String,
    val name: String,
    val status: String,
    val category: String,
    val priority: String,
    val startDate: Long?,
    val lastActivity: Long?,
    val nextAction: String,
    val description: String,
    val notes: String,
)

data class Task(
    val id: String,
    val description: String,
    val projectId: String,
    val status: String,
    val due: Long?,
    val created: Long?,
    val updated: Long?,
    val completed: Long?,
    val nextAction: String,
    val confirmed: Boolean,
    val local: Boolean,
)

data class WorkState(
    val projects: List<Project>,
    val tasks: List<Task>,
    val loaded: Boolean,
) {
    fun project(id: String?): Project? = projects.firstOrNull { it.id == id }
    fun tasksOf(projectId: String): List<Task> = tasks.filter { it.projectId == projectId }
    fun nameOf(projectId: String): String = project(projectId)?.name ?: "مشروع غير معروف"
}

fun Task.isClosed(): Boolean = status == ST_DONE || status == ST_CANCELLED
fun Task.isOverdue(now: Long): Boolean = due != null && !isClosed() && due < now
fun Task.awaitsDecision(): Boolean = status == ST_DECISION || status == ST_STUCK

// المشروع بيحتاج قرار المستخدم لما خطوته التالية تكون مستنية قرار أو موافقة منه،
// أو لما يبقى فيه مهمة واحدة على الأقل واقفة على قراره.
private val DECISION_WORDS = listOf("قرار", "موافقة", "بانتظار ردك", "بانتظار تأكيد")

fun Project.awaitsDecision(tasks: List<Task>): Boolean {
    if (status == PJ_CLOSED) return false
    if (tasks.any { it.projectId == id && it.awaitsDecision() }) return true
    val next = nextAction.trim()
    if (next.isEmpty()) return false
    // «لا شيء إلا بأمر المستخدم» مش قرار مستني — دي حاجة واقفة عمدًا.
    if (next.startsWith("لا شيء")) return false
    return DECISION_WORDS.any { next.contains(it) }
}

// ---------- تواريخ وأرقام بالعربي ----------

private fun fmt(ms: Long, pattern: String): String =
    ar(SimpleDateFormat(pattern, Locale("ar", "EG")).format(Date(ms)))

fun arabicDate(ms: Long?): String = if (ms == null) "" else fmt(ms, "d MMMM yyyy")

fun arabicDay(ms: Long?): String = if (ms == null) "" else fmt(ms, "d MMM")

fun agoText(ms: Long?, now: Long = System.currentTimeMillis()): String {
    if (ms == null) return "مفيش نشاط مسجّل"
    val minutes = ((now - ms) / 60000L).toInt()
    return when {
        minutes < 1 -> "آخر نشاط: دلوقتي"
        minutes < 60 -> "آخر نشاط: " + ar(minutes) + " دقيقة فاتت"
        minutes < 60 * 24 -> "آخر نشاط: " + ar(minutes / 60) + " ساعة فاتت"
        minutes < 60 * 48 -> "آخر نشاط: امبارح"
        else -> "آخر نشاط: " + ar(minutes / (60 * 24)) + " يوم فاتوا"
    }
}
