package com.commandcenter.nativeapp.feature.home

// نماذج شاشة الرئيسية: كل اللي الشاشة محتاجاه، من غير أي أكواد داخلية في الواجهة.

enum class KpiTone { NEUTRAL, GOOD, WARN, BAD }

data class KpiCard(
    val label: String,
    val value: Long,
    val hint: String,
    val tone: KpiTone = KpiTone.NEUTRAL,
)

// سطر في شريط «الآن»: نص الحدث + مصدره + وقت الحدث + وقت السحب + لينك يفتحه المستخدم.
data class NowRow(
    val key: String,
    val label: String,
    val text: String,
    val source: String,
    val atMillis: Long?,
    val fetchedMillis: Long?,
    val url: String?,
)

data class HomeState(
    val loading: Boolean = true,
    val rows: List<NowRow> = emptyList(),
    val kpis: List<KpiCard> = emptyList(),
    val failedSources: List<String> = emptyList(),
    val cachedSources: List<String> = emptyList(),
    val refreshedAt: Long = 0L,
    val recordMillis: Long = 0L,
    // أرقام المشاريع والمهام لسه من بذرة أول تشغيل، مش من مخزن مهام متزامن
    val statsSynced: Boolean = false,
)
