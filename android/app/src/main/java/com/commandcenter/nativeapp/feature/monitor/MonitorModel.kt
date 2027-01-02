package com.commandcenter.nativeapp.feature.monitor

import com.commandcenter.nativeapp.feature.intel.RadarTopic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// حسابات الرصد والتنبؤ: كلها دوال خالصة على بيانات الرادار، عشان تتختبر من غير شاشة.

data class HourBucket(val startMillis: Long, val label: String, val count: Int)

fun parseIso(iso: String): Long? {
    if (iso.isBlank()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )
    for (p in patterns) {
        val f = SimpleDateFormat(p, Locale.US)
        if (p.endsWith("'Z'")) f.timeZone = TimeZone.getTimeZone("UTC")
        try {
            val parsed = f.parse(iso) ?: continue
            return parsed.time
        } catch (_: Exception) {
            // جرّب النمط اللي بعده
        }
    }
    return null
}

// عدد الموضوعات اللي اتحرّكت في كل ساعة من آخر ٢٤ ساعة (أو النافذة المطلوبة).
fun hourlyCounts(topics: List<RadarTopic>, now: Long, hours: Int = 24): List<HourBucket> {
    val hourMs = 60L * 60L * 1000L
    val end = (now / hourMs) * hourMs
    val out = ArrayList<HourBucket>(hours)
    val fmt = SimpleDateFormat("HH", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("Africa/Cairo")
    for (i in hours - 1 downTo 0) {
        val start = end - i * hourMs
        val count = topics.count { t ->
            val at = parseIso(t.lastActivityAt) ?: return@count false
            at >= start && at < start + hourMs
        }
        out += HourBucket(start, fmt.format(Date(start)), count)
    }
    return out
}

// توقع احتمالي بسيط: متوسط آخر ٣ ساعات × عدد الساعات الجاية.
// ده متوسط متحرك، مش نموذج — والواجهة بتقول كده للمستخدم بالنص.
fun forecastNext(counts: List<Int>, steps: Int = 6): Double {
    if (counts.isEmpty()) return 0.0
    val tail = counts.takeLast(3)
    val avg = tail.sum().toDouble() / tail.size
    return avg * steps
}

fun movingAverage(counts: List<Int>): Double {
    if (counts.isEmpty()) return 0.0
    val tail = counts.takeLast(3)
    return tail.sum().toDouble() / tail.size
}

// توزيع الموضوعات على حالات الاتجاه (قيد المتابعة، متصاعد، هادئ...).
fun trendBreakdown(topics: List<RadarTopic>): List<Pair<String, Int>> =
    topics.groupBy { it.trendStateLabel.ifBlank { "غير محدّد" } }
        .map { (k, v) -> k to v.size }
        .sortedByDescending { it.second }

// أكثر المصادر إنتاجًا في النافذة.
fun busiestSources(topics: List<RadarTopic>, limit: Int = 5): List<Pair<String, Int>> =
    topics.flatMap { t -> t.items.map { it.sourceName.ifBlank { it.platform.ifBlank { "مصدر" } } } }
        .groupBy { it }
        .map { (k, v) -> k to v.size }
        .sortedByDescending { it.second }
        .take(limit)
