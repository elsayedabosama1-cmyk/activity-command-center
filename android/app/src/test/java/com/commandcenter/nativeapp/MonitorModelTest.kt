package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.intel.RadarItem
import com.commandcenter.nativeapp.feature.intel.RadarTopic
import com.commandcenter.nativeapp.feature.monitor.forecastNext
import com.commandcenter.nativeapp.feature.monitor.hourlyCounts
import com.commandcenter.nativeapp.feature.monitor.movingAverage
import com.commandcenter.nativeapp.feature.monitor.parseIso
import com.commandcenter.nativeapp.feature.monitor.trendBreakdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// حسابات الرصد والتنبؤ: تحويل الوقت، عدّ الساعات، والتوقع.
class MonitorModelTest {

    private fun iso(ms: Long): String {
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.format(java.util.Date(ms))
    }

    private fun topic(id: String, at: Long, state: String = "قيد المتابعة") = RadarTopic(
        id = id,
        title = "موضوع " + id,
        category = "news",
        items = emptyList<RadarItem>(),
        itemCount = 1,
        sourceCount = 1,
        firstSeenAt = iso(at),
        lastActivityAt = iso(at),
        geoScope = "egypt",
        trendScore = 50.0,
        trendStateLabel = state,
        sentiment = "محايد",
        confidence = 0.4,
        summary = "",
    )

    @Test
    fun parsesUtcIsoWithAndWithoutMillis() {
        val withMillis = parseIso("2027-01-02T11:28:13.086Z")
        val withoutMillis = parseIso("2027-01-02T11:28:13Z")
        assertNotNull(withMillis)
        assertNotNull(withoutMillis)
        assertEquals(86L, withMillis!! - withoutMillis!!)
        assertNull(parseIso(""))
        assertNull(parseIso("مش وقت"))
    }

    @Test
    fun hourlyCountsBucketsTheLastHours() {
        val now = parseIso("2027-01-02T12:00:00.000Z")!!
        val topics = listOf(
            topic("a", now - 10 * 60_000L),
            topic("b", now - 70 * 60_000L),
            topic("c", now - 70 * 60_000L),
        )
        val buckets = hourlyCounts(topics, now, 24)
        assertEquals(24, buckets.size)
        // آخر عمود بيغطي الساعة الجارية (١٢:٠٠)، فالموضوع اللي قبلها بـ١٠ دقايق في العمود اللي قبله
        assertEquals(0, buckets.last().count)
        assertEquals(1, buckets[buckets.size - 2].count)
        assertEquals(2, buckets[buckets.size - 3].count)
        assertEquals(3, buckets.sumOf { it.count })
    }

    @Test
    fun forecastUsesMovingAverageOfLastThreeHours() {
        assertEquals(0.0, forecastNext(emptyList(), 6), 0.001)
        assertEquals(6.0, forecastNext(listOf(1, 1, 1), 6), 0.001)
        assertEquals(1.0, movingAverage(listOf(9, 1, 1, 1)), 0.001)
        assertTrue(forecastNext(listOf(0, 0, 4), 3) > 0.0)
    }

    @Test
    fun trendBreakdownCountsStates() {
        val now = 1_800_000_000_000L
        val rows = trendBreakdown(listOf(topic("a", now, "متصاعد"), topic("b", now, "متصاعد"), topic("c", now, "هادئ")))
        assertEquals("متصاعد", rows.first().first)
        assertEquals(2, rows.first().second)
    }
}
