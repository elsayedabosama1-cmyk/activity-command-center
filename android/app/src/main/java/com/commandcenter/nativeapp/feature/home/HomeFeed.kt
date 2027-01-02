package com.commandcenter.nativeapp.feature.home

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

// سحب المصادر الحية لشريط «الآن»، كل مصدر لوحده وبيتوازى مع الباقي.
// لو مصدر وقع بنعرض آخر نسخة محفوظة مع وقت سحبها، ولو مفيش محفوظ بنسمّيه للمستخدم.
internal object HomeFeed {

    private const val NEWS_URL = "https://raw.githubusercontent.com/elsayedabosama3/mirsad-news/main/data/news.json"
    private const val GOLD_URL = "https://raw.githubusercontent.com/elsayedabosama3/mirsad-news/main/data/gold.json"
    private const val REPO_DATA = "https://raw.githubusercontent.com/elsayedabosama2/activity-command-center/main/data/"
    private const val YT_URL = REPO_DATA + "youtube.json"
    private const val FB_URL = REPO_DATA + "facebook.json"
    private const val GH_URL = REPO_DATA + "github.json"
    private const val PREFS = "cc_home_cache"

    private class Fetched(val body: String?, val at: Long?, val fromCache: Boolean)

    private class Slot(val key: String, val name: String, val fetched: Fetched)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private suspend fun fetch(ctx: Context, key: String, url: String): Fetched = withContext(Dispatchers.IO) {
        try {
            // gh-pages و raw.githubusercontent بيخزّنوا نسخة؛ بنكسر الكاش كل ٥ دقايق
            val body = httpGet(url + "?v=" + (System.currentTimeMillis() / 300000L))
            val now = System.currentTimeMillis()
            prefs(ctx).edit().putString(key, body).putLong(key + "_at", now).apply()
            Fetched(body, now, false)
        } catch (_: Exception) {
            val cached = prefs(ctx).getString(key, null)
            Fetched(cached, prefs(ctx).getLong(key + "_at", 0L).takeIf { it > 0L }, true)
        }
    }

    private fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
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

    suspend fun load(ctx: Context): HomeState = coroutineScope {
        val specs = listOf(
            Triple("news", "أخبار مِرصد", NEWS_URL),
            Triple("gold", "أسعار الذهب", GOLD_URL),
            Triple("yt", "يوتيوب", YT_URL),
            Triple("fb", "فيسبوك", FB_URL),
            Triple("gh", "GitHub", GH_URL),
        )
        val slots: List<Slot> = specs
            .map { (key, name, url) -> async { Slot(key, name, fetch(ctx, key, url)) } }
            .awaitAll()

        val rows = mutableListOf<NowRow>()
        val failed = mutableListOf<String>()
        val cached = mutableListOf<String>()

        fun add(name: String, build: (String, Long?) -> NowRow?) {
            val slot = slots.firstOrNull { it.key == name } ?: return
            val body = slot.fetched.body
            if (body == null) {
                failed += slot.name
                return
            }
            if (slot.fetched.fromCache) cached += slot.name
            val row = try {
                build(body, slot.fetched.at)
            } catch (_: Exception) {
                null
            }
            if (row != null) rows += row else failed += slot.name
        }

        add("news") { b, at -> HomeRows.news(b, at) }
        add("gold") { b, at -> HomeRows.gold(b, at) }
        add("yt") { b, at -> HomeRows.video(b, at) }
        add("fb") { b, at -> HomeRows.post(b, at) }
        add("gh") { b, at -> HomeRows.github(b, at) }

        val now = System.currentTimeMillis()
        val (cards, synced) = HomeSeed.kpis(now, HomeStoreRef.store)
        HomeState(
            loading = false,
            rows = rows,
            kpis = cards,
            failedSources = failed,
            cachedSources = cached,
            refreshedAt = now,
            recordMillis = HomeSeed.recordMillis(),
            statsSynced = synced,
        )
    }
}
