package com.commandcenter.nativeapp.feature.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// تحديث جوه التطبيق: بيقرا آخر إصدار منشور على GitHub Releases، يقارن versionCode،
// ولو فيه أحدث بينزّل الـAPK بنفسه ويفتح شاشة التثبيت. مفيش أي رقم مكتوب بالإيد هنا:
// كل حاجة من رد GitHub الحقيقي.

const val UPDATE_REPO = "elsayedabosama2/activity-command-center"
const val RELEASES_API = "https://api.github.com/repos/" + UPDATE_REPO + "/releases?per_page=10"

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val apkName: String,
    val notes: String,
)

// ---------- قراءة رد GitHub (دوال خالصة، بتتختبر من غير شبكة) ----------

fun versionCodeOf(tag: String, body: String): Int {
    val fromTag = Regex("vc(\\d+)", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (fromTag != null) return fromTag
    val fromBody = Regex("versionCode[^0-9]{0,12}(\\d+)", RegexOption.IGNORE_CASE).find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
    return fromBody ?: 0
}

fun versionNameOf(tag: String, body: String): String {
    val clean = tag.removePrefix("command-center-").trim()
    if (clean.isNotEmpty()) return clean
    return Regex("([0-9]+\\.[0-9]+\\.[0-9]+)").find(body)?.groupValues?.getOrNull(1).orEmpty()
}

// أحدث إصدار منشور فيه ملف APK، وبس لو الـversionCode بتاعه أكبر من اللي على الجهاز.
fun parseLatestRelease(json: String, currentCode: Int): UpdateInfo? {
    val arr = runCatching { JSONArray(json) }.getOrNull() ?: return null
    var best: UpdateInfo? = null
    for (i in 0 until arr.length()) {
        val rel = arr.optJSONObject(i) ?: continue
        if (rel.optBoolean("draft", false)) continue
        if (rel.optString("published_at").isBlank()) continue
        val tag = rel.optString("tag_name")
        val body = rel.optString("body")
        val assets = rel.optJSONArray("assets") ?: continue
        var apkName = ""
        var apkUrl = ""
        for (j in 0 until assets.length()) {
            val a = assets.optJSONObject(j) ?: continue
            val name = a.optString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                apkName = name
                apkUrl = a.optString("browser_download_url")
                break
            }
        }
        if (apkUrl.isBlank()) continue
        // رقم البناء من التاج أو نص الإصدار، ولو مش موجودين من اسم ملف الـAPK
        var code = versionCodeOf(tag, body)
        if (code == 0) code = versionCodeOf(apkName, "")
        if (code <= currentCode) continue
        val info = UpdateInfo(
            versionCode = code,
            versionName = versionNameOf(tag, body),
            apkUrl = apkUrl,
            apkName = apkName,
            notes = body,
        )
        if (best == null || info.versionCode > best!!.versionCode) best = info
    }
    return best
}

// ---------- الفحص والتخزين ----------

object UpdateChecker {

    private const val PREFS = "cc_update"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_SKIPPED = "skipped_code"
    private const val SIX_HOURS = 6L * 60L * 60L * 1000L

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun currentVersionCode(ctx: Context): Int = runCatching {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
    }.getOrDefault(0)

    fun currentVersionName(ctx: Context): String = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    }.getOrDefault("")

    // فحص تلقائي مرة كل ٦ ساعات كفاية.
    fun shouldCheckNow(ctx: Context): Boolean {
        val last = prefs(ctx).getLong(KEY_LAST_CHECK, 0L)
        return System.currentTimeMillis() - last >= SIX_HOURS
    }

    fun markChecked(ctx: Context) {
        prefs(ctx).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    // لو المستخدم قال «مش دلوقتي» على إصدار معيّن، مش بنزعجه بيه تاني.
    fun isSkipped(ctx: Context, code: Int): Boolean = prefs(ctx).getInt(KEY_SKIPPED, 0) == code

    fun skip(ctx: Context, code: Int) {
        prefs(ctx).edit().putInt(KEY_SKIPPED, code).apply()
    }

    fun clearSkip(ctx: Context) {
        prefs(ctx).edit().remove(KEY_SKIPPED).apply()
    }

    // بيرجّع null في أي حالة مشكلة (نت أو GitHub) — الشاشة بتسكت ومبتزعجش.
    suspend fun check(ctx: Context, force: Boolean = false, pretendCurrent: Int? = null): UpdateInfo? {
        if (!force && !shouldCheckNow(ctx)) return null
        // الشبكة على IO دايمًا، حتى لو النداء جاي من LaunchedEffect على المين ثريد
        val body = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { httpGet(RELEASES_API) }.getOrNull()
        } ?: return null
        markChecked(ctx)
        val current = pretendCurrent ?: currentVersionCode(ctx)
        return runCatching { parseLatestRelease(body, current) }.getOrNull()
    }

    fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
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
}

// ---------- التنزيل والتثبيت ----------

object UpdateInstaller {

    private fun dir(ctx: Context): File =
        File(ctx.getExternalFilesDir(null), "updates").apply { if (!exists()) mkdirs() }

    fun download(ctx: Context, info: UpdateInfo): Long {
        val target = File(dir(ctx), info.apkName)
        if (target.exists()) target.delete()
        val request = DownloadManager.Request(Uri.parse(info.apkUrl))
            .setTitle("تحديث مركز القيادة " + info.versionName)
            .setDescription("بننزّل النسخة الجديدة")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(ctx, null, "updates/" + info.apkName)
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return dm.enqueue(request)
    }

    // حالة التنزيل: (خلص؟, الملف)
    fun status(ctx: Context, id: Long, info: UpdateInfo): Pair<Boolean, File?> {
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val q = DownloadManager.Query().setFilterById(id)
        dm.query(q)?.use { c ->
            if (c.moveToFirst()) {
                val state = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                if (state == DownloadManager.STATUS_SUCCESSFUL) {
                    val file = File(dir(ctx), info.apkName)
                    if (file.exists()) return true to file
                }
                if (state == DownloadManager.STATUS_FAILED) return false to null
            }
        }
        return false to null
    }

    fun fileFor(ctx: Context, info: UpdateInfo): File? =
        File(dir(ctx), info.apkName).takeIf { it.exists() }

    fun canInstall(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 26) ctx.packageManager.canRequestPackageInstalls() else true

    fun openInstallPermission(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching {
            ctx.startActivity(
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun install(ctx: Context, info: UpdateInfo): Boolean {
        val file = fileFor(ctx, info) ?: return false
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { ctx.startActivity(intent); true }.getOrDefault(false)
    }
}
