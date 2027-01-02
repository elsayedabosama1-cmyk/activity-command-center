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

class AssistantException(val code: Int, message: String, val body: String = "") : Exception(message)

// ---------- طبقة النقل: مفصولة عن المنطق عشان الاختبار يحاكي 503 و200 من غير شبكة ----------

class AssistantRequest(
    val path: String,
    val method: String,
    val body: String?,
    val contentType: String?,
    val file: File?,
    val token: String?,
)

class AssistantResponse(val code: Int, val body: String)

fun interface AssistantTransport {
    fun call(request: AssistantRequest): AssistantResponse
}

class HttpTransport : AssistantTransport {
    override fun call(request: AssistantRequest): AssistantResponse {
        val conn = (URL(ASSISTANT_BASE + request.path).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 120000
            requestMethod = request.method
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "command-center-native")
            request.token?.let { setRequestProperty("Authorization", "Bearer " + it) }
        }
        try {
            if (request.body != null || request.file != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", request.contentType ?: "application/json")
                conn.outputStream.use { out ->
                    if (request.file != null) {
                        request.file.inputStream().use { input -> input.copyTo(out) }
                    } else {
                        out.write(request.body.orEmpty().toByteArray())
                    }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return AssistantResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }
}

// ---------- تخزين محلي (توكن + معرّف التركيب) ----------

interface AssistantStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
}

class PrefsAssistantStore(private val ctx: Context) : AssistantStore {

    private fun prefs() = ctx.applicationContext.getSharedPreferences("cc_assistant", Context.MODE_PRIVATE)

    override fun get(key: String): String? = prefs().getString(key, null)

    override fun put(key: String, value: String) {
        prefs().edit().putString(key, value).apply()
    }

    // معرّف تركيب ثابت مبني على ANDROID_ID: نفس الجهاز بيرجّع نفس المعرّف.
    fun deviceSeed(): String = runCatching {
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
    }.getOrNull().orEmpty().ifBlank { "command-center" }
}

/**
 * عميل الـAPI بتاع المساعد. المسارات والتسجيل التلقائي زي تطبيق personal-assistant،
 * فالتاب ده بيقرا ويكتب في نفس قاعدة البيانات اللي التطبيق القديم بيكتب فيها.
 */
class AssistantApi(
    private val store: AssistantStore,
    private val transport: AssistantTransport = HttpTransport(),
    private val forcedInstallId: String? = null,
    private val deviceSeed: String = "command-center",
) {

    companion object {
        // المُنشئ الحقيقي للتطبيق: بيقرا معرّف التركيب من الجهاز نفسه.
        fun forContext(ctx: Context): AssistantApi {
            val store = PrefsAssistantStore(ctx)
            return AssistantApi(
                store = store,
                transport = HttpTransport(),
                forcedInstallId = (ctx as? Activity)?.intent?.getStringExtra("assist_id"),
                deviceSeed = store.deviceSeed(),
            )
        }
    }

    private var token: String?
        get() = store.get("token")
        set(value) {
            if (value == null) store.put("token", "") else store.put("token", value)
        }

    fun deviceLabel(): String = store.get("device_label") ?: "مركز القيادة"

    /**
     * معرّف تركيب ثابت: نفس الجهاز بيرجّع نفس المعرّف، فالتسجيل التلقائي مش بيتكرر
     * ومش بياكل مكان جديد في سقف الأجهزة. اللقطات الآلية بتفرض معرّف واحد بـintent
     * (extra اسمه assist_id) عشان كل تشغيلات الإيموليتور تبقى جهاز واحد.
     */
    fun installId(): String {
        if (!forcedInstallId.isNullOrBlank()) return forcedInstallId.take(64)
        val stored = store.get("install_id")
        if (!stored.isNullOrBlank()) return stored
        val seed = deviceSeed + "|command-center"
        val hash = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        val id = "cc-" + hash.joinToString("") { b -> "%02x".format(b) }.take(24)
        store.put("install_id", id)
        return id
    }

    private fun enroll(): String {
        val payload = JSONObject()
            .put("deviceId", installId())
            .put("label", deviceLabel())
            .toString()
        val body = raw("/api/auth/auto", "POST", payload, "application/json", null, withAuth = false)
        val fresh = runCatching { JSONObject(body).optString("token") }.getOrDefault("")
        if (fresh.isBlank()) throw AssistantException(0, "التسجيل رجع من غير توكن.", body)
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
        val res = transport.call(
            AssistantRequest(
                path = path,
                method = method,
                body = body,
                contentType = contentType,
                file = file,
                token = if (withAuth) store.get("token")?.takeIf { it.isNotBlank() } else null,
            )
        )
        if (res.code == 401) {
            token = null
            throw AssistantException(401, AssistantFailure.message(401, res.body), res.body)
        }
        if (res.code !in 200..299) {
            throw AssistantException(res.code, AssistantFailure.message(res.code, res.body), res.body)
        }
        return res.body
    }

    // أي 401 بيعمل تسجيل تلقائي جديد ويعيد المحاولة مرة واحدة، زي التطبيق القديم.
    private fun <T> authed(block: () -> T): T {
        if (store.get("token").isNullOrBlank()) enroll()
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
        if (id.isBlank()) throw AssistantException(0, "الخادم مرجّعش معرّف التسجيل.", created)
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
