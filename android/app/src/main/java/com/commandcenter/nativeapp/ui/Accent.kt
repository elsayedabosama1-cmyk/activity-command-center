package com.commandcenter.nativeapp.ui

import androidx.compose.ui.graphics.Color

// لون العلامة: ذهبي مركز القيادة على الكحلي الداكن — نفس لون الأيقونة.
val Gold = Color(0xFFD9B45B)
val GoldSoft = Color(0xFF3A2F14)
val Navy = Color(0xFF0D1E38)

// ألوان حالات السجل، نفس خريطة ألوان نسخة الويب (src/MindMap.tsx وApp.tsx).
object StateColor {
    val done = Color(0xFF37D6A0)
    val doing = Color(0xFF22D3EE)
    val open = Color(0xFF22D3EE)
    val decision = Color(0xFFFBBF24)
    val stuck = Color(0xFFFB7185)
    val cancelled = Color(0xFF64748B)
    val unsure = Color(0xFFA78BFA)
    val overdue = Color(0xFFFF3B5C)
    val dep = Color(0xFFE879F9)

    fun of(status: String?): Color = when (status) {
        "مكتمل" -> done
        "قيد التنفيذ" -> doing
        "مفتوح" -> open
        "بانتظار قرار" -> decision
        "متعثر" -> stuck
        "ملغي" -> cancelled
        "غير مؤكد" -> unsure
        "نشط" -> done
        "متوقف" -> decision
        "معلّق" -> decision
        "مغلق" -> cancelled
        "غير مفعّل" -> cancelled
        else -> Color(0xFF94A3B8)
    }
}
