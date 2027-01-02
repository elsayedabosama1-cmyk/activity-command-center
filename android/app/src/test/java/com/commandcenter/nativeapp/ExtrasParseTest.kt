package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.extra.parseRepos
import com.commandcenter.nativeapp.feature.extra.parseVideos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// عقود ملفات الفيديوهات والمستودعات زي ما هي منشورة في data/.
class ExtrasParseTest {

    private val ytRaw = """
    {"channel":{"id":"UC_x"},"count":2,"generated_at":"2027-01-02T00:00:00Z","videos":[
      {"id":"a","title":"فيديو أقدم","published":"2026-12-30T10:00:00+00:00","url":"https://www.youtube.com/watch?v=a"},
      {"id":"b","title":"فيديو أحدث","published":"2027-01-01T18:05:21+00:00","url":"https://www.youtube.com/watch?v=b"}
    ]}
    """

    private val ghRaw = """
    {"generated_at":"2027-01-02T06:54:34Z","authenticated":false,
     "repos":{
       "elsayedabosama2/activity-command-center":{"full_name":"elsayedabosama2/activity-command-center","url":"https://github.com/elsayedabosama2/activity-command-center","pushed_at":"2027-01-02T12:51:00Z","private":false,"last_commit":{"message":"feat(native): شاشات","author":"command-center-agent","date":"2027-01-02T12:51:00Z","sha":"abc1234","url":"https://github.com/x/commit/abc1234"}},
       "elsayedabosama3/mirsad-news":{"full_name":"elsayedabosama3/mirsad-news","url":"https://github.com/elsayedabosama3/mirsad-news","pushed_at":"2027-01-01T00:00:00Z","private":false,"last_commit":{"message":"نشر","author":"bot","date":"2027-01-01T00:00:00Z","sha":"def5678","url":"https://github.com/y"}}
     }}
    """

    @Test
    fun videosAreSortedNewestFirst() {
        val rows = parseVideos(ytRaw)
        assertEquals(2, rows.size)
        assertEquals("فيديو أحدث", rows.first().title)
        assertTrue(rows.first().publishedAt > rows.last().publishedAt)
    }

    @Test
    fun videosWithoutTitleAreDropped() {
        assertTrue(parseVideos("""{"videos":[{"id":"x","title":"  "}]}""").isEmpty())
    }

    @Test
    fun reposCarryLastCommit() {
        val rows = parseRepos(ghRaw)
        assertEquals(2, rows.size)
        val first = rows.first()
        assertEquals("elsayedabosama2/activity-command-center", first.fullName)
        assertEquals("command-center-agent", first.commitAuthor)
        assertTrue(first.commitMessage.contains("شاشات"))
        assertEquals("elsayedabosama3/mirsad-news", rows.last().fullName)
    }

    @Test
    fun reposWithoutMapIsEmpty() {
        assertTrue(parseRepos("""{"generated_at":"x"}""").isEmpty())
    }
}
