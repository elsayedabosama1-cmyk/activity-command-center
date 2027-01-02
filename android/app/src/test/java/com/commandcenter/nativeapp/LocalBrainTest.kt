package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.assistant.LocalBrain
import com.commandcenter.nativeapp.feature.intel.GoldQuote
import com.commandcenter.nativeapp.feature.intel.Karat
import com.commandcenter.nativeapp.feature.intel.LiveState
import com.commandcenter.nativeapp.feature.intel.NewsItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// المساعد المحلي: بيفهم الأمر العربي وينفّذه على بيانات التطبيق من غير أي سيرفر.
class LocalBrainTest {

    private val state = LiveState(
        loaded = true,
        news = listOf(
            NewsItem(
                id = "n1",
                title = "افتتاح ملجأ الأيتام بالمحلة",
                body = "تفاصيل",
                cat = "أخبار مصر",
                src = "مِرصد",
                url = "",
                at = 1_790_000_000_000L,
            ),
        ),
        gold = GoldQuote(
            updatedAt = "2027-01-02T10:00:00Z",
            confirmed = true,
            karat = mapOf(
                "21" to Karat(sell = 5625.0, buy = 5500.0, confirmed = true),
                "24" to Karat(sell = 6429.0, buy = 6300.0, confirmed = true),
            ),
            pound = 45000.0,
            ounceUsd = 3575.96,
            usdEgp = 53.37,
            silver999 = null,
        ),
    )

    @Test
    fun searchIntentOpensIntelWithTheQuery() {
        val reply = LocalBrain.reply("ابحث عن ملجا الايتام بالمحلة", state)
        assertEquals("intel", reply.goTab)
        assertTrue(reply.text.contains("نتيجة"))
        assertEquals("ملجا الايتام بالمحله", reply.search)
    }

    @Test
    fun navigationIntentGoesToTheRightTab() {
        assertEquals("tasks", LocalBrain.reply("افتح المهام", state).goTab)
        assertEquals("monitor", LocalBrain.reply("روح للرصد", state).goTab)
        assertEquals("videos", LocalBrain.reply("افتح الفيديوهات", state).goExtra)
    }

    @Test
    fun goldIntentReadsTheNumbers() {
        val reply = LocalBrain.reply("أسعار الذهب", state)
        assertEquals("indicators", reply.goTab)
        assertTrue(reply.text.contains("عيار"))
    }

    @Test
    fun newsIntentListsHeadlines() {
        val reply = LocalBrain.reply("آخر الأخبار", state)
        assertEquals("intel", reply.goTab)
        assertTrue(reply.text.contains("ملجأ"))
    }

    @Test
    fun unknownRequestGetsHelpNotSilence() {
        val reply = LocalBrain.reply("اعمل لي قهوة", state)
        assertNull(reply.goTab)
        assertTrue(reply.text.isNotBlank())
    }

    @Test
    fun emptyInputIsHandled() {
        assertTrue(LocalBrain.reply("   ", state).text.isNotBlank())
    }
}
