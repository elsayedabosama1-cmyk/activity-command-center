package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.intel.HitKind
import com.commandcenter.nativeapp.feature.intel.LiveState
import com.commandcenter.nativeapp.feature.intel.NewsItem
import com.commandcenter.nativeapp.feature.intel.PagePost
import com.commandcenter.nativeapp.feature.intel.searchAll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// البحث العربي: «ملجا» لازم تلاقي «ملجأ»، و«ايتام» تلاقي «أيتام»، والجملة الطويلة
// بتتقسّم لكلمات كل واحدة بتتطابق لوحدها. وصفحات المستخدم نفسها بقت جوه الفهرس.
class IntelArabicSearchTest {

    private val news = listOf(
        NewsItem(
            id = "n1",
            title = "افتتاح ملجأ الأيتام الجديد بالمحلة",
            body = "تفاصيل عن ملجأ الأيتام وخطة التطوير",
            cat = "أخبار مصر",
            src = "مِرصد",
            url = "https://example.com/n1",
            at = 1_790_000_000_000L,
        ),
        NewsItem(
            id = "n2",
            title = "ارتفاع أسعار الذهب في مصر",
            body = "عيار ٢١ سجل رقماً جديداً",
            cat = "اقتصاد",
            src = "مِرصد",
            url = "https://example.com/n2",
            at = 1_790_100_000_000L,
        ),
    )

    private val pages = listOf(
        PagePost(
            id = "p1",
            pageId = "892320017458135",
            pageName = "بتوقيت المحلة",
            title = "تطوير ملجأ الأيتام بالمحلة",
            body = "الملجا بيخدم الأيتام في المحلة، والمطبخ محتاج صيانة.",
            url = "https://www.facebook.com/892320017458135/posts/1",
            at = 1_789_000_000_000L,
        ),
    )

    private val state = LiveState(loaded = true, news = news, pages = pages)

    @Test
    fun fullPhraseMatchesWhenWrittenWithoutHamza() {
        val hits = searchAll(state, "ملجا الايتام بالمحلة")
        assertTrue("لازم الجملة ترجّع نتايج", hits.isNotEmpty())
        assertEquals("news:n1", hits.first().id)
    }

    @Test
    fun eachShortWordWorksOnItsOwn() {
        listOf("ملجا", "ايتام", "المحلة").forEach { word ->
            val hits = searchAll(state, word)
            assertTrue("كلمة «$word» لازم ترجّع نتيجة", hits.isNotEmpty())
        }
    }

    @Test
    fun diacriticsAndTatweelAreIgnored() {
        assertTrue(searchAll(state, "مَلْجَـأ").isNotEmpty())
        assertTrue(searchAll(state, "الأيتام").isNotEmpty())
    }

    @Test
    fun pagesAreIndexedAsTheirOwnKind() {
        val hits = searchAll(state, "ملجا", HitKind.PAGE)
        assertTrue("منشور الصفحة لازم يظهر بنوع «صفحتي»", hits.any { it.kind == HitKind.PAGE })
        assertTrue(hits.all { it.kind == HitKind.PAGE })
    }

    @Test
    fun newsStillFoundAlongsidePages() {
        val hits = searchAll(state, "ملجا")
        assertTrue(hits.any { it.id == "news:n1" })
        assertTrue(hits.any { it.id == "page:p1" })
    }

    @Test
    fun unrelatedWordReturnsNothing() {
        assertTrue(searchAll(state, "بورصة").isEmpty())
    }
}
