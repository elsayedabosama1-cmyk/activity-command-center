package com.commandcenter.nativeapp.feature.assistant

import java.io.IOException

// رسائل فشل المساعد: بنفرّق بين «الخدمة مشغولة دلوقتي» (503 / حصة القراءة اليومية)
// و«مفيش اتصال» و«الجلسة» — عشان المستخدم يعرف يعمل إيه بدل رسالة عامة.
object AssistantFailure {

    const val TITLE_QUOTA = "الخدمة مشغولة دلوقتي"
    const val TITLE_OFFLINE = "مفيش اتصال بالمساعد"
    const val TITLE_SESSION = "الجلسة محتاجة تحديث"
    const val TITLE_GENERIC = "المساعد مش متصل"

    fun isQuota(code: Int, body: String): Boolean =
        code == 503 || body.contains("d1_read_limit") || body.contains("quota", true) || body.contains("limit exceeded", true)

    fun title(code: Int, body: String): String = when {
        isQuota(code, body) -> TITLE_QUOTA
        code == 401 -> TITLE_SESSION
        code == 0 -> TITLE_OFFLINE
        else -> TITLE_GENERIC
    }

    fun message(code: Int, body: String): String {
        val fromServer = runCatching {
            org.json.JSONObject(body).optString("message")
        }.getOrNull().orEmpty()
        return when {
            isQuota(code, body) ->
                "حصة قراءة قاعدة البيانات خلصت لليوم (d1_read_limit). الخدمة بترجع لوحدها بعد ٢ بعد الفجر بتوقيت القاهرة، " +
                    "والتطبيق هيتصل تلقائيًا أول ما ترجع. مفيش حاجة ناقصة من ناحيتك."
            code == 401 -> "الجلسة انتهت، بنسجّل الجهاز من جديد تلقائيًا. جرّب تحديث."
            code == 0 -> "التطبيق مش قادر يوصل للسيرفر. اتأكد من الإنترنت وجرّب تحديث."
            else -> fromServer.ifBlank { "تعذر الاتصال بالمساعد (HTTP " + code + ")." }
        }
    }

    // للاستخدام في الشاشة: عنوان + شرح
    fun describe(e: Throwable): Pair<String, String> = when (e) {
        is AssistantException -> title(e.code, e.body) to message(e.code, e.body)
        is IOException -> TITLE_OFFLINE to "التطبيق مش قادر يوصل للسيرفر. اتأكد من الإنترنت وجرّب تحديث."
        else -> TITLE_GENERIC to (e.message ?: "تعذر الاتصال بالمساعد.")
    }
}
