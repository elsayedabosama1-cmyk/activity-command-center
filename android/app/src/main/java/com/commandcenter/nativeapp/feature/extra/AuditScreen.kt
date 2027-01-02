package com.commandcenter.nativeapp.feature.extra

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.SectionTitle
import com.commandcenter.nativeapp.feature.projects.StatusPill
import com.commandcenter.nativeapp.feature.projects.data.ST_DECISION
import com.commandcenter.nativeapp.feature.projects.data.ST_DONE
import com.commandcenter.nativeapp.feature.projects.data.ST_STUCK
import com.commandcenter.nativeapp.feature.projects.data.WorkStore
import com.commandcenter.nativeapp.feature.projects.data.isOverdue
import com.commandcenter.nativeapp.feature.projects.toneForTask
import com.commandcenter.nativeapp.ui.ar

// التدقيق اليومي: مراجعة سريعة من سجل التطبيق نفسه — متأخر، مستني قرار، اتقفل النهاردة،
// ومشاريع مالهاش نشاط أو مالهاش خطوة تالية. مفيش رقم هنا إلا وله سجل وراه.

@Composable
fun AuditScreen() {
    val ctx = LocalContext.current
    val state by WorkStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { WorkStore.ensureLoaded(ctx) }

    val now = System.currentTimeMillis()
    val day = 24L * 60L * 60L * 1000L
    val tasks = state.tasks
    val projects = state.projects
    val overdue = tasks.filter { it.isOverdue(now) }
    val waiting = tasks.filter { it.status == ST_DECISION || it.status == ST_STUCK }
    val closedToday = tasks.filter { (it.completed ?: 0L) >= now - day || (it.status == ST_DONE && (it.updated ?: 0L) >= now - day) }
    val quietProjects = projects.filter { p -> (p.lastActivity ?: 0L) in 1 until (now - 14 * day) }
    val noNext = projects.filter { it.nextAction.isBlank() && it.status == "نشط" }

    Rtl {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("التدقيق اليومي", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    ar(overdue.size) + " متأخر · " + ar(waiting.size) + " مستني قرار · " + ar(closedToday.size) + " اتقفل في آخر ٢٤ ساعة",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AuditCard("مهام متأخرة", overdue.map { it.description to it.status }, "مفيش مهام متأخرة. تمام.")
            AuditCard("مستنية قرار", waiting.map { it.description to it.status }, "مفيش حاجة مستنية قرار.")
            AuditCard("اتقفلت في آخر ٢٤ ساعة", closedToday.map { it.description to it.status }, "مفيش مهام اتقفلت النهاردة.")

            OutlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("مشاريع من غير نشاط ١٤ يوم", ar(quietProjects.size))
                    if (quietProjects.isEmpty()) {
                        Text("كل المشاريع فيها نشاط قريب.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        quietProjects.take(10).forEach { p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ar(p.name), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.width(8.dp))
                                Text(ar(p.status), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            OutlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("مشاريع نشطة من غير خطوة تالية", ar(noNext.size))
                    if (noNext.isEmpty()) {
                        Text("كل مشروع نشط عنده خطوة تالية مكتوبة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        noNext.take(10).forEach { p ->
                            Text(ar(p.name), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditCard(title: String, rows: List<Pair<String, String>>, empty: String) {
    OutlineCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(title, ar(rows.size))
            if (rows.isEmpty()) {
                Text(empty, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                rows.take(12).forEach { (text, status) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            ar(text),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(ar(status), toneForTask(status))
                    }
                }
            }
        }
    }
}
