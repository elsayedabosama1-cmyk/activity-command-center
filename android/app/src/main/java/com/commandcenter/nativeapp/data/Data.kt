package com.commandcenter.nativeapp.data

import android.content.Context
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val NEWS_URL = "https://raw.githubusercontent.com/elsayedabosama3/mirsad-news/main/data/news.json"
const val GOLD_URL = "https://raw.githubusercontent.com/elsayedabosama3/mirsad-news/main/data/gold.json"
const val YT_URL = "https://raw.githubusercontent.com/elsayedabosama2/activity-command-center/main/data/youtube.json"
const val ENG_URL = "https://raw.githubusercontent.com/elsayedabosama2/activity-command-center/main/data/engagement.json"

// raw.githubusercontent و github pages بيخزّنوا نسخة؛ بنكسر الكاش كل ٥ دقايق
private fun bust(): String = "?v=" + (System.currentTimeMillis() / 300000)

object Net {
    fun get(url: String, timeoutMs: Int = 15000): String {
        val conn = (URL(url + bust()).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "command-center-native")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP " + code)
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

object Cache {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("cc_cache", Context.MODE_PRIVATE)
    fun put(ctx: Context, key: String, body: String) {
        prefs(ctx).edit().putString(key, body).putLong(key + "_at", System.currentTimeMillis()).apply()
    }
    fun body(ctx: Context, key: String): String? = prefs(ctx).getString(key, null)
    fun at(ctx: Context, key: String): Long? = prefs(ctx).getLong(key + "_at", 0L).takeIf { it > 0L }
}

data class FeedRow(val text: String, val source: String, val at: Long?, val url: String? = null)
data class StatCard(val label: String, val value: String, val hint: String)
data class SourceState(val name: String, val ok: Boolean, val at: Long?, val error: String? = null)
data class HomeData(
    val rows: List<FeedRow>,
    val stats: List<StatCard>,
    val sources: List<SourceState>,
)

fun timeShort(ms: Long?): String {
    if (ms == null) return ""
    val f = SimpleDateFormat("d MMM، h:mm a", Locale("ar", "EG"))
    return ar(f.format(Date(ms)))
}

fun timeAgo(ms: Long?): String {
    if (ms == null) return ""
    val minutes = ((System.currentTimeMillis() - ms) / 60000).toInt()
    return when {
        minutes < 1 -> "الآن"
        minutes < 60 -> "منذ " + ar(minutes) + " دقيقة"
        minutes < 1440 -> "منذ " + ar(minutes / 60) + " ساعة"
        else -> "منذ " + ar(minutes / 1440) + " يوم"
    }
}

private fun parseIso(s: String?): Long? {
    if (s.isNullOrBlank()) return null
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'")
    for (p in patterns) {
        try {
            return SimpleDateFormat(p, Locale.US).parse(s)?.time
        } catch (_: Exception) { }
    }
    return null
}

private fun readSource(ctx: Context, key: String, url: String): Triple<String?, Long?, String?> {
    return try {
        val body = Net.get(url)
        Cache.put(ctx, key, body)
        Triple(body, Cache.at(ctx, key), null)
    } catch (e: Exception) {
        val cached = Cache.body(ctx, key)
        Triple(cached, Cache.at(ctx, key), e.message ?: "تعذر الاتصال")
    }
}

fun loadHome(ctx: Context): HomeData {
    val rows = mutableListOf<FeedRow>()
    val stats = mutableListOf<StatCard>()
    val sources = mutableListOf<SourceState>()

    // أخبار مِرصد
    val (newsBody, newsAt, newsErr) = readSource(ctx, "news", NEWS_URL)
    sources += SourceState("أخبار مِرصد", newsErr == null, newsAt, newsErr)
    if (newsBody != null) {
        try {
            // شكل الملف الحقيقي: { "news": [ { "t": عنوان, "at": وقت, "src": مصدر, "srcUrl": رابط } ] }
            val arr = JSONObject(newsBody).optJSONArray("news") ?: JSONArray()
            for (i in 0 until minOf(arr.length(), 4)) {
                val o = arr.optJSONObject(i) ?: continue
                rows += FeedRow(
                    text = o.optString("t").ifBlank { "خبر بدون عنوان" },
                    source = (o.optString("src").ifBlank { "أخبار مِرصد" }),
                    at = parseIso(o.optString("at")),
                    url = o.optString("srcUrl").takeIf { it.isNotBlank() },
                )
            }
            if (arr.length() > 0) stats += StatCard("أخبار مِرصد", arGroup(arr.length().toLong()), "في آخر سحب")
        } catch (_: Exception) { }
    }

    // أسعار الذهب
    val (goldBody, goldAt, goldErr) = readSource(ctx, "gold", GOLD_URL)
    sources += SourceState("أسعار الذهب", goldErr == null, goldAt, goldErr)
    if (goldBody != null) {
        try {
            val o = JSONObject(goldBody)
            // شكل الملف الحقيقي: { "gold21": 5605, "gold24": 6406, "updatedAt": "...", "currency": "EGP" }
            val g21 = o.optDouble("gold21", Double.NaN).takeIf { !it.isNaN() }
            if (g21 != null) {
                rows += FeedRow("الذهب عيار ٢١: " + arGroup(g21.toLong()) + " ج.م", "أسعار الذهب", goldAt)
                stats += StatCard("الذهب عيار ٢١", arGroup(g21.toLong()), "جنيه للجرام")
            }
        } catch (_: Exception) { }
    }

    // فيديوهات يوتيوب
    val (ytBody, ytAt, ytErr) = readSource(ctx, "yt", YT_URL)
    sources += SourceState("فيديوهات يوتيوب", ytErr == null, ytAt, ytErr)
    if (ytBody != null) {
        try {
            val arr = JSONObject(ytBody).optJSONArray("videos") ?: JSONArray()
            if (arr.length() > 0) {
                val first = arr.optJSONObject(0)
                rows += FeedRow(
                    "آخر فيديو يوتيوب: " + (first?.optString("title") ?: ""),
                    "فيديوهات يوتيوب",
                    parseIso(first?.optString("published") ?: first?.optString("published_at")) ?: ytAt,
                    first?.optString("url")?.takeIf { it.isNotBlank() },
                )
                stats += StatCard("فيديوهات يوتيوب", arGroup(arr.length().toLong()), "في آخر سحب")
            }
        } catch (_: Exception) { }
    }

    // التفاعلات: متابعين + تفاعل آخر ٧ أيام
    val (engBody, engAt, engErr) = readSource(ctx, "eng", ENG_URL)
    sources += SourceState("التفاعلات", engErr == null, engAt, engErr)
    if (engBody != null) {
        try {
            val root = JSONObject(engBody)
            val pages = root.optJSONObject("facebook")
            var followers = 0L
            var week = 0L
            var pagesWithData = 0
            if (pages != null) {
                val it = pages.keys()
                while (it.hasNext()) {
                    val p = pages.optJSONObject(it.next()) ?: continue
                    if (p.has("followers")) { followers += p.optLong("followers"); pagesWithData++ }
                    val w = p.optJSONObject("week")
                    if (w != null) week += w.optLong("likes") + w.optLong("comments") + w.optLong("shares")
                }
            }
            if (pagesWithData > 0) stats += StatCard("متابعين الصفحات", arGroup(followers), "مجموع " + ar(pagesWithData) + " صفحات")
            if (week > 0) stats += StatCard("تفاعل آخر ٧ أيام", arGroup(week), "لايكات + كومنتات + مشاركات")
        } catch (_: Exception) { }
    }

    val sorted = rows.sortedByDescending { it.at ?: 0L }.take(6)
    // تحويل شامل: أي رقم جوه أي نص جاي من مصدر (عنوان خبر، اسم، خطأ) بيطلع عربي-هندي
    return HomeData(
        rows = sorted.map { it.copy(text = ar(it.text), source = ar(it.source)) },
        stats = stats.map { it.copy(label = ar(it.label), value = ar(it.value), hint = ar(it.hint)) },
        sources = sources.map { it.copy(name = ar(it.name), error = it.error?.let { e -> ar(e) }) },
    )
}
