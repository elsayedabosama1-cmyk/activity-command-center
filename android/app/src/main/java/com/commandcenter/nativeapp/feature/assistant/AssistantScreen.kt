package com.commandcenter.nativeapp.feature.assistant

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.feature.intel.LiveIntel
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.SectionTitle
import com.commandcenter.nativeapp.ui.Gold
import com.commandcenter.nativeapp.ui.ar
import androidx.compose.runtime.collectAsState

// تاب «المساعد»: مساعد صوتي شغّال على الجهاز نفسه — مفيش سيرفر ومفيش Cloudflare.
// بيسمع بالمحرّك العربي في أندرويد، ينفّذ الأمر على بيانات التطبيق، ويرد بالكلام.

private data class Bubble(val fromUser: Boolean, val text: String)

@Composable
fun AssistantScreen(
    wide: Boolean = false,
    onGo: (String) -> Unit = {},
    onExtra: (String) -> Unit = {},
    onSearch: (String) -> Unit = {},
    onCheckUpdate: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val state by LiveIntel.state.collectAsState()
    val listState = rememberLazyListState()

    var input by remember { mutableStateOf("") }
    var bubbles by remember {
        mutableStateOf(
            listOf(
                Bubble(
                    false,
                    "أنا مساعدك، شغّال على الجهاز من غير إنترنت للخادم. اسألني: «ابحث عن المحلة»، «أسعار الذهب»، «آخر الأخبار»، أو «افتح المهام».",
                ),
            ),
        )
    }
    var listening by remember { mutableStateOf(false) }

    // صوت الرد: عربي مصري
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val engine = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = java.util.Locale("ar", "EG")
            }
        }
        tts = engine
        onDispose {
            runCatching { engine.stop() }
            runCatching { engine.shutdown() }
        }
    }

    fun speak(text: String) {
        runCatching {
            tts?.language = java.util.Locale("ar", "EG")
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cc-assist")
        }
    }

    fun handle(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val reply = LocalBrain.reply(clean, LiveIntel.state.value)
        bubbles = bubbles + Bubble(true, clean) + Bubble(false, reply.text)
        input = ""
        speak(reply.text)
        reply.goExtra?.let { onExtra(it) }
        reply.search?.let { onSearch(it) }
        reply.goTab?.let { onGo(it) }
        if (reply.checkUpdate) onCheckUpdate()
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        listening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val said = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (said.isNotBlank()) handle(said)
        }
    }

    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "اتكلم…")
        }
        listening = true
        runCatching { voiceLauncher.launch(intent) }
            .onFailure {
                listening = false
                bubbles = bubbles + Bubble(
                    false,
                    "مفيش محرّك كلام عربي على الجهاز. اكتب طلبك في الخانة تحت وأنا أنفّذه.",
                )
            }
    }

    LaunchedEffect(bubbles.size) {
        if (bubbles.isNotEmpty()) listState.animateScrollToItem(bubbles.size - 1)
    }

    val quick = listOf(
        "أسعار الذهب",
        "آخر الأخبار",
        "ابحث عن المحلة",
        "ابحث عن ملجا الايتام بالمحلة",
        "افتح المهام",
        "افتح الاستخبارات",
    )

    Rtl {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp).imePadding()) {
            OutlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "المساعد الصوتي",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.size(8.dp).background(
                                if (state.news.isEmpty()) Color(0xFF64748B) else Color(0xFF37D6A0),
                                CircleShape,
                            ),
                        )
                    }
                    Text(
                        if (state.news.isEmpty()) {
                            "جاهز على الجهاز · لسه بيحمّل الأخبار"
                        } else {
                            "جاهز على الجهاز · " + ar(state.news.size) + " خبر و" + ar(state.pages.size) + " منشور من صفحاتك"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.width(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                items(quick) { label ->
                    AssistChip(
                        onClick = { handle(label) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(bubbles) { b ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (b.fromUser) Arrangement.Start else Arrangement.End,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .background(
                                    if (b.fromUser) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                    RoundedCornerShape(16.dp),
                                )
                                .padding(12.dp),
                        ) {
                            Text(
                                b.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (b.fromUser) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            SectionTitle(if (listening) "بسمعك…" else "اسألني")

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("اكتب طلبك…") },
                    trailingIcon = {
                        IconButton(onClick = { handle(input) }, enabled = input.isNotBlank()) {
                            Icon(Icons.Filled.Send, contentDescription = "ابعت")
                        }
                    },
                )
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = { listen() },
                    modifier = Modifier.size(48.dp).background(Gold, CircleShape),
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = "اتكلم", tint = Color(0xFF0D1E38))
                }
            }
            Spacer(Modifier.width(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "كل اللي بيحصل هنا على الجهاز — مفيش سيرفر خارجي.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
