package com.commandcenter.nativeapp.feature.extra

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.feature.home.HomeTime
import com.commandcenter.nativeapp.feature.home.openUrl
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.SectionTitle
import com.commandcenter.nativeapp.ui.ar

// الفيديوهات: آخر ما نُشر على قناة مِرصد، من ملف youtube.json نفسه اللي الويب بيقراه.
@Composable
fun VideosScreen() {
    val ctx = LocalContext.current
    var state by remember { mutableStateOf(ExtrasState()) }
    LaunchedEffect(Unit) { state = ExtrasFeed.load(ctx) }

    Rtl {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("الفيديوهات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        state.loading -> "بنسحب قائمة الفيديوهات…"
                        state.errors.isNotEmpty() -> "بيانات محفوظة — " + state.errors.joinToString(" · ")
                        state.fetchedAt > 0L -> "آخر سحب " + HomeTime.short(state.fetchedAt)
                        else -> "لسه مفيش فيديوهات"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("آخر الفيديوهات المنشورة", ar(state.videos.size) + " فيديو")
                    if (state.videos.isEmpty() && !state.loading) {
                        Text("مفيش فيديوهات في الملف دلوقتي.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    state.videos.forEach { v ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(ar(v.title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "نُشر " + HomeTime.ago(v.publishedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (v.url.isNotBlank()) {
                                    TextButton(onClick = { openUrl(ctx, v.url) }) { Text("شوف على يوتيوب ↗", style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

// المستودعات: آخر ما اتدفع على جيت هاب، من ملف github.json.
@Composable
fun ReposScreen() {
    val ctx = LocalContext.current
    var state by remember { mutableStateOf(ExtrasState()) }
    LaunchedEffect(Unit) { state = ExtrasFeed.load(ctx) }

    Rtl {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("المستودعات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        state.loading -> "بنسحب حالة المستودعات…"
                        state.errors.isNotEmpty() -> "بيانات محفوظة — " + state.errors.joinToString(" · ")
                        state.fetchedAt > 0L -> "آخر سحب " + HomeTime.short(state.fetchedAt)
                        else -> "لسه مفيش بيانات"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("المستودعات", ar(state.repos.size) + " مستودع")
                    state.repos.forEach { r ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(ar(r.fullName), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (r.commitMessage.isNotBlank()) {
                                Text(ar(r.commitMessage), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    ar(r.commitAuthor) + " · " + HomeTime.ago(if (r.commitAt > 0) r.commitAt else r.pushedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (r.url.isNotBlank()) {
                                    TextButton(onClick = { openUrl(ctx, r.url) }) { Text("افتح ↗", style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
