package com.commandcenter.nativeapp.feature.intel

import android.content.Context
import com.commandcenter.nativeapp.data.Cache
import com.commandcenter.nativeapp.data.Net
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
