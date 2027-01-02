package com.commandcenter.nativeapp.feature.assistant

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * تسجيل صوت native بنفس إعدادات تطبيق المساعد: AAC داخل MP4 (m4a)، ١٦ كيلوهرتز أحادي،
 * ٦٤ كيلوبت/ث — نفس النوع اللي الـWorker بيقبله في /api/recordings/{id}/transcribe.
 */
class AssistantRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var target: File? = null
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null

    fun start(): File {
        stop()
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "cc-rec-" + System.currentTimeMillis() + ".m4a")
        val media = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        media.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(16_000)
            setAudioEncodingBitRate(64_000)
            setAudioChannels(1)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = media
        target = file
        startedAt = System.currentTimeMillis()
        return file
    }

    /** بيوقف التسجيل ويرجّع الملف مع مدته، أو null لو التسجيل قصير جدًا/فاضي. */
    fun stop(): Pair<File, Long>? {
        val media = recorder ?: return null
        val file = target
        recorder = null
        target = null
        val duration = System.currentTimeMillis() - startedAt
        try {
            media.stop()
        } catch (_: RuntimeException) {
            media.release()
            file?.delete()
            return null
        }
        media.release()
        return if (file != null && file.exists() && file.length() > 0L) file to duration else null
    }

    fun cancel() {
        val media = recorder ?: return
        recorder = null
        runCatching { media.stop() }
        media.release()
        target?.delete()
        target = null
    }
}
