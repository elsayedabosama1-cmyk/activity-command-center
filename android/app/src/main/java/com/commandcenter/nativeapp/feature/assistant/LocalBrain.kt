package com.commandcenter.nativeapp.feature.assistant

import com.commandcenter.nativeapp.feature.intel.LiveState
import com.commandcenter.nativeapp.feature.intel.normArabic
import com.commandcenter.nativeapp.feature.intel.searchAll
import com.commandcenter.nativeapp.ui.ar

// رد المساعد: نص نقوله ونسمعه، ومعاه أمر واحد ينفّذ جوه التطبيق.
data class AssistantReply(
    val text: String,
    val goTab: String? = null,
    val goExtra: String? = null,
    val search: String? = null,
    val checkUpdate: Boolean = false,
)

// مساعد محلي بالكامل: مفيش سيرفر ومفيش Cloudflare. بيفهم أوامر عربية بسيطة
// وينفّذها على بيانات التطبيق نفسه: بحث في الأخبار وصفحاته، أسعار الذهب، وتنقّل بين الشاشات.
object LocalBrain {

    private val searchKeys = listOf(
        "ابحث لي عن", "ابحث عن", "دور لي على", "دور على", "بحث عن", "هات لي", "هاتلي", "فين",
    ).map { normArabic(it) }

    private val navVerbs = listOf("افتح", "روح", "وديني", "خدني", "يلا", "شوف", "انتقل").map { normArabic(it) }

    private val tabWords: List<Pair<List<String>, String>> = listOf(
        listOf("الرئيسية", "الرئيسيه", "البيت", "هوم") to "home",
        listOf("المشاريع", "مشاريعي", "المشروع") to "projects",
        listOf("المهام", "مهامي", "المهمة") to "tasks",
        listOf("التفاعلات", "التفاعل") to "engagement",
        listOf("الخرائط", "الخريطة", "الخريطه", "خريطة المنظومة") to "maps",
        listOf("المؤشرات", "الارقام", "الأرقام") to "indicators",
        listOf("الاستخبارات", "الاخبار", "الأخبار", "البحث") to "intel",
        listOf("الرصد", "المراقبة", "التوقعات") to "monitor",
        listOf("المزيد") to "more",
    ).map { (words, key) -> words.map { normArabic(it) } to key }

    private val extraWords: List<Pair<List<String>, String>> = listOf(
        listOf("الفيديوهات", "فيديوهات", "اليوتيوب") to "videos",
        listOf("المستودعات", "الريبو", "جيتهاب") to "repos",
        listOf("التدقيق", "تدقيق") to "audit",
    ).map { (words, key) -> words.map { normArabic(it) } to key }

    fun reply(input: String, state: LiveState): AssistantReply {
        val raw = input.trim()
        if (raw.isEmpty()) return AssistantReply("اكتب أو قول حاجة وأنا أنفّذها.")
        val n = normArabic(raw)

        // ١) طلب بحث: «ابحث عن ملجا الايتام بالمحلة»
        searchKeys.sortedByDescending { it.length }.forEach { key ->
            val idx = n.indexOf(key)
            if (idx >= 0) {
                val q = n.substring(idx + key.length).trim()
                if (q.isNotBlank()) return searchReply(raw, q, state)
            }
        }

        // ٢) أمر تنقّل: «افتح المهام» / «روح للرصد»
        if (navVerbs.any { n.contains(it) }) {
            navTarget(n)?.let { return it }
            return AssistantReply(
                "أقدر أفتحلك: الرئيسية، المشاريع، المهام، التفاعلات، الخرائط، المؤشرات، الاستخبارات، الرصد، المزيد.",
            )
        }

        // ٣) الذهب
        if (n.contains("ذهب")) return goldReply(state)

        // ٤) الأرقام
        if (n.contains("ارقام") || n.contains("احصائ") || n.contains("مؤشرات")) return numbersReply(state)

        // ٥) الأخبار
        if (n.contains("اخبار") || n.contains("جديد")) return newsReply(state)

        // ٦) تحديث التطبيق
        if (n.contains("تحديث") || n.contains("نسخه جديده") || n.contains("نسخة جديدة")) {
            return AssistantReply("بشوف لو فيه نسخة أحدث من التطبيق.", checkUpdate = true)
        }

        // ٧) اسم تاب لوحده
        navTarget(n)?.let { return it }

        // ٨) مش فاهم
        return AssistantReply(
            "مش فاهم الطلب ده. جرّب: «ابحث عن المحلة»، «أسعار الذهب»، «آخر الأخبار»، «افتح المهام»، أو «افتح الاستخبارات».",
        )
    }

    private fun navTarget(n: String): AssistantReply? {
        tabWords.forEach { (words, key) ->
            if (words.any { n.contains(it) }) {
                return AssistantReply("تمام، فتحتلك " + labelOf(key) + ".", goTab = key)
            }
        }
        extraWords.forEach { (words, key) ->
            if (words.any { n.contains(it) }) {
                return AssistantReply("تمام، فتحتلك " + labelOf(key) + ".", goExtra = key)
            }
        }
        return null
    }

    private fun labelOf(key: String): String = when (key) {
        "home" -> "الرئيسية"
        "projects" -> "المشاريع"
        "tasks" -> "المهام"
        "engagement" -> "التفاعلات"
        "maps" -> "الخرائط"
        "indicators" -> "المؤشرات"
        "intel" -> "الاستخبارات"
        "monitor" -> "الرصد"
        "more" -> "المزيد"
        "videos" -> "الفيديوهات"
        "repos" -> "المستودعات"
        "audit" -> "التدقيق"
        else -> key
    }

    private fun searchReply(raw: String, q: String, state: LiveState): AssistantReply {
        val hits = searchAll(state, q)
        if (hits.isEmpty()) {
            return AssistantReply(
                "بحثت عن «" + raw + "» في الأخبار وإشارات الرادار وصفحاتك — مفيش نتايج. جرّب كلمة واحدة قصيرة زي «المحلة» أو «ملجا».",
                goTab = "intel",
                search = q,
            )
        }
        val first = hits.first()
        return AssistantReply(
            "بحثت عن «" + raw + "» — " + ar(hits.size) + " نتيجة. أولها: " + first.title + " (" + first.subtitle + "). فتحتلك الاستخبارات.",
            goTab = "intel",
            search = q,
        )
    }

    private fun goldReply(state: LiveState): AssistantReply {
        val g = state.gold ?: return AssistantReply("أسعار الذهب لسه مجتش من المصدر. جرّب «تحديث» بعد شوية.")
        val parts = ArrayList<String>()
        listOf("24", "21", "18").forEach { k ->
            g.karat[k]?.let { parts += "عيار " + k + " بـ" + ar(it.sell.toLong()) + " جنيه" }
        }
        if (parts.isEmpty()) return AssistantReply("الأسعار موجودة بس من غير أرقام عيارات.")
        val extra = g.pound?.let { " · الجنيه الذهب " + ar(it.toLong()) } ?: ""
        return AssistantReply(
            "أسعار الذهب دلوقتي: " + parts.joinToString(" · ") + extra + ".",
            goTab = "indicators",
        )
    }

    private fun numbersReply(state: LiveState): AssistantReply {
        val news = state.news.size
        val pages = state.pages.size
        val topics = state.radar?.topics?.size ?: 0
        val items = state.radar?.itemsCount ?: 0
        return AssistantReply(
            "عندك " + ar(news) + " خبر، و" + ar(pages) + " منشور من صفحاتك، و" + ar(topics) +
                " إشارة رصد فيها " + ar(items) + " منشور.",
            goTab = "indicators",
        )
    }

    private fun newsReply(state: LiveState): AssistantReply {
        val top = state.news.take(3)
        if (top.isEmpty()) return AssistantReply("مفيش أخبار محمّلة دلوقتي. جرّب «تحديث».", goTab = "intel")
        return AssistantReply(
            "آخر الأخبار: " + top.joinToString(" · ") { it.title } + ".",
            goTab = "intel",
        )
    }
}
