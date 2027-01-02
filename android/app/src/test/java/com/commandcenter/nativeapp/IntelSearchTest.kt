package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.intel.GoldQuote
import com.commandcenter.nativeapp.feature.intel.HitKind
import com.commandcenter.nativeapp.feature.intel.Karat
import com.commandcenter.nativeapp.feature.intel.LiveState
import com.commandcenter.nativeapp.feature.intel.NewsItem
import com.commandcenter.nativeapp.feature.intel.Radar
import com.commandcenter.nativeapp.feature.intel.RadarItem
import com.commandcenter.nativeapp.feature.intel.RadarTopic
import com.commandcenter.nativeapp.feature.intel.searchAll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// بحث وحدة الاستخبارات: بالكلام في الأخبار والإشارات والمنشورات والأسعار،
// والنتايج مرتبة بالأحدث.
class IntelSearchTest {

    private fun news(id: String, title: String, at: Long, cat: String = "اقتصاد") = NewsItem(
        id = id,
        title = title,
        body = "نص " + title,
        cat = cat,
        src = "مِرصد",
        url = "https://example.com/" + id,
        at = at,
    )

    private fun item(id: String, title: String, at: String, source: String = "القاهرة 24") = RadarItem(
        id = id,
        title = title,
        url = "https://example.com/" + id,
        sourceName = source,
        platform = "rss",
        publishedAt = at,
        excerpt = "مقتطف " + title,
    )

    private fun topic(id: String, title: String, at: String, items: List<RadarItem>) = RadarTopic(
        id = id,
        title = title,
        category = "news",
        items = items,
        itemCount = items.size,
        sourceCount = 1,
        firstSeenAt = at,
        lastActivityAt = at,
        geoScope = "egypt",
        trendScore = 60.0,
        trendStateLabel = "قيد المتابعة",
        sentiment = "محايد",
        confidence = 0.5,
        summary = "ملخص " + title,
    )

    private val state = LiveState(
        loaded = true,
        news = listOf(
            news("n1", "ارتفاع أسعار الذهب في مصر", 1_798_900_000_000L),
            news("n2", "اجتماع الحكومة حول الموازنة", 1_798_990_000_000L, "سياسة"),
        ),
        gold = GoldQuote(
            updatedAt = "2027-01-02T11:00:00.000Z",
            confirmed = true,
            karat = mapOf("21" to Karat(5615.0, 5590.0, true), "24" to Karat(6417.0, 6382.0, true)),
            pound = 44840.0,
            ounceUsd = 3575.0,
            usdEgp = 50.37,
            silver999 = 62.5,
        ),
        radar = Radar(
            generatedAt = "2027-01-02T11:28:13.086Z",
            windowHours = 24,
            topicsCount = 2,
            itemsCount = 3,
            multiSourceTopics = 1,
            sourcesOk = 18,
            sourcesFailed = 0,
            sources = emptyList(),
            topics = listOf(
                topic("t1", "أزمة المواصلات في المحلة", "2027-01-02T10:00:00.000Z", listOf(item("i1", "تقرير عن المواصلات", "2027-01-02T09:30:00.000Z"))),
                topic("t2", "مناقشة الموازنة العامة", "2027-01-02T11:00:00.000Z", listOf(item("i2", "خبر الموازنة", "2027-01-02T10:45:00.000Z"))),
            ),
        ),
    )

    @Test
    fun findsNewsByWordsAndSortsNewestFirst() {
        val hits = searchAll(state, "الموازنة")
        assertTrue(hits.isNotEmpty())
        assertEquals(HitKind.NEWS, hits.first().kind)
        assertTrue(hits.first().title.contains("الموازنة"))
        assertEquals(hits.map { it.at }.sortedDescending(), hits.map { it.at })
    }

    @Test
    fun findsRadarTopicsAndTheirPosts() {
        val topics = searchAll(state, "المواصلات")
        assertTrue(topics.any { it.kind == HitKind.TOPIC })
        assertTrue(topics.any { it.kind == HitKind.ITEM })
    }

    @Test
    fun goldIsSearchableByWord() {
        val hits = searchAll(state, "ذهب")
        assertTrue(hits.any { it.kind == HitKind.GOLD })
        val gold = hits.first { it.kind == HitKind.GOLD }
        assertTrue(gold.body.contains("عيار"))
    }

    @Test
    fun typeFilterNarrowsResults() {
        val onlyTopics = searchAll(state, "الموازنة", HitKind.TOPIC)
        assertTrue(onlyTopics.all { it.kind == HitKind.TOPIC })
        val onlyNews = searchAll(state, "الموازنة", HitKind.NEWS)
        assertTrue(onlyNews.all { it.kind == HitKind.NEWS })
    }

    @Test
    fun emptyQueryReturnsNothing() {
        assertTrue(searchAll(state, "   ").isEmpty())
    }

    @Test
    fun matchesWithoutHamzaVariants() {
        // «اسعار» من غير همزة لازم تلاقي «أسعار»
        assertTrue(searchAll(state, "اسعار").isNotEmpty())
    }
}
