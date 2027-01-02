package com.commandcenter.nativeapp.ui

// كل رقم في الواجهة عربي-هندي، سواء رقم من عندنا أو جوه نص جاي من مصدر خارجي.
private const val AR = "٠١٢٣٤٥٦٧٨٩"

fun ar(value: Any?): String {
    val s = value?.toString() ?: return ""
    val sb = StringBuilder(s.length)
    for (i in s.indices) {
        val ch = s[i]
        when {
            ch in '0'..'9' -> sb.append(AR[ch - '0'])
            // الفاصلة بين رقمين تبقى عربية-هندية: ٥٬٦٠٥
            ch == ',' && i > 0 && i < s.length - 1 && s[i - 1] in '0'..'9' && s[i + 1] in '0'..'9' -> sb.append('٬')
            // علامة النسبة تبقى عربية
            ch == '%' -> sb.append('٪')
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

fun arGroup(n: Long): String {
    val s = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(n)
    return ar(s)
}

// تحويل شامل على النص النهائي قبل الرسم: أي شاشة بتمرّر نصوصها من هنا
fun arabize(text: String): String = ar(text)
