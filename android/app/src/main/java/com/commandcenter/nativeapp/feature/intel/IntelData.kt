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

const val NEWS_URL = "https://raw.githubusercontent.com/elsayedabosama3/mirsad-news/main/data/news.json"
const val GOLD_URL = "https://raw.githubusercontent.com/elsayedabosama3/mirsad-news/main/data/gold.json"
const val RADAR_URL = "https://raw.githubusercontent.com/elsayedabosama1-cmyk/personal-radar/main/data/radar.json"
// أرشيف صفحات المستخدم نفسها (خمس صفحات) — ملف ثابت في ريبو GitHub، بيتقرا من raw
const val PAGES_URL = "https://raw.githubusercontent.com/elsayedabosama2/activity-command-center/main/data/engagement.json"

private const val C_NEWS = "live_news"
private const val C_GOLD = "live_gold"
private const val C_RADAR = "live_radar"
private const val C_PAGES = "live_pages"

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
    val pages: List<PagePost> = emptyList(),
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

// منشور من صفحات المستخدم نفسها (engagement.json: facebook -> {P0x: {name, page_id, posts[]}})
data class PagePost(
    val id: String,
    val pageId: String,
    val pageName: String,
    val title: String,
    val body: String,
    val url: String,
    val at: Long,
)

fun parsePages(raw: String): List<PagePost> {
    val root = JSONObject(raw)
    val pages = root.optJSONObject("facebook") ?: return emptyList()
    val out = ArrayList<PagePost>()
    val keys = pages.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        val page = pages.optJSONObject(key) ?: continue
        val pageId = page.optString("page_id").ifBlank { page.optString("id") }
        val pageName = page.optString("name").ifBlank { "صفحة" }
        val posts = page.optJSONArray("posts") ?: continue
        for (i in 0 until posts.length()) {
            val o = posts.optJSONObject(i) ?: continue
            val body = o.optString("text").ifBlank { o.optString("b") }.trim()
            val title = o.optString("t").ifBlank { o.optString("title") }.trim()
            if (title.isEmpty() && body.isEmpty()) continue
            val at = parseIsoPublic(o.optString("at")) ?: o.optLong("at", 0L)
            out += PagePost(
                id = o.optString("id").ifBlank { pageId + "-" + i },
                pageId = pageId,
                pageName = pageName,
                title = title.ifBlank { body.lineSequence().firstOrNull { it.isNotBlank() }?.take(120)?.trim() ?: "منشور" },
                body = body,
                url = o.optString("url").ifBlank { "https://www.facebook.com/" + pageId },
                at = at,
            )
        }
    }
    return out.sortedByDescending { it.at }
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
        val pages = Cache.body(ctx, C_PAGES)?.let { runCatching { parsePages(it) }.getOrNull() } ?: emptyList()
        val at = listOfNotNull(Cache.at(ctx, C_NEWS), Cache.at(ctx, C_GOLD), Cache.at(ctx, C_RADAR), Cache.at(ctx, C_PAGES)).maxOrNull() ?: 0L
        return LiveState(news = news, gold = gold, radar = radar, pages = pages, fetchedAt = at)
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

        val pages = withContext(Dispatchers.IO) {
            runCatching { Net.get(PAGES_URL) }.onFailure { errors += "صفحاتي: " + reason(it) }
                .getOrNull()?.let { raw -> runCatching { parsePages(raw) }.onSuccess { Cache.put(ctx, C_PAGES, raw) }.getOrNull() }
        }

        val now = System.currentTimeMillis()
        _state.value = LiveState(
            loaded = true,
            loading = false,
            news = news ?: before.news,
            gold = gold ?: before.gold,
            radar = radar ?: before.radar,
            pages = pages ?: before.pages,
            fetchedAt = if (news != null || gold != null || radar != null || pages != null) now else before.fetchedAt,
            fromCache = news == null && gold == null && radar == null && pages == null,
            errors = errors,
        )
    }

    private fun reason(e: Throwable): String = e.message ?: "تعذر الجلب"
}

// ---------- البحث في وحدة الاستخبارات ----------
// بحث بالكلام في الأخبار وإشارات الرادار ومنشوراتها وأسعار الذهب. دالة خالصة
// عشان تتختبر من غير شاشة ولا شبكة.

enum class HitKind(val label: String) { NEWS("خبر"), TOPIC("إشارة"), ITEM("منشور"), PAGE("صفحتي"), GOLD("سعر") }

data class SearchHit(
    val id: String,
    val kind: HitKind,
    val title: String,
    val subtitle: String,
    val at: Long,
    val body: String,
    val url: String,
)

// تطبيع عربي: همزات وألف مقصورة وتاء مربوطة وتشكيل وتطويل وعلامات ترقيم.
// الهدف إن «ملجا» تلاقي «ملجأ»، و«ايتام» تلاقي «أيتام»، و«المحله» تلاقي «المحلة».
fun normArabic(text: String): String {
    val sb = StringBuilder(text.length)
    for (ch in text) {
        val mapped = when (ch) {
            'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ', 'ٵ' -> 'ا'
            'ى', 'ی', 'ۍ' -> 'ي'
            'ة' -> 'ه'
            'ؤ' -> 'و'
            'ئ' -> 'ي'
            'ک' -> 'ك'
            else -> ch
        }
        val code = mapped.code
        val skip = code == 0x0640 || code == 0x0670 ||
            code in 0x064B..0x065F || code in 0x0610..0x061A || code in 0x06D6..0x06ED
        if (!skip) {
            if (mapped.isLetterOrDigit()) sb.append(mapped) else sb.append(' ')
        }
    }
    return sb.toString().lowercase().replace(Regex("\\s+"), " ").trim()
}

// كلمات البحث: كل كلمة في الجملة بتتطابق لوحدها (مش لازم الجملة تكون متتالية بالحرف).
fun queryTokens(query: String): List<String> =
    normArabic(query).split(' ').filter { it.length >= 2 }.distinct()

private fun countOf(hay: String, needle: String): Int {
    if (needle.isEmpty()) return 0
    var n = 0
    var from = 0
    while (true) {
        val at = hay.indexOf(needle, from)
        if (at < 0) break
        n++
        from = at + needle.length
    }
    return n
}

private fun haystack(vararg fields: String): String =
    fields.joinToString(" ") { normArabic(it) }

/** كل كلمة لازم تكون موجودة. صفر معناها مش تطابق. */
private fun scoreAll(tokens: List<String>, hay: String): Int {
    if (tokens.isEmpty()) return 0
    var total = 0
    for (t in tokens) {
        val c = countOf(hay, t)
        if (c == 0) return 0
        total += c
    }
    return total
}

/** أي كلمة موجودة بتحسب — بنستخدمها كخطة بديلة لما التطابق الكامل ميجيبش حاجة. */
private fun scoreAny(tokens: List<String>, hay: String): Int {
    if (tokens.isEmpty()) return 0
    var total = 0
    for (t in tokens) total += countOf(hay, t)
    return total
}

fun searchAll(state: LiveState, query: String, kind: HitKind? = null): List<SearchHit> {
    val tokens = queryTokens(query)
    if (tokens.isEmpty()) return emptyList()
    val scored = ArrayList<Pair<Int, SearchHit>>()

    fun add(
        kind0: HitKind,
        id: String,
        title: String,
        subtitle: String,
        at: Long,
        body: String,
        url: String,
        hay: String,
    ) {
        var sc = scoreAll(tokens, hay)
        if (sc == 0) sc = scoreAny(tokens, hay) / 3
        if (sc > 0) scored += sc to SearchHit(id, kind0, title, subtitle, at, body, url)
    }

    state.news.forEach { n ->
        add(
            HitKind.NEWS, "news:" + n.id, n.title, n.src + " · " + n.cat, n.at, n.body, n.url,
            haystack(n.title, n.body, n.cat, n.src),
        )
    }

    state.pages.forEach { p ->
        add(
            HitKind.PAGE, "page:" + p.id, p.title, p.pageName, p.at, p.body, p.url,
            haystack(p.title, p.body, p.pageName),
        )
    }

    state.radar?.topics?.forEach { t ->
        add(
            HitKind.TOPIC, "topic:" + t.id, t.title,
            ar(t.sourceCount) + " مصدر · " + ar(t.itemCount) + " منشور" +
                (if (t.trendStateLabel.isBlank()) "" else " · " + t.trendStateLabel),
            parseIsoPublic(t.lastActivityAt) ?: 0L,
            t.summary.ifBlank { t.items.joinToString(" · ") { it.title } },
            t.items.firstOrNull()?.url.orEmpty(),
            haystack(t.title, t.summary, t.category, t.trendStateLabel, t.sentiment, t.items.joinToString(" ") { it.title + " " + it.excerpt }),
        )
        t.items.forEach { item ->
            add(
                HitKind.ITEM, "item:" + item.id + ":" + t.id, item.title,
                item.sourceName.ifBlank { "مصدر" } + " · " + t.title,
                parseIsoPublic(item.publishedAt) ?: 0L, item.excerpt, item.url,
                haystack(item.title, item.excerpt, item.sourceName, item.platform),
            )
        }
    }

    state.gold?.let { g ->
        val karatText = listOf("24", "21", "18").joinToString(" · ") { k ->
            val row = g.karat[k]
            if (row == null) "" else "عيار " + k + ": " + row.sell.toLong()
        }
        add(
            HitKind.GOLD, "gold", "أسعار الذهب الآن", if (g.confirmed) "مؤكد" else "قيد التأكيد",
            parseIsoPublic(g.updatedAt) ?: 0L,
            karatText +
                (g.pound?.let { " · الجنيه الذهب: " + it.toLong() } ?: "") +
                (g.usdEgp?.let { " · دولار الصاغة: " + it } ?: ""),
            "",
            haystack("ذهب عيار سعر جرام gold " + karatText + " " + (g.pound?.toLong()?.toString() ?: "")),
        )
    }

    val filtered = if (kind == null) scored else scored.filter { it.second.kind == kind }
    return filtered
        .sortedWith(compareByDescending<Pair<Int, SearchHit>> { it.first }.thenByDescending { it.second.at })
        .map { it.second }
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
