package com.commandcenter.nativeapp.feature.assistant

import android.app.Activity
import android.content.Context
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

// نفس خادم المساعد الصوتي بالحرف: مفيش Worker تاني ولا D1 تانية.
const val ASSISTANT_BASE = "https://personal-assistant.elsayedabosama1.workers.dev"

class AssistantException(val code: Int, message: String) : Exception(message)

/**
 * عميل الـAPI بتاع المساعد. المسارات والتسجيل التلقائي زي تطبيق personal-assistant،
 * فالتاب ده بيقرا ويكتب في نفس قاعدة البيانات اللي التطبيق القديم بيكتب فيها.
 */
class AssistantApi(private val ctx: Context) {

    private fun prefs() =
        ctx.applicationContext.getSharedPreferences("cc_assistant", Context.MODE_PRIVATE)

    private var token: String?
        get() = prefs().getString("token", null)
        set(value) {
            prefs().edit().putString("token", value).apply()
        }

    fun deviceLabel(): String = prefs().getString("device_label", null) ?: "مركز القيادة"

    /**
     * معرّف تركيب ثابت: نفس الجهاز بيرجّع نفس المعرّف، فالتسجيل التلقائي مش بيتكرر
     * ومش بياكل مكان جديد في سقف الأجهزة. اللقطات الآلية بتفرض معرّف واحد بـintent
     * (extra اسمه assist_id) عشان كل تشغيلات الإيموليتور تبقى جهاز واحد.
     */
    fun installId(): String {
        val forced = (ctx as? Activity)?.intent?.getStringExtra("assist_id")
        if (!forced.isNullOrBlank()) return forced.take(64)
        val stored = prefs().getString("install_id", null)
        if (!stored.isNullOrBlank()) return stored
        val androidId = runCatching {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val seed = androidId.ifBlank { "command-center" } + "|command-center"
        val hash = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        val id = "cc-" + hash.joinToString("") { b -> "%02x".format(b) }.take(24)
        prefs().edit().putString("install_id", id).apply()
        return id
    }

    private fun enroll(): String {
        val payload = JSONObject()
            .put("deviceId", installId())
            .put("label", deviceLabel())
            .toString()
        val body = raw("/api/auth/auto", "POST", payload, "application/json", null, withAuth = false)
        val fresh = runCatching { JSONObject(body).optString("token") }.getOrDefault("")
        if (fresh.isBlank()) throw AssistantException(0, "التسجيل رجع من غير توكن.")
        token = fresh
        return fresh
    }

    private fun raw(
        path: String,
        method: String,
        body: String?,
        contentType: String?,
        file: File?,
        withAuth: Boolean = true,
    ): String {
        val conn = (URL(ASSISTANT_BASE + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 120000
            requestMethod = method
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "command-center-native")
            if (withAuth) token?.let { setRequestProperty("Authorization", "Bearer " + it) }
        }
        try {
            if (body != null || file != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType ?: "application/json")
                conn.outputStream.use { out ->
                    if (file != null) {
                        file.inputStream().use { input -> input.copyTo(out) }
                    } else {
                        out.write(body.orEmpty().toByteArray())
                    }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code == 401) {
                token = null
                throw AssistantException(401, "الجلسة انتهت، بيتم التسجيل من جديد.")
            }
            if (code !in 200..299) {
                val message = runCatching { JSONObject(text).optString("message") }.getOrDefault("")
                throw AssistantException(
                    code,
                    message.ifBlank { "تعذر الاتصال بالمساعد (HTTP " + code + ")." },
                )
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    // أي 401 بيعمل تسجيل تلقائي جديد ويعيد المحاولة مرة واحدة، زي التطبيق القديم.
    private fun <T> authed(block: () -> T): T {
        if (token == null) enroll()
        return try {
            block()
        } catch (e: AssistantException) {
            if (e.code != 401) throw e
            enroll()
            block()
        }
    }

    fun load(): AssistData = authed {
        val tasks = parseTasks(raw("/api/tasks", "GET", null, null, null))
        val reminders = parseReminders(raw("/api/reminders?status=pending", "GET", null, null, null))
        val recordings = parseRecordings(raw("/api/recordings?limit=12", "GET", null, null, null))
        AssistData(tasks, reminders, recordings)
    }

    fun completeTask(id: String) {
        authed {
            raw(
                "/api/tasks/" + id,
                "PATCH",
                JSONObject().put("status", "done").toString(),
                "application/json",
                null,
            )
        }
    }

    fun dismissReminder(id: String) {
        authed { raw("/api/reminders/" + id + "/dismiss", "POST", "{}", "application/json", null) }
    }

    /** بيسجّل التسجيل على الخادم ويرجّع معرّفه. */
    fun upload(file: File, durationMs: Long, name: String): String = authed {
        val payload = JSONObject()
            .put("name", name)
            .put("durationMs", durationMs)
            .put("sizeBytes", file.length())
            .put("mimeType", "audio/mp4")
            .toString()
        val created = raw("/api/recordings", "POST", payload, "application/json", null)
        val id = runCatching {
            JSONObject(created).optJSONObject("recording")?.optString("id")
        }.getOrNull().orEmpty()
        if (id.isBlank()) throw AssistantException(0, "الخادم مرجّعش معرّف التسجيل.")
        id
    }

    fun transcribe(id: String, file: File): String = authed {
        val body = raw("/api/recordings/" + id + "/transcribe", "POST", null, "audio/mp4", file)
        runCatching {
            JSONObject(body).optJSONObject("transcript")?.optString("text")
        }.getOrNull().orEmpty()
    }

    fun extract(id: String): List<AssistCandidate> = authed {
        parseCandidates(raw("/api/recordings/" + id + "/extract", "POST", "{}", "application/json", null))
    }

    fun approve(candidateId: String) {
        authed {
            raw(
                "/api/extractions/" + candidateId + "/approve",
                "POST",
                JSONObject().put("confirm", true).toString(),
                "application/json",
                null,
            )
        }
    }
}
