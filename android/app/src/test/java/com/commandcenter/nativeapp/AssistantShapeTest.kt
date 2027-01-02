package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.assistant.parseCandidates
import com.commandcenter.nativeapp.feature.assistant.parseRecordings
import com.commandcenter.nativeapp.feature.assistant.parseReminders
import com.commandcenter.nativeapp.feature.assistant.parseTasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// الشكل الحقيقي لردود Worker المساعد: لو مفتاح اتغيّر في الخادم، الاختبار بيفشل
// قبل ما التاب يطلع فاضي على التليفون.
class AssistantShapeTest {

    private val tasksSample = """
    {"tasks":[{"id":"task_01","title":"اتصل بالمكتب","notes":null,"due_at":1798900000000,"priority":null,"status":"open","source_recording_id":"rec_01","created_at":1798800000000,"updated_at":1798800000000,"completed_at":null}]}
    """

    private val remindersSample = """
    {"reminders":[{"id":"rem_01","task_id":"task_01","message":"افتكر المكالمة","fire_at":1798900000000,"status":"pending"}]}
    """

    private val recordingsSample = """
    {"recordings":[{"id":"rec_01","name":"تسجيل ٢ يناير","createdAt":1798800000000,"durationMs":61000,"mimeType":"audio/mp4","sizeBytes":480000,"status":"archived","hasTranscript":true}]}
    """

    private val extractionsSample = """
    {"extractions":[{"id":"ext_01","kind":"task","content":"اتصل بالمكتب","quote":"لازم أتصل بالمكتب بكرة","startMs":1200}]}
    """

    @Test
    fun tasksReadServerKeys() {
        val tasks = parseTasks(tasksSample)
        assertEquals(1, tasks.size)
        assertEquals("اتصل بالمكتب", tasks[0].title)
        assertEquals(1798900000000L, tasks[0].dueAt)
        assertTrue(tasks[0].isOpen)
    }

    @Test
    fun remindersReadFireAt() {
        val reminders = parseReminders(remindersSample)
        assertEquals(1, reminders.size)
        assertEquals(1798900000000L, reminders[0].fireAt)
    }

    @Test
    fun recordingsReadHasTranscript() {
        val recordings = parseRecordings(recordingsSample)
        assertEquals(1, recordings.size)
        assertTrue(recordings[0].hasTranscript)
        assertEquals(61000L, recordings[0].durationMs)
    }

    @Test
    fun extractionsReadContentAndQuote() {
        val candidates = parseCandidates(extractionsSample)
        assertEquals(1, candidates.size)
        assertEquals("اتصل بالمكتب", candidates[0].content)
        assertTrue(candidates[0].quote.isNotBlank())
    }
}
