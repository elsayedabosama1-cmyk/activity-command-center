package com.commandcenter.nativeapp.feature.home

import com.commandcenter.nativeapp.ui.arGroup
import org.json.JSONObject

// قراءة ملفات المصادر الحية وتحويلها لسطر واحد في «الآن» لكل مصدر.
// لو الملف مش فيه بيانات مفيدة بنرجع null، والسطر ما بيتعرضش — مفيش سطر بيتقالد.
internal object HomeRows {

    private const val NEWS_SITE = "https://elsayedabosama3.github.io/mirsad-news/"

    fun news(body: String, fetchedAt: Long?): NowRow? {
        val first = JSONObject(body).optJSONArray("news")?.optJSONObject(0) ?: return null
        val title = first.optString("t").trim()
        if (title.isEmpty()) return null
        return NowRow(
            key = "news",
            label = "آخر خبر على مِرصد",
            text = title,
            source = "أخبار مِرصد",
            atMillis = first.optLong("at", 0L).takeIf { it > 0L },
            fetchedMillis = fetchedAt,
            url = first.optString("srcUrl").ifBlank { NEWS_SITE },
        )
    }

    fun gold(body: String, fetchedAt: Long?): NowRow? {
        val o = JSONObject(body)
        val g21 = o.optLong("gold21", 0L)
        if (g21 <= 0L) return null
        return NowRow(
            key = "gold",
            label = "آخر سعر ذهب",
            text = "عيار ٢١: " + arGroup(g21) + " ج.م",
            source = "أسعار الذهب",
            atMillis = HomeTime.parseIso(o.optString("updatedAt")) ?: fetchedAt,
            fetchedMillis = HomeTime.parseIso(o.optString("checkedAt")) ?: fetchedAt,
            url = NEWS_SITE,
        )
    }

    fun video(body: String, fetchedAt: Long?): NowRow? {
        val v = JSONObject(body).optJSONArray("videos")?.optJSONObject(0) ?: return null
        val title = v.optString("title").trim()
        if (title.isEmpty()) return null
        return NowRow(
            key = "yt",
            label = "آخر فيديو على يوتيوب",
            text = title,
            source = "يوتيوب — مرصد",
            atMillis = HomeTime.parseIso(v.optString("published")),
            fetchedMillis = fetchedAt,
            url = v.optString("url").takeIf { it.isNotBlank() },
        )
    }

    fun post(body: String, fetchedAt: Long?): NowRow? {
        val pages = JSONObject(body).optJSONObject("pages") ?: return null
        var best: JSONObject? = null
        var bestAt = 0L
        var bestName = ""
        val keys = pages.keys()
        while (keys.hasNext()) {
            val page = pages.optJSONObject(keys.next()) ?: continue
            val at = HomeTime.parseIso(page.optString("post_at")) ?: continue
            if (at > bestAt) {
                bestAt = at
                best = page
                bestName = page.optString("name").trim()
            }
        }
        val post = best ?: return null
        val text = post.optString("text").trim()
        if (text.isEmpty()) return null
        return NowRow(
            key = "fb",
            label = "آخر بوست على فيسبوك",
            text = text,
            source = if (bestName.isEmpty()) "فيسبوك" else "فيسبوك — " + bestName,
            atMillis = bestAt,
            fetchedMillis = HomeTime.parseIso(post.optString("fetched_at")) ?: fetchedAt,
            url = post.optString("url").takeIf { it.isNotBlank() },
        )
    }

    fun github(body: String, fetchedAt: Long?): NowRow? {
        val repos = JSONObject(body).optJSONObject("repos") ?: return null
        var bestName = ""
        var bestAt = 0L
        var bestUrl: String? = null
        var bestMsg = ""
        val keys = repos.keys()
        while (keys.hasNext()) {
            val repo = repos.optJSONObject(keys.next()) ?: continue
            val at = HomeTime.parseIso(repo.optString("pushed_at")) ?: continue
            if (at > bestAt) {
                bestAt = at
                bestName = repo.optString("full_name").trim()
                bestUrl = repo.optString("url").takeIf { it.isNotBlank() }
                bestMsg = repo.optJSONObject("last_commit")?.optString("message") ?: ""
            }
        }
        if (bestName.isEmpty()) return null
        val firstLine = bestMsg.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return NowRow(
            key = "gh",
            label = "آخر تحديث على GitHub",
            text = if (firstLine.isEmpty()) bestName else bestName + " — " + firstLine,
            source = "GitHub",
            atMillis = bestAt,
            fetchedMillis = fetchedAt,
            url = bestUrl ?: "https://github.com/elsayedabosama1-cmyk",
        )
    }
}
