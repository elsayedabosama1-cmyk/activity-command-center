package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.intel.parseGold
import com.commandcenter.nativeapp.feature.intel.parseNews
import com.commandcenter.nativeapp.feature.intel.parseRadar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// عقود ملفات المصادر الحقيقية: نفس الشكل اللي في data/ والـAPI،
// لو مفتاح اتغيّر الاختبار بيفشل قبل ما الشاشة تطلع فاضية.
class IntelParseTest {

    private val newsRaw = """
    {"version":1,"news":[
      {"id":"n1","t":"عنوان أول","b":"نص الخبر","cat":"اقتصاد","src":"القاهرة 24","srcUrl":"https://example.com/1","at":1798900000000},
      {"id":"n2","t":"عنوان تاني","b":"","cat":"سياسة","src":"مِرصد","srcUrl":"https://example.com/2","at":1798900500000}
    ]}
    """

    private val goldRaw = """
    {"updatedAt":"2027-01-01T20:59:30+02:00","currency":"EGP","confirmed":true,
     "details":{"24":{"sell":6406,"buy":6380,"confirmed":true},"21":{"sell":5605,"buy":5590,"confirmed":true}},
     "goldPound":44840,"ounceUsd":4330.5,"usdGoldDollar":50.9,"silver999":62.5}
    """

    private val radarRaw = """
    {"generated_at":"2027-01-02T11:28:13.086Z","window_hours":24,
     "counts":{"topics":2,"items":3,"multi_source_topics":1,"sources_ok":18,"sources_failed":1},
     "sources":[
       {"key":"bbc-arabic","name":"BBC عربي","platform":"rss","url":"https://feeds.bbci.co.uk/arabic/rss.xml","status":"active","items_24h":10,"error":null},
       {"key":"bad","name":"مصدر متعطل","platform":"rss","url":"https://example.com/rss","status":"error","items_24h":0,"error":"HTTP 500"}
     ],
     "topics":[
       {"id":1,"title":"موضوع أول","category":"news","items":[{"id":"i1","title":"منشور","url":"https://example.com/a","source":"cairo24","source_name":"القاهرة 24","platform":"rss","published_at":"2027-01-02T11:00:00.000Z","collected_at":"2027-01-02T11:05:00.000Z","excerpt":"مقتطف"}],
        "item_count":1,"source_count":1,"first_seen_at":"2027-01-02T11:00:00.000Z","last_activity_at":"2027-01-02T11:00:00.000Z","status":"open","geo_scope":"egypt","trend_score":100,"trend_state":"monitoring","trend_state_label":"قيد المتابعة","sentiment_label":"محايد","confidence":0.4,"summary":"ملخص"}
     ]}
    """

    @Test
    fun newsParsesRealKeysAndSortsNewestFirst() {
        val items = parseNews(newsRaw)
        assertEquals(2, items.size)
        assertEquals("عنوان تاني", items.first().title)
        assertEquals("اقتصاد", items.last().cat)
        assertEquals("https://example.com/1", items.last().url)
        assertEquals(1798900500000L, items.first().at)
    }

    @Test
    fun newsWithoutTitleIsDropped() {
        val items = parseNews("""{"news":[{"id":"x","t":"   ","at":1}]}""")
        assertTrue(items.isEmpty())
    }

    @Test
    fun goldReadsKaratDetails() {
        val gold = parseGold(goldRaw)
        assertNotNull(gold)
        assertEquals(6406.0, gold!!.karat["24"]!!.sell, 0.01)
        assertEquals(5605.0, gold.karat["21"]!!.sell, 0.01)
        assertEquals(44840.0, gold.pound!!, 0.01)
        assertTrue(gold.confirmed)
        assertNull(gold.karat["18"])
    }

    @Test
    fun goldWithoutValidKaratsIsNull() {
        assertNull(parseGold("""{"details":{},"updatedAt":"x"}"""))
    }

    @Test
    fun radarReadsCountsSourcesAndTopics() {
        val radar = parseRadar(radarRaw)
        assertNotNull(radar)
        assertEquals(2, radar!!.topicsCount)
        assertEquals(18, radar.sourcesOk)
        assertEquals(1, radar.sourcesFailed)
        assertEquals(2, radar.sources.size)
        assertEquals("HTTP 500", radar.sources.last().error)
        val topic = radar.topics.single()
        assertEquals("موضوع أول", topic.title)
        assertEquals(1, topic.items.size)
        assertEquals("القاهرة 24", topic.items.first().sourceName)
        assertEquals(100.0, topic.trendScore!!, 0.01)
        assertEquals("قيد المتابعة", topic.trendStateLabel)
    }

    @Test
    fun radarWithoutCountsIsNull() {
        assertNull(parseRadar("""{"topics":[]}"""))
    }
}
