package com.commandcenter.nativeapp.ui

// كل رقم في الواجهة عربي-هندي، سواء رقم من عندنا أو جوه نص جاي من مصدر خارجي.
private const val AR = "٠١٢٣٤٥٦٧٨٩"

fun ar(value: Any?): String {
    val s = value?.toString() ?: return ""
    val sb = StringBuilder(s.length)
    for (ch in s) sb.append(if (ch in '0'..'9') AR[ch - '0'] else ch)
    return sb.toString()
}

fun arGroup(n: Long): String {
    val s = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(n)
    return ar(s)
}

// تحويل شامل على النص النهائي قبل الرسم: أي شاشة بتمرّر نصوصها من هنا
fun arabize(text: String): String = ar(text)
