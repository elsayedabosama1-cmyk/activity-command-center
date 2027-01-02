package com.commandcenter.nativeapp.feature.assistant

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.commandcenter.nativeapp.data.timeShort
import com.commandcenter.nativeapp.feature.projects.EmptyState
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.SectionTitle
import com.commandcenter.nativeapp.feature.projects.StatusPill
import com.commandcenter.nativeapp.feature.projects.Tone
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// تاب «المساعد»: نفس الـWorker ونفس D1 بتاع المساعد الصوتي، وبنفس مسار التسجيل
// (رفع ← تفريغ ← استخراج ← موافقة على المهمة) اللي تطبيق personal-assistant بيعمله.
@Composable
fun AssistantScreen(wide: Boolean = false) {
    val ctx = LocalContext.current
    val api = remember { AssistantApi.forContext(ctx) }
    val recorder = remember { AssistantRecorder(ctx) }
    val scope = rememberCoroutineScope()

    var data by remember { mutableStateOf<AssistData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var errorTitle by remember { mutableStateOf<String?>(null) }
    var errorDetail by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableStateOf(0) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableStateOf(0L) }
    var step by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<AssistCandidate>>(emptyList()) }

    LaunchedEffect(refreshKey) {
        loading = true
        error = null
        try {
            data = withContext(Dispatchers.IO) { api.load() }
            errorTitle = null
        } catch (e: Exception) {
            val (title, body) = AssistantFailure.describe(e)
            errorTitle = title
            error = body
            errorDetail = if (e is AssistantException) AssistantFailure.detail(e.code, e.body) else ""
        } finally {
            loading = false
        }
    }

    LaunchedEffect(recording) {
        while (recording) {
            delay(500)
            elapsed += 500L
        }
    }

    DisposableEffect(Unit) {
        onDispose { recorder.cancel() }
    }

    fun startRecording() {
        runCatching { recorder.start() }
            .onSuccess {
                recording = true
                elapsed = 0L
                note = null
                candidates = emptyList()
            }
            .onFailure { note = "تعذر بدء التسجيل: " + (it.message ?: "خطأ غير معروف") }
    }

    fun finishAndProcess() {
        val stopped = recorder.stop()
        recording = false
        if (stopped == null) {
            note = "التسجيل قصير جدًا، مفيش حاجة تترفع."
            return
        }
        val file = stopped.first
        val durationMs = stopped.second
        val name = "تسجيل " + timeShort(System.currentTimeMillis())
        scope.launch {
            try {
                step = "بيترفع التسجيل…"
                val id = withContext(Dispatchers.IO) { api.upload(file, durationMs, name) }
                step = "بيتفكّر الكلام…"
                val text = withContext(Dispatchers.IO) { api.transcribe(id, file) }
                step = "بيستخرج المهام…"
                val found = withContext(Dispatchers.IO) { api.extract(id) }
                candidates = found
                note = if (found.isEmpty()) {
                    "التسجيل اتفكّر، ومفيش مهام طلعت منه."
                } else {
                    "التسجيل اتفكّر، وفيه " + ar(found.size) + " اقتراح محتاج موافقتك."
                }
                step = null
                refreshKey += 1
            } catch (e: Exception) {
                step = null
                note = e.message ?: "التسجيل اترفع، لكن التفريغ/الاستخراج وقع."
            } finally {
                file.delete()
            }
        }
    }

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording() else note = "التسجيل محتاج إذن الميكروفون."
    }

    fun onMicPressed() {
        if (recording) {
            finishAndProcess()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startRecording() else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    Rtl {
        if (data == null && error != null && !loading) {
            EmptyState(
                icon = Icons.Filled.Info,
                title = errorTitle ?: AssistantFailure.TITLE_GENERIC,
                body = ar(error.orEmpty()),
                actionLabel = "جرّب تاني",
                onAction = { refreshKey += 1 },
                footnote = errorDetail.ifBlank { null },
            )
            return@Rtl
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "المساعد الصوتي",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "نفس خادم المساعد وقاعدته — تسجيلات ومهام وتذكيرات",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { refreshKey += 1 }) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (loading) "بيحمّل…" else "تحديث")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        StatBox("مهام مفتوحة", arGroup((data?.openTasks?.size ?: 0).toLong()))
                    }
                    Box(Modifier.weight(1f)) {
                        StatBox("تذكيرات", arGroup((data?.reminders?.size ?: 0).toLong()))
                    }
                    Box(Modifier.weight(1f)) {
                        StatBox("تسجيلات", arGroup((data?.recordings?.size ?: 0).toLong()))
                    }
                }
            }

            item {
                OutlineCard {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(
                            text = if (recording) "بيسجّل الآن " + dur(elapsed) else "تسجيل جديد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = step ?: note
                                ?: "اضغط وسجّل: الصوت بيروح لنفس الـWorker، ويرجع تفريغ ومهام مقترحة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (recording) {
                                Button(onClick = { onMicPressed() }) { Text("إيقاف ومعالجة") }
                            } else {
                                OutlinedButton(onClick = { onMicPressed() }, enabled = step == null) {
                                    Text("ابدأ التسجيل")
                                }
                            }
                            if (step != null) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            if (candidates.isNotEmpty()) {
                item { SectionTitle("اقتراحات من آخر تسجيل", ar(candidates.size)) }
                items(candidates, key = { it.id }) { candidate ->
                    OutlineCard {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(
                                text = ar(candidate.content),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (candidate.quote.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "«" + ar(candidate.quote) + "»",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) { api.approve(candidate.id) }
                                            candidates = candidates.filter { it.id != candidate.id }
                                            note = "اتضافت كمهمة."
                                            refreshKey += 1
                                        } catch (e: Exception) {
                                            note = e.message ?: "تعذر اعتماد الاقتراح."
                                        }
                                    }
                                }) { Text("أضفها كمهمة") }
                                TextButton(onClick = {
                                    candidates = candidates.filter { it.id != candidate.id }
                                }) { Text("تجاهل") }
                            }
                        }
                    }
                }
            }

            item { SectionTitle("مهام المساعد", arGroup((data?.openTasks?.size ?: 0).toLong())) }
            val open = data?.openTasks.orEmpty()
            if (open.isEmpty()) {
                item {
                    OutlineCard {
                        Text(
                            text = if (loading) "بيحمّل…" else "مفيش مهام مفتوحة من المساعد.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                        )
                    }
                }
            }
            items(open, key = { it.id }) { task ->
                OutlineCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ar(task.title),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (task.dueAt != null) "ميعادها " + timeShort(task.dueAt) else "بدون ميعاد",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill("مفتوحة", Tone.INFO)
                        Spacer(Modifier.width(6.dp))
                        IconButtonDone {
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { api.completeTask(task.id) }
                                    note = "المهمة اتقفلت."
                                    refreshKey += 1
                                } catch (e: Exception) {
                                    note = e.message ?: "تعذر إغلاق المهمة."
                                }
                            }
                        }
                    }
                }
            }

            val reminders = data?.reminders.orEmpty()
            if (reminders.isNotEmpty()) {
                item { SectionTitle("تذكيرات", ar(reminders.size)) }
                items(reminders, key = { it.id }) { reminder ->
                    OutlineCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ar(reminder.message),
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "بتوقيت " + timeShort(reminder.fireAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) { api.dismissReminder(reminder.id) }
                                        note = "التذكير اتشال."
                                        refreshKey += 1
                                    } catch (e: Exception) {
                                        note = e.message ?: "تعذر شيل التذكير."
                                    }
                                }
                            }) { Text("تم") }
                        }
                    }
                }
            }

            val recordings = data?.recordings.orEmpty()
            if (recordings.isNotEmpty()) {
                item { SectionTitle("آخر التسجيلات", ar(recordings.size)) }
                items(recordings, key = { it.id }) { rec ->
                    OutlineCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ar(rec.name),
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = dur(rec.durationMs) + " · " + timeShort(rec.createdAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                if (rec.hasTranscript) "مفرّغ" else "بدون تفريغ",
                                if (rec.hasTranscript) Tone.GOOD else Tone.MUTED,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String) {
    OutlineCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun IconButtonDone(onClick: () -> Unit) {
    Box {
        TextButton(onClick = onClick) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("أقفلها")
        }
    }
}

private fun dur(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val minutes = total / 60L
    val seconds = total % 60L
    return ar(minutes) + ":" + ar(if (seconds < 10) "0" + seconds else seconds.toString())
}
