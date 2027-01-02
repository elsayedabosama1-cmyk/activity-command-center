package com.commandcenter.nativeapp.feature.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.feature.projects.data.WorkState
import com.commandcenter.nativeapp.feature.projects.data.WorkStore
import com.commandcenter.nativeapp.feature.projects.data.agoText
import com.commandcenter.nativeapp.feature.projects.data.arabicDate
import com.commandcenter.nativeapp.feature.projects.data.isClosed
import com.commandcenter.nativeapp.feature.projects.data.isOverdue
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup

@Composable
fun ProjectDetailScreen(state: WorkState, projectId: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val project = state.project(projectId)

    if (project == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            BackRow(title = "المشروع", onBack = onBack)
            EmptyState(
                icon = null,
                title = "المشروع مش موجود",
                body = "المشروع اللي بتحاول تفتحه مش في السجل. ارجع للقايمة واختار مشروع منها.",
                actionLabel = "ارجع للمشاريع",
                onAction = onBack,
            )
        }
        return
    }

    val tasks = state.tasksOf(project.id).sortedByDescending { it.updated ?: it.created ?: 0L }
    val open = tasks.count { !it.isClosed() }
    val now = System.currentTimeMillis()

    Column(modifier = Modifier.fillMaxSize()) {
        BackRow(title = project.name, onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(project.status, toneForProject(project.status))
                    if (project.priority.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "أولوية " + project.priority,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (project.category.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = project.category,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (project.description.isNotBlank()) {
                item { BodyText("الوصف", project.description) }
            }
            if (project.nextAction.isNotBlank()) {
                item { BodyText("الخطوة التالية", project.nextAction) }
            }
            if (project.notes.isNotBlank()) {
                item { BodyText("ملاحظات", project.notes) }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "بدأ " + arabicDate(project.startDate),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = agoText(project.lastActivity),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                SectionTitle(
                    text = "المهام",
                    trailing = arGroup(tasks.size.toLong()) + " مهمة · " + arGroup(open.toLong()) + " مفتوحة",
                )
            }
            if (tasks.isEmpty()) {
                item {
                    EmptyState(
                        icon = null,
                        title = "مفيش مهام على المشروع ده",
                        body = "المشروع مسجّل من غير أي مهمة. ضيف أول مهمة من تاب «المهام» عشان يبدأ يتحرك.",
                    )
                }
            } else {
                items(tasks, key = { it.id }) { t ->
                    OutlineCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    text = t.description,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.width(8.dp))
                                StatusPill(t.status, toneForTask(t.status))
                            }
                            Text(
                                text = buildString {
                                    append("اتسجلت " + arabicDate(t.created))
                                    if (t.due != null) append(" · مستحقة " + arabicDate(t.due))
                                    if (t.completed != null) append(" · اتقفلت " + arabicDate(t.completed))
                                    if (t.isOverdue(now)) append(" · متأخرة")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!t.isClosed()) {
                                TextButton(onClick = { WorkStore.closeTask(ctx, t.id) }) {
                                    Text("إغلاق المهمة")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BackRow(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BodyText(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}
