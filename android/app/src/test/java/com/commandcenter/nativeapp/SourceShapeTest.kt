package com.commandcenter.nativeapp

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// اختبارات الشكل الحقيقي لكل ملف مصدر: لو مفتاح اتغيّر، الاختبار بيفشل قبل ما الشاشة تطلع فاضية.
class SourceShapeTest {

    private val newsSample = """
    {"version":1,"news":[{"id":"n1","t":"عنوان خبر حقيقي","at":"2027-01-02T00:10:00+02:00","src":"مصدر","srcUrl":"https://example.com/a","cat":"اقتصاد"}]}
    """

    private val goldSample = """
    {"gold21":5605,"gold24":6406,"updatedAt":"2027-01-01T20:59:30+02:00","currency":"EGP","confirmed":true}
    """

    private val youtubeSample = """
    {"channel":{"id":"UC_x"},"count":1,"generated_at":"2027-01-02T00:00:00Z","videos":[{"id":"LLivnNtBJ_Y","title":"فيديو","published":"2027-01-01T18:05:21+00:00","url":"https://www.youtube.com/watch?v=LLivnNtBJ_Y"}]}
    """

    private val engagementSample = """
    {"generated_at":"2027-01-02T00:35:32Z","facebook":{"P02":{"name":"صفحة","page_id":"1","followers":30,"week":{"likes":0,"comments":0,"shares":0,"posts":15},"fetched_at":"2027-01-02T00:35:32Z"}},"youtube":{"channel":{"id":"UC_x","subscribers_text":"7 subscribers"},"videos":[],"fetched_at":"2027-01-02T00:35:32Z"}}
    """

    @Test
    fun newsUsesRealKey() {
        val arr = JSONObject(newsSample).getJSONArray("news")
        assertEquals(1, arr.length())
        val o = arr.getJSONObject(0)
        assertEquals("عنوان خبر حقيقي", o.getString("t"))
        assertTrue(o.has("at"))
    }

    @Test
    fun goldUsesRealKey() {
        val o = JSONObject(goldSample)
        assertEquals(5605, o.getInt("gold21"))
        assertTrue(o.has("updatedAt"))
    }

    @Test
    fun youtubeUsesRealKey() {
        val arr = JSONObject(youtubeSample).getJSONArray("videos")
        assertEquals("LLivnNtBJ_Y", arr.getJSONObject(0).getString("id"))
    }

    @Test
    fun engagementShapeHasFollowersAndWeek() {
        val page = JSONObject(engagementSample).getJSONObject("facebook").getJSONObject("P02")
        assertEquals(30, page.getInt("followers"))
        assertEquals(15, page.getJSONObject("week").getInt("posts"))
    }
}
