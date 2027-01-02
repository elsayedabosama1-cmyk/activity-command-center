package com.commandcenter.nativeapp.feature.extra

import android.content.Context
import com.commandcenter.nativeapp.data.Cache
import com.commandcenter.nativeapp.data.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// وحدتين كمان من نسخة الويب: الفيديوهات (youtube.json) والمستودعات (github.json).
// نفس الملفين اللي الويب بيقراهم، من نفس المستودع.

const val YT_URL = "https://raw.githubusercontent.com/elsayedabosama2/activity-command-center/main/data/youtube.json"
const val GH_URL = "https://raw.githubusercontent.com/elsayedabosama2/activity-command-center/main/data/github.json"

private const val C_YT = "extra_yt"
private const val C_GH = "extra_gh"

data class VideoRow(
    val id: String,
    val title: String,
    val publishedAt: Long,
    val url: String,
)

data class RepoRow(
    val fullName: String,
    val url: String,
    val pushedAt: Long,
    val commitMessage: String,
    val commitAuthor: String,
    val commitAt: Long,
    val isPrivate: Boolean,
)

data class ExtrasState(
    val loading: Boolean = true,
    val videos: List<VideoRow> = emptyList(),
    val repos: List<RepoRow> = emptyList(),
    val errors: List<String> = emptyList(),
    val fetchedAt: Long = 0L,
    val fromCache: Boolean = false,
)

fun parseIsoUtc(iso: String): Long? {
    if (iso.isBlank()) return null
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
    for (p in patterns) {
        val f = SimpleDateFormat(p, Locale.US)
        if (p.endsWith("'Z'")) f.timeZone = TimeZone.getTimeZone("UTC")
        try {
            val d = f.parse(iso) ?: continue
            return d.time
        } catch (_: Exception) {
            // النمط اللي بعده
        }
    }
    return null
}

fun parseVideos(raw: String): List<VideoRow> {
    val root = JSONObject(raw)
    val arr = root.optJSONArray("videos") ?: return emptyList()
    val out = ArrayList<VideoRow>(arr.length())
    for (i in 0 until arr.length()) {
        val v = arr.optJSONObject(i) ?: continue
        val title = v.optString("title").trim()
        if (title.isEmpty()) continue
        out += VideoRow(
            id = v.optString("id").ifBlank { "v" + i },
            title = title,
            publishedAt = parseIsoUtc(v.optString("published")) ?: 0L,
            url = v.optString("url"),
        )
    }
    return out.sortedByDescending { it.publishedAt }
}

fun parseRepos(raw: String): List<RepoRow> {
    val root = JSONObject(raw)
    val repos = root.optJSONObject("repos") ?: return emptyList()
    val out = ArrayList<RepoRow>()
    val keys = repos.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        val r = repos.optJSONObject(key) ?: continue
        val commit = r.optJSONObject("last_commit") ?: JSONObject()
        out += RepoRow(
            fullName = r.optString("full_name").ifBlank { key },
            url = r.optString("url"),
            pushedAt = parseIsoUtc(r.optString("pushed_at")) ?: 0L,
            commitMessage = commit.optString("message").trim(),
            commitAuthor = commit.optString("author"),
            commitAt = parseIsoUtc(commit.optString("date")) ?: 0L,
            isPrivate = r.optBoolean("private", false),
        )
    }
    return out.sortedByDescending { it.pushedAt }
}

object ExtrasFeed {

    suspend fun load(ctx: Context): ExtrasState {
        val errors = ArrayList<String>()

        val videos = withContext(Dispatchers.IO) {
            runCatching { Net.get(YT_URL) }
                .onFailure { errors += "يوتيوب: " + (it.message ?: "تعذر الجلب") }
                .getOrNull()
                ?.let { raw ->
                    Cache.put(ctx, C_YT, raw)
                    runCatching { parseVideos(raw) }.getOrNull()
                }
        } ?: Cache.body(ctx, C_YT)?.let { runCatching { parseVideos(it) }.getOrNull() } ?: emptyList()

        val repos = withContext(Dispatchers.IO) {
            runCatching { Net.get(GH_URL) }
                .onFailure { errors += "GitHub: " + (it.message ?: "تعذر الجلب") }
                .getOrNull()
                ?.let { raw ->
                    Cache.put(ctx, C_GH, raw)
                    runCatching { parseRepos(raw) }.getOrNull()
                }
        } ?: Cache.body(ctx, C_GH)?.let { runCatching { parseRepos(it) }.getOrNull() } ?: emptyList()

        val at = listOfNotNull(Cache.at(ctx, C_YT), Cache.at(ctx, C_GH)).maxOrNull() ?: 0L
        return ExtrasState(
            loading = false,
            videos = videos,
            repos = repos,
            errors = errors,
            fetchedAt = at,
            fromCache = errors.isNotEmpty(),
        )
    }
}
