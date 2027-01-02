package com.commandcenter.nativeapp.feature.home

import com.commandcenter.nativeapp.ui.arGroup

// لقطة من سجل التطبيق نفسه (src/data.ts، مولّدة ٢٠٢٦-١٢-٠٤).
// السجلات هنا حالة كل مشروع وحالة كل مهمة وتاريخ استحقاقها — والأرقام في الكروت
// بتتحسب منها وقت التشغيل، مش مكتوبة بأيدينا. لما طبقة البيانات تجيب مصدر حي،
// الدالة kpis() هي المكان الوحيد اللي بيتغيّر.
internal object HomeSeed {

    // مخزن المهام الحقيقي (محور ٣) لسه ما وصلش: الأرقام دي بذرة أول تشغيل،
    // والشاشة بتقول كده. أول ما المخزن يتوصل، الدالة دي هي اللي بتتغيّر.
    const val SYNCED = false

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

    fun kpis(now: Long): List<KpiCard> {
        val activeProjects = projectStatuses.count { it == "نشط" }.toLong()
        val openTasks = tasks.count { openStatuses.contains(it.status) }.toLong()
        val doneTasks = tasks.count { it.status == "مكتمل" }.toLong()
        val overdue = tasks.count { t ->
            val due = HomeTime.parseIso(t.due)
            due != null && due < now && !closedStatuses.contains(t.status)
        }.toLong()
        val withDue = tasks.any { HomeTime.parseIso(it.due) != null }

        return listOf(
            KpiCard(
                label = "مشاريع نشطة",
                value = activeProjects,
                hint = "من " + arGroup(projectStatuses.size.toLong()) + " مشروع مسجّل",
                tone = KpiTone.NEUTRAL,
            ),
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
