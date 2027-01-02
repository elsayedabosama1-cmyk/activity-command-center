package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.assistant.AssistantApi
import com.commandcenter.nativeapp.feature.assistant.AssistantException
import com.commandcenter.nativeapp.feature.assistant.AssistantFailure
import com.commandcenter.nativeapp.feature.assistant.AssistantRequest
import com.commandcenter.nativeapp.feature.assistant.AssistantResponse
import com.commandcenter.nativeapp.feature.assistant.AssistantStore
import com.commandcenter.nativeapp.feature.assistant.AssistantTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// المساعد: بنحاكي ردود الخادم من غير شبكة — 503 (حصة D1) و200 (شغال).
// ده بيثبت إن سبب «المساعد مش متصل» هو الخادم مش الشاشة، وإن الشاشة بتشتغل لما يرد.
class AssistantApiTest {

    private class MemoryStore : AssistantStore {
        private val map = HashMap<String, String>()
        override fun get(key: String): String? = map[key]
        override fun put(key: String, value: String) {
            map[key] = value
        }
    }

    private class FakeTransport(private val handler: (AssistantRequest) -> AssistantResponse) : AssistantTransport {
        val calls = mutableListOf<String>()
        override fun call(request: AssistantRequest): AssistantResponse {
            calls += request.method + " " + request.path
            return handler(request)
        }
    }

    private val tasksBody = """{"tasks":[{"id":"t1","title":"اتصل بالمحاسب","due_at":1798900000000,"status":"open"},{"id":"t2","title":"خلّص التقرير","status":"done"}]}"""
    private val remindersBody = """{"reminders":[{"id":"r1","message":"تذكير مكالمة","fire_at":1798900000000}]}"""
    private val recordingsBody = """{"recordings":[{"id":"rec1","name":"تسجيل ١","createdAt":1798900000000,"durationMs":42000,"hasTranscript":true}]}"""

    @Test
    fun quota503GivesTheClearArabicReason() {
        val api = AssistantApi(
            store = MemoryStore(),
            transport = FakeTransport { AssistantResponse(503, """{"error":"d1_read_limit","message":"D1 read limit reached"}""") },
            forcedInstallId = "cc-test",
            deviceSeed = "test",
        )
        try {
            api.load()
            fail("لازم يرمي استثناء على 503")
        } catch (e: AssistantException) {
            assertEquals(503, e.code)
            assertEquals("هنرجع نتصل لوحدنا، جرّب تاني بعد شوية.", e.message)
            assertEquals(AssistantFailure.TITLE_QUOTA, AssistantFailure.title(e.code, e.body))
            assertTrue(AssistantFailure.detail(e.code, e.body).contains("d1_read_limit"))
        }
    }

    @Test
    fun theReal500InternalErrorIsReportedAsBusyNotOffline() {
        // ده الرد الحقيقي المرصود من الخادم النهاردة: 500 internal_error مش 503
        val api = AssistantApi(
            store = MemoryStore(),
            transport = FakeTransport { AssistantResponse(500, """{"error":"internal_error","message":"تعذر إكمال الطلب."}""") },
            forcedInstallId = "cc-test",
            deviceSeed = "test",
        )
        try {
            api.load()
            fail("لازم يرمي استثناء على 500")
        } catch (e: AssistantException) {
            assertEquals(500, e.code)
            assertEquals(AssistantFailure.TITLE_QUOTA, AssistantFailure.title(e.code, e.body))
            assertEquals("هنرجع نتصل لوحدنا، جرّب تاني بعد شوية.", e.message)
            val detail = AssistantFailure.detail(e.code, e.body)
            assertTrue(detail.contains("HTTP 500"))
            assertTrue(detail.contains("تعذر إكمال الطلب"))
        }
    }

    @Test
    fun whenTheApiAnswersTheScreenGetsRealData() {
        val store = MemoryStore()
        val transport = FakeTransport { req ->
            when {
                req.path == "/api/auth/auto" -> AssistantResponse(200, """{"token":"tok-1"}""")
                req.path == "/api/tasks" -> AssistantResponse(200, tasksBody)
                req.path.startsWith("/api/reminders") -> AssistantResponse(200, remindersBody)
                req.path.startsWith("/api/recordings") -> AssistantResponse(200, recordingsBody)
                else -> AssistantResponse(404, "{}")
            }
        }
        val api = AssistantApi(store, transport, "cc-test", "test")
        val data = api.load()
        assertEquals(2, data.tasks.size)
        assertEquals(1, data.openTasks.size)
        assertEquals("اتصل بالمحاسب", data.openTasks.first().title)
        assertEquals(1, data.reminders.size)
        assertEquals("تذكير مكالمة", data.reminders.first().message)
        assertEquals(1, data.recordings.size)
        assertTrue(data.recordings.first().hasTranscript)
        assertEquals("tok-1", store.get("token"))
        // التسجيل مرة واحدة بس، وبعده التوكن بيتستخدم
        assertEquals(1, transport.calls.count { it == "POST /api/auth/auto" })
    }

    @Test
    fun expiredSessionEnrollsAgainThenLoads() {
        var authCalls = 0
        val transport = FakeTransport { req ->
            when {
                req.path == "/api/auth/auto" -> {
                    authCalls += 1
                    AssistantResponse(200, """{"token":"tok-$authCalls"}""")
                }
                req.path == "/api/tasks" && authCalls == 1 -> AssistantResponse(401, """{"message":"unauthorized"}""")
                req.path == "/api/tasks" -> AssistantResponse(200, tasksBody)
                req.path.startsWith("/api/reminders") -> AssistantResponse(200, remindersBody)
                req.path.startsWith("/api/recordings") -> AssistantResponse(200, recordingsBody)
                else -> AssistantResponse(404, "{}")
            }
        }
        val api = AssistantApi(MemoryStore(), transport, "cc-test", "test")
        val data = api.load()
        assertEquals(2, authCalls)
        assertEquals(2, data.tasks.size)
    }

    @Test
    fun offlineIsReportedAsOfflineNotQuota() {
        val api = AssistantApi(
            store = MemoryStore(),
            transport = FakeTransport { throw java.io.IOException("timeout") },
            forcedInstallId = "cc-test",
            deviceSeed = "test",
        )
        try {
            api.load()
            fail("لازم يرمي استثناء")
        } catch (e: Exception) {
            val (title, _) = AssistantFailure.describe(e)
            assertEquals(AssistantFailure.TITLE_OFFLINE, title)
        }
    }
}
