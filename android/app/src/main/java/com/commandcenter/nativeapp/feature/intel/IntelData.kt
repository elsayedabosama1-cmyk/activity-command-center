package com.commandcenter.nativeapp.feature.intel

import android.content.Context
import com.commandcenter.nativeapp.data.Cache
import com.commandcenter.nativeapp.data.Net
import com.commandcenter.nativeapp.ui.ar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

// بيانات الاستخبارات والرصد: نفس مصادر نسخة الويب بالحرف
// (src/platform/live-feed.ts) — أخبار مِرصد، أسعار الذهب، وشبكة الرادار الشخصي.
// العقد هنا مقروء من الملفات الحقيقية: news[].t/b/cat/src/srcUrl/at،
// gold.details["24"|"21"|"18"].sell/buy، radar.sources[] وradar.topics[].

const val NEWS_URL = "https://elsayedabosama3.github.io/mirsad-news/data/news.json"
const val GOLD_URL = "https://elsayedabosama3.github.io/mirsad-news/data/gold.json"
const val RADAR_URL = "https://raw.githubusercontent.com/elsayedabosama1-cmyk/personal-radar/main/data/radar.json"

private const val C_NEWS = "live_news"
private const val C_GOLD = "live_gold"
private const val C_RADAR = "live_radar"

data class NewsItem(
    val id: String,
    val title: String,
    val body: String,
    val cat: String,
    val src: String,
    val url: String,
    val at: Long,
)

data class Karat(val sell: Double, val buy: Double, val confirmed: Boolean)

data class GoldQuote(
    val updatedAt: String,
    val confirmed: Boolean,
    val karat: Map<String, Karat>,
    val pound: Double?,
    val ounceUsd: Double?,
    val usdEgp: Double?,
    val silver999: Double?,
)

data class RadarSource(
    val key: String,
    val name: String,
    val platform: String,
    val url: String,
    val status: String,
    val items24h: Int,
    val error: String?,
)

data class RadarItem(
    val id: String,
    val title: String,
    val url: String,
    val sourceName: String,
    val platform: String,
    val publishedAt: String,
    val excerpt: String,
)

data class RadarTopic(
    val id: String,
    val title: String,
    val category: String,
    val items: List<RadarItem>,
    val itemCount: Int,
    val sourceCount: Int,
    val firstSeenAt: String,
    val lastActivityAt: String,
    val geoScope: String,
    val trendScore: Double?,
    val trendStateLabel: String,
    val sentiment: String,
    val confidence: Double?,
    val summary: String,
)

data class Radar(
    val generatedAt: String,
    val windowHours: Int,
    val topicsCount: Int,
    val itemsCount: Int,
    val multiSourceTopics: Int,
    val sourcesOk: Int,
    val sourcesFailed: Int,
    val sources: List<RadarSource>,
    val topics: List<RadarTopic>,
)

data class LiveState(
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val news: List<NewsItem> = emptyList(),
    val gold: GoldQuote? = null,
    val radar: Radar? = null,
    val fetchedAt: Long = 0L,
    val fromCache: Boolean = false,
    val errors: List<String> = emptyList(),
) {
    val categories: List<String> get() = news.map { it.cat }.distinct().take(8)
}

// ---------- قراءة الملفات ----------

fun parseNews(raw: String): List<NewsItem> {
    val root = JSONObject(raw)
    val arr = root.optJSONArray("news") ?: return emptyList()
    val out = ArrayList<NewsItem>(arr.length())
    for (i in 0 until arr.length()) {
        val n = arr.optJSONObject(i) ?: continue
        val title = n.optString("t").trim()
        if (title.isEmpty()) continue
        out += NewsItem(
            id = n.optString("id").ifBlank { "n" + i },
            title = title,
            body = n.optString("b").trim(),
            cat = n.optString("cat").ifBlank { "عام" },
            src = n.optString("src").ifBlank { "مِرصد" },
            url = n.optString("srcUrl").ifBlank { n.optString("realUrl") },
            at = n.optLong("at", 0L),
        )
    }
    return out.sortedByDescending { it.at }
}

private fun num(o: JSONObject, key: String): Double? {
    if (!o.has(key) || o.isNull(key)) return null
    val v = o.optDouble(key, Double.NaN)
    return if (v.isNaN() || v <= 0.0) null else v
}

fun parseGold(raw: String): GoldQuote? {
    val root = JSONObject(raw)
    val details = root.optJSONObject("details") ?: JSONObject()
    val karat = LinkedHashMap<String, Karat>()
    listOf("24", "21", "18").forEach { k ->
        val row = details.optJSONObject(k) ?: return@forEach
        val sell = num(row, "sell") ?: return@forEach
        karat[k] = Karat(sell = sell, buy = num(row, "buy") ?: sell, confirmed = row.optBoolean("confirmed", false))
    }
    if (karat.isEmpty()) return null
    return GoldQuote(
        updatedAt = root.optString("updatedAt").ifBlank { root.optString("silverUpdatedAt") },
        confirmed = root.optBoolean("confirmed", false),
        karat = karat,
        pound = num(root, "goldPound"),
        ounceUsd = num(root, "ounceUsd"),
        usdEgp = num(root, "usdGoldDollar"),
        silver999 = num(root, "silver999"),
    )
}

fun parseRadar(raw: String): Radar? {
    val root = JSONObject(raw)
    val counts = root.optJSONObject("counts") ?: return null
    val topicsArr = root.optJSONArray("topics") ?: return null
    val sourcesArr = root.optJSONArray("sources") ?: return null

    val sources = ArrayList<RadarSource>(sourcesArr.length())
    for (i in 0 until sourcesArr.length()) {
        val s = sourcesArr.optJSONObject(i) ?: continue
        sources += RadarSource(
            key = s.optString("key").ifBlank { s.optString("id") },
            name = s.optString("name").ifBlank { s.optString("key") },
            platform = s.optString("platform"),
            url = s.optString("url"),
            status = s.optString("status").ifBlank { "active" },
            items24h = s.optInt("items_24h", 0),
            error = s.optString("error").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    val topics = ArrayList<RadarTopic>(topicsArr.length())
    for (i in 0 until topicsArr.length()) {
        val t = topicsArr.optJSONObject(i) ?: continue
        val itemsArr = t.optJSONArray("items")
        val items = ArrayList<RadarItem>()
        if (itemsArr != null) for (j in 0 until itemsArr.length()) {
            val it0 = itemsArr.optJSONObject(j) ?: continue
            items += RadarItem(
                id = it0.optString("id"),
                title = it0.optString("title"),
                url = it0.optString("url"),
                sourceName = it0.optString("source_name").ifBlank { it0.optString("source") },
                platform = it0.optString("platform"),
                publishedAt = it0.optString("published_at").ifBlank { it0.optString("collected_at") },
                excerpt = it0.optString("excerpt"),
            )
        }
        topics += RadarTopic(
            id = t.optString("id"),
            title = t.optString("title"),
            category = t.optString("category"),
            items = items,
            itemCount = t.optInt("item_count", items.size),
            sourceCount = t.optInt("source_count", 1),
            firstSeenAt = t.optString("first_seen_at"),
            lastActivityAt = t.optString("last_activity_at"),
            geoScope = t.optString("geo_scope"),
            trendScore = num(t, "trend_score"),
            trendStateLabel = t.optString("trend_state_label"),
            sentiment = t.optString("sentiment_label"),
            confidence = num(t, "confidence"),
            summary = t.optString("summary"),
        )
    }

    return Radar(
        generatedAt = root.optString("generated_at"),
        windowHours = root.optInt("window_hours", 24),
        topicsCount = counts.optInt("topics", topics.size),
        itemsCount = counts.optInt("items", 0),
        multiSourceTopics = counts.optInt("multi_source_topics", 0),
        sourcesOk = counts.optInt("sources_ok", 0),
        sourcesFailed = counts.optInt("sources_failed", 0),
        sources = sources,
        topics = topics,
    )
}

// ---------- المخزن الحيّ ----------

object LiveIntel {

    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state

    fun ensureLoaded(ctx: Context) {
        if (_state.value.loaded) return
        val cached = readCache(ctx)
        _state.value = cached.copy(loaded = true, fromCache = true)
    }

    private fun readCache(ctx: Context): LiveState {
        val news = Cache.body(ctx, C_NEWS)?.let { runCatching { parseNews(it) }.getOrNull() } ?: emptyList()
        val gold = Cache.body(ctx, C_GOLD)?.let { runCatching { parseGold(it) }.getOrNull() }
        val radar = Cache.body(ctx, C_RADAR)?.let { runCatching { parseRadar(it) }.getOrNull() }
        val at = listOfNotNull(Cache.at(ctx, C_NEWS), Cache.at(ctx, C_GOLD), Cache.at(ctx, C_RADAR)).maxOrNull() ?: 0L
        return LiveState(news = news, gold = gold, radar = radar, fetchedAt = at)
    }

    suspend fun refresh(ctx: Context) {
        val before = _state.value
        _state.value = before.copy(loading = true)
        val errors = ArrayList<String>()

        val news = withContext(Dispatchers.IO) {
            runCatching { Net.get(NEWS_URL) }.onFailure { errors += "أخبار مِرصد: " + reason(it) }
                .getOrNull()?.let { raw -> runCatching { parseNews(raw) }.onSuccess { Cache.put(ctx, C_NEWS, raw) }.getOrNull() }
        }
        val gold = withContext(Dispatchers.IO) {
            runCatching { Net.get(GOLD_URL) }.onFailure { errors += "أسعار الذهب: " + reason(it) }
                .getOrNull()?.let { raw -> runCatching { parseGold(raw) }.onSuccess { Cache.put(ctx, C_GOLD, raw) }.getOrNull() }
        }
        val radar = withContext(Dispatchers.IO) {
            runCatching { Net.get(RADAR_URL) }.onFailure { errors += "الرادار: " + reason(it) }
                .getOrNull()?.let { raw -> runCatching { parseRadar(raw) }.onSuccess { Cache.put(ctx, C_RADAR, raw) }.getOrNull() }
        }

        val now = System.currentTimeMillis()
        _state.value = LiveState(
            loaded = true,
            loading = false,
            news = news ?: before.news,
            gold = gold ?: before.gold,
            radar = radar ?: before.radar,
            fetchedAt = if (news != null || gold != null || radar != null) now else before.fetchedAt,
            fromCache = news == null && gold == null && radar == null,
            errors = errors,
        )
    }

    private fun reason(e: Throwable): String = e.message ?: "تعذر الجلب"
}

// ---------- البحث في وحدة الاستخبارات ----------
// بحث بالكلام في الأخبار وإشارات الرادار ومنشوراتها وأسعار الذهب. دالة خالصة
// عشان تتختبر من غير شاشة ولا شبكة.

enum class HitKind(val label: String) { NEWS("خبر"), TOPIC("إشارة"), ITEM("منشور"), GOLD("سعر") }

data class SearchHit(
    val id: String,
    val kind: HitKind,
    val title: String,
    val subtitle: String,
    val at: Long,
    val body: String,
    val url: String,
)

private fun norm(text: String): String =
    text.trim().lowercase().replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')

private fun matches(query: String, vararg fields: String): Boolean {
    if (query.isBlank()) return false
    val q = norm(query)
    return fields.any { norm(it).contains(q) }
}

fun searchAll(state: LiveState, query: String, kind: HitKind? = null): List<SearchHit> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val out = ArrayList<SearchHit>()

    state.news.forEach { n ->
        if (matches(q, n.title, n.body, n.cat, n.src)) {
            out += SearchHit(
                id = "news:" + n.id,
                kind = HitKind.NEWS,
                title = n.title,
                subtitle = n.src + " · " + n.cat,
                at = n.at,
                body = n.body,
                url = n.url,
            )
        }
    }

    state.radar?.topics?.forEach { t ->
        val itemHit = t.items.any { matches(q, it.title, it.excerpt, it.sourceName) }
        if (matches(q, t.title, t.summary, t.category, t.trendStateLabel, t.sentiment) || itemHit) {
            out += SearchHit(
                id = "topic:" + t.id,
                kind = HitKind.TOPIC,
                title = t.title,
                subtitle = ar(t.sourceCount) + " مصدر · " + ar(t.itemCount) + " منشور" +
                    (if (t.trendStateLabel.isBlank()) "" else " · " + t.trendStateLabel),
                at = parseIsoPublic(t.lastActivityAt) ?: 0L,
                body = t.summary.ifBlank { t.items.joinToString(" · ") { it.title } },
                url = t.items.firstOrNull()?.url.orEmpty(),
            )
        }
        t.items.forEach { item ->
            if (matches(q, item.title, item.excerpt, item.sourceName, item.platform)) {
                out += SearchHit(
                    id = "item:" + item.id + ":" + t.id,
                    kind = HitKind.ITEM,
                    title = item.title,
                    subtitle = item.sourceName.ifBlank { "مصدر" } + " · " + t.title,
                    at = parseIsoPublic(item.publishedAt) ?: 0L,
                    body = item.excerpt,
                    url = item.url,
                )
            }
        }
    }

    state.gold?.let { g ->
        val karatText = listOf("24", "21", "18").joinToString(" · ") { k ->
            val row = g.karat[k]
            if (row == null) "" else "عيار " + k + ": " + row.sell.toLong()
        }
        val hay = "ذهب عيار سعر جرام gold " + karatText + " " + (g.pound?.toLong()?.toString() ?: "")
        if (matches(q, hay)) {
            out += SearchHit(
                id = "gold",
                kind = HitKind.GOLD,
                title = "أسعار الذهب الآن",
                subtitle = if (g.confirmed) "مؤكد" else "قيد التأكيد",
                at = parseIsoPublic(g.updatedAt) ?: 0L,
                body = karatText +
                    (g.pound?.let { " · الجنيه الذهب: " + it.toLong() } ?: "") +
                    (g.usdEgp?.let { " · دولار الصاغة: " + it } ?: ""),
                url = "",
            )
        }
    }

    val filtered = if (kind == null) out else out.filter { it.kind == kind }
    return filtered.sortedByDescending { it.at }
}

// تحويل وقت ISO من غير الاعتماد على شاشة: نفس المنطق الموجود في الرصد.
fun parseIsoPublic(iso: String): Long? {
    if (iso.isBlank()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )
    for (p in patterns) {
        val f = java.text.SimpleDateFormat(p, java.util.Locale.US)
        if (p.endsWith("'Z'")) f.timeZone = java.util.TimeZone.getTimeZone("UTC")
        try {
            val d = f.parse(iso) ?: continue
            return d.time
        } catch (_: Exception) {
        }
    }
    return null
}
