package com.commandcenter.nativeapp.feature.home

import com.commandcenter.nativeapp.ui.ar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// كل وقت في الشاشة بيتكتب عربي-هندي وباسم الشهر العربي، ومفيش وقت خام بيتعرض للمستخدم.
internal object HomeTime {

    fun short(ms: Long?): String {
        if (ms == null || ms <= 0L) return ""
        val f = SimpleDateFormat("d MMM، h:mm a", Locale("ar", "EG"))
        return ar(f.format(Date(ms)))
    }

    fun day(ms: Long?): String {
        if (ms == null || ms <= 0L) return ""
        val f = SimpleDateFormat("d MMMM yyyy", Locale("ar", "EG"))
        return ar(f.format(Date(ms)))
    }

    fun ago(ms: Long?): String {
        if (ms == null || ms <= 0L) return ""
        val minutes = ((System.currentTimeMillis() - ms) / 60000L).toInt()
        return when {
            minutes < 1 -> "الآن"
            minutes < 60 -> "منذ " + ar(minutes) + " دقيقة"
            minutes < 1440 -> "منذ " + ar(minutes / 60) + " ساعة"
            else -> "منذ " + ar(minutes / 1440) + " يوم"
        }
    }

    fun parseIso(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd",
        )
        for (p in patterns) {
            try {
                val f = SimpleDateFormat(p, Locale.US)
                f.isLenient = false
                val parsed = f.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }
}
