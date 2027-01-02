package com.commandcenter.nativeapp.feature.home

import com.commandcenter.nativeapp.data.EmptyTaskStore
import com.commandcenter.nativeapp.data.TaskStore
import com.commandcenter.nativeapp.ui.arGroup

// لقطة من سجل التطبيق نفسه (src/data.ts، مولّدة ٢٠٢٦-١٢-٠٤).
// السجلات هنا حالة كل مشروع وحالة كل مهمة وتاريخ استحقاقها — والأرقام في الكروت
// بتتحسب منها وقت التشغيل، مش مكتوبة بأيدينا، وبتُستخدم كبذرة أول تشغيل بس:
// أول ما مخزن المهام يبقى فيه بيانات، kpis(now, store) بتقرا منه وتتجاهلها.
// نقطة الوصل الوحيدة مع مخزن المهام (محور ٣ بيسند المخزن الحقيقي هنا).
// الرئيسية بتقرا الأرقام من المخزن لو فيه بيانات، وبترجع للبذرة لو لسه فاضي.
internal object HomeStoreRef {
    @Volatile
    var store: TaskStore = EmptyTaskStore
}

internal object HomeSeed {

    const val RECORD_ISO = "2026-12-04T23:01:35.074Z"

    private const val TASKS = """
مكتمل|
مكتمل|
قيد التنفيذ|
مكتمل|
ملغي|
ملغي|
ملغي|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
قيد التنفيذ|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
قيد التنفيذ|
مكتمل|
ملغي|
ملغي|
مكتمل|
قيد التنفيذ|
قيد التنفيذ|
قيد التنفيذ|
قيد التنفيذ|
ملغي|
قيد التنفيذ|
غير مؤكد|
قيد التنفيذ|
مكتمل|
مكتمل|
ملغي|
مكتمل|
مكتمل|
ملغي|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
مكتمل|
قيد التنفيذ|
مكتمل|
مكتمل|
قيد التنفيذ|
قيد التنفيذ|
قيد التنفيذ|
غير مؤكد|
"""

    // حالة المشروع، سطر لكل مشروع
    private val projectStatuses: List<String> = listOf(
        "نشط", "نشط", "نشط", "متوقف", "نشط", "غير مفعّل", "غير مفعّل", "نشط", "نشط", "معلّق", "نشط", "نشط", "مغلق", "غير مفعّل", "غير مفعّل", "نشط", "نشط", "نشط",
    )

    private class TaskRec(val status: String, val due: String?)

    private val tasks: List<TaskRec> by lazy {
        TASKS.lineSequence()
            .filter { it.isNotBlank() }
            .map { line ->
                val parts = line.split('|')
                TaskRec(parts[0].trim(), parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() })
            }
            .toList()
    }

    private val openStatuses = listOf("مفتوح", "قيد التنفيذ", "بانتظار قرار", "متعثر")
    private val closedStatuses = listOf("مكتمل", "ملغي")

    fun recordMillis(): Long = HomeTime.parseIso(RECORD_ISO) ?: 0L

    // الأرقام من مخزن المهام لو فيه بيانات فعلية؛ غير كده بذرة أول تشغيل.
    // القيمة التانية بتقول للمستخدم هل الأرقام متزامنة ولا لأ.
    fun kpis(now: Long, store: TaskStore): Pair<List<KpiCard>, Boolean> {
        val all = store.all()
        if (all.isNotEmpty()) {
            val open = store.open().size.toLong()
            val done = store.completedCount().toLong()
            val overdue = store.overdue(now).size.toLong()
            val withDue = all.any { it.dueAt != null }
            return listOf(
                projectCard(),
                KpiCard(
                    label = "مهام مفتوحة",
                    value = open,
                    hint = "شغّالة أو مستنية قرار",
                    tone = KpiTone.WARN,
                ),
                KpiCard(
                    label = "مهام مكتملة",
                    value = done,
                    hint = "من " + arGroup(all.size.toLong()) + " مهمة",
                    tone = KpiTone.GOOD,
                ),
                KpiCard(
                    label = "مهام متأخرة",
                    value = overdue,
                    hint = if (withDue) "فات موعد استحقاقها" else "مفيش تواريخ استحقاق مسجّلة",
                    tone = if (overdue > 0L) KpiTone.BAD else KpiTone.NEUTRAL,
                ),
            ) to true
        }
        return kpis(now) to false
    }

    private fun projectCard(): KpiCard = KpiCard(
        label = "مشاريع نشطة",
        value = projectStatuses.count { it == "نشط" }.toLong(),
        hint = "من " + arGroup(projectStatuses.size.toLong()) + " مشروع مسجّل",
        tone = KpiTone.NEUTRAL,
    )

    fun kpis(now: Long): List<KpiCard> {
        val openTasks = tasks.count { openStatuses.contains(it.status) }.toLong()
        val doneTasks = tasks.count { it.status == "مكتمل" }.toLong()
        val overdue = tasks.count { t ->
            val due = HomeTime.parseIso(t.due)
            due != null && due < now && !closedStatuses.contains(t.status)
        }.toLong()
        val withDue = tasks.any { HomeTime.parseIso(it.due) != null }

        return listOf(
            projectCard(),
            KpiCard(
                label = "مهام مفتوحة",
                value = openTasks,
                hint = "شغّالة أو مستنية قرار",
                tone = KpiTone.WARN,
            ),
            KpiCard(
                label = "مهام مكتملة",
                value = doneTasks,
                hint = "من " + arGroup(tasks.size.toLong()) + " مهمة",
                tone = KpiTone.GOOD,
            ),
            KpiCard(
                label = "مهام متأخرة",
                value = overdue,
                hint = if (withDue) "فات موعد استحقاقها" else "مفيش تواريخ استحقاق مسجّلة",
                tone = if (overdue > 0L) KpiTone.BAD else KpiTone.NEUTRAL,
            ),
        )
    }
}
