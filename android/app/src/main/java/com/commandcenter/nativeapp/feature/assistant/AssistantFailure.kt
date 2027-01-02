package com.commandcenter.nativeapp.feature.assistant

import java.io.IOException

// رسائل فشل المساعد: بنفرّق بين «الخدمة مشغولة دلوقتي» (503 / حصة القراءة اليومية)
// و«مفيش اتصال» و«الجلسة» — عشان المستخدم يعرف يعمل إيه بدل رسالة عامة.
object AssistantFailure {

    const val TITLE_QUOTA = "الخدمة مشغولة دلوقتي"
    const val TITLE_OFFLINE = "مفيش اتصال بالمساعد"
    const val TITLE_SESSION = "الجلسة محتاجة تحديث"
    const val TITLE_GENERIC = "المساعد مش متصل"

    // الخادم بيرجّع خطأ الحصة كـ500 داخلي أحيانًا و503 أحيانًا، فبنعتبر أي 5xx
    // «الخدمة مشغولة» بدل ما نقول للمستخدم «مش متصل» وهو متصل.
    fun isBusy(code: Int, body: String): Boolean =
        code in 500..599 ||
            body.contains("d1_read_limit") ||
            body.contains("quota", true) ||
            body.contains("limit exceeded", true) ||
            body.contains("internal_error", true)

    fun isQuota(code: Int, body: String): Boolean = isBusy(code, body)

    fun title(code: Int, body: String): String = when {
        isBusy(code, body) -> TITLE_QUOTA
        code == 401 -> TITLE_SESSION
        code == 0 -> TITLE_OFFLINE
        else -> TITLE_GENERIC
    }

    fun message(code: Int, body: String): String = when {
        isBusy(code, body) -> "هنرجع نتصل لوحدنا، جرّب تاني بعد شوية."
        code == 401 -> "الجلسة انتهت، بنسجّل الجهاز من جديد تلقائيًا. جرّب تحديث."
        code == 0 -> "التطبيق مش قادر يوصل للسيرفر. اتأكد من الإنترنت وجرّب تحديث."
        else -> "مش قادرين نكمل الطلب دلوقتي. جرّب تاني بعد شوية."
    }

    // التفاصيل التقنية: سطر صغير تحت الرسالة، مش في وش المستخدم.
    fun detail(code: Int, body: String): String {
        val server = runCatching { org.json.JSONObject(body).optString("message") }
            .getOrNull().orEmpty().trim().trimEnd('.', '،', ' ')
        val parts = mutableListOf("HTTP " + code)
        if (server.isNotBlank()) parts += server
        if (isBusy(code, body)) parts += "d1_read_limit"
        return parts.joinToString(" · ")
    }

    // للاستخدام في الشاشة: عنوان + شرح
    fun describe(e: Throwable): Pair<String, String> = when (e) {
        is AssistantException -> title(e.code, e.body) to message(e.code, e.body)
        is IOException -> TITLE_OFFLINE to "التطبيق مش قادر يوصل للسيرفر. اتأكد من الإنترنت وجرّب تحديث."
        else -> TITLE_GENERIC to (e.message ?: "تعذر الاتصال بالمساعد.")
    }
}
