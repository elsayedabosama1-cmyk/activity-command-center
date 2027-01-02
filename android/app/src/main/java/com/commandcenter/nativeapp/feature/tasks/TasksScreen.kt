package com.commandcenter.nativeapp.feature.tasks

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.EmptyState
import com.commandcenter.nativeapp.feature.projects.FilterRow
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.StatusPill
import com.commandcenter.nativeapp.feature.projects.intentExtra
import com.commandcenter.nativeapp.feature.projects.toneForTask
import com.commandcenter.nativeapp.feature.projects.data.ST_DECISION
import com.commandcenter.nativeapp.feature.projects.data.ST_DONE
import com.commandcenter.nativeapp.feature.projects.data.ST_OPEN
import com.commandcenter.nativeapp.feature.projects.data.Task
import com.commandcenter.nativeapp.feature.projects.data.WorkState
import com.commandcenter.nativeapp.feature.projects.data.WorkStore
import com.commandcenter.nativeapp.feature.projects.data.arabicDate
import com.commandcenter.nativeapp.feature.projects.data.awaitsDecision
import com.commandcenter.nativeapp.feature.projects.data.isClosed
import com.commandcenter.nativeapp.feature.projects.data.isOverdue
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup

private const val F_ALL = "الكل"
private const val F_OPEN = "مفتوحة"
private const val F_DONE = "مكتملة"
private const val F_OVERDUE = "متأخرة"
private const val F_DECISION = "بانتظار قرار"

@Composable
fun TasksScreen(wide: Boolean = false) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        WorkStore.ensureLoaded(ctx)
        // خطاف اللقطات الآلية: بيضيف مهمة من نفس مسار الكتابة الحقيقي (WorkStore.addTask)،
        // وبيتكرر مرة واحدة بس لو المهمة مش موجودة. مش بيعدّل الحالة على طول.
        val demo = intentExtra(ctx, "demo_add")
        if (!demo.isNullOrBlank() && WorkStore.state.value.tasks.none { it.description == demo }) {
            val projectId = intentExtra(ctx, "demo_project") ?: "P11"
            WorkStore.addTask(ctx, projectId, demo, null)
        }
    }
    val st by WorkStore.state.collectAsStateWithLifecycle()

    val initialFilter = when (intentExtra(ctx, "route")) {
        "tasks:open" -> F_OPEN
        "tasks:done" -> F_DONE
        "tasks:overdue" -> F_OVERDUE
        "tasks:decision" -> F_DECISION
        else -> F_ALL
    }
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    var showAdd by remember { mutableStateOf(intentExtra(ctx, "route") == "tasks:new") }
    var pendingClose by remember { mutableStateOf<Task?>(null) }

    Rtl {
        TasksContent(
            wide = wide,
            state = st,
            filter = filter,
            onFilter = { filter = it },
            showAdd = showAdd,
            onShowAdd = { showAdd = it },
            pendingClose = pendingClose,
            onPendingClose = { pendingClose = it },
        )
    }
}

@Composable
private fun TasksContent(
    wide: Boolean,
    state: WorkState,
    filter: String,
    onFilter: (String) -> Unit,
    showAdd: Boolean,
    onShowAdd: (Boolean) -> Unit,
    pendingClose: Task?,
    onPendingClose: (Task?) -> Unit,
) {
    val ctx = LocalContext.current
    val now = System.currentTimeMillis()
    val tasks = state.tasks

    val openCount = tasks.count { !it.isClosed() }
    val doneCount = tasks.count { it.status == ST_DONE }
    val overdueCount = tasks.count { it.isOverdue(now) }
    val decisionCount = tasks.count { it.awaitsDecision() }

    val filtered = remember(tasks, filter, now) {
        when (filter) {
            F_OPEN -> tasks.filter { !it.isClosed() }
            F_DONE -> tasks.filter { it.status == ST_DONE }
            F_OVERDUE -> tasks.filter { it.isOverdue(now) }
            F_DECISION -> tasks.filter { it.awaitsDecision() }
            else -> tasks
        }.sortedByDescending { it.updated ?: it.created ?: 0L }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "المهام",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = arGroup(tasks.size.toLong()) + " مهمة · " + arGroup(openCount.toLong()) + " مفتوحة",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                // على الشاشات العريضة الزرار في الهيدر بدل ما يطفو فوق الكروت
                if (wide) {
                    Button(onClick = { onShowAdd(true) }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("مهمة جديدة")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FilterRow(
                options = listOf(
                    F_ALL to arGroup(tasks.size.toLong()),
                    F_OPEN to arGroup(openCount.toLong()),
                    F_DONE to arGroup(doneCount.toLong()),
                    F_OVERDUE to arGroup(overdueCount.toLong()),
                    F_DECISION to arGroup(decisionCount.toLong()),
                ),
                selected = filter,
                onSelect = onFilter,
            )
            Spacer(Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.weight(1f)) {
                EmptyState(
                    icon = if (filter == F_DONE) Icons.Filled.Check else Icons.Filled.Info,
                    title = emptyTitle(filter),
                    body = emptyBody(filter, tasks.size, overdueCount),
                    actionLabel = if (filter == F_OVERDUE) "أضف مهمة بتاريخ استحقاق" else "شوف كل المهام",
                    onAction = {
                        if (filter == F_OVERDUE) onShowAdd(true) else onFilter(F_ALL)
                    },
                )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 300.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 150.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(filtered, key = { it.id }) { t ->
                        TaskCard(
                            task = t,
                            projectName = state.nameOf(t.projectId),
                            now = now,
                            onClose = { onPendingClose(t) },
                        )
                    }
                }
            }
        }

        if (!wide) {
            ExtendedFloatingActionButton(
                onClick = { onShowAdd(true) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("مهمة جديدة") },
            )
        }
    }

    if (showAdd) {
        AddTaskDialog(
            state = state,
            onDismiss = { onShowAdd(false) },
            onAdd = { projectId, text, due ->
                WorkStore.addTask(ctx, projectId, text, due)
                onShowAdd(false)
            },
        )
    }

    val target = pendingClose
    if (target != null) {
        AlertDialog(
            onDismissRequest = { onPendingClose(null) },
            title = { Text("تقفل المهمة دي؟") },
            text = { Text(target.description) },
            confirmButton = {
                TextButton(onClick = {
                    WorkStore.closeTask(ctx, target.id)
                    onPendingClose(null)
                }) { Text("أقفلها") }
            },
            dismissButton = {
                TextButton(onClick = { onPendingClose(null) }) { Text("رجوع") }
            },
        )
    }
}

@Composable
private fun TaskCard(task: Task, projectName: String, now: Long, onClose: () -> Unit) {
    OutlineCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = task.description,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                StatusPill(task.status, toneForTask(task.status))
            }
            Text(
                text = projectName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append("اتسجلت " + arabicDate(task.created))
                    if (task.due != null) append(" · مستحقة " + arabicDate(task.due))
                    if (task.completed != null) append(" · اتقفلت " + arabicDate(task.completed))
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task.local) {
                    StatusPill("محفوظة على الجهاز", com.commandcenter.nativeapp.feature.projects.Tone.MUTED)
                    Spacer(Modifier.width(8.dp))
                }
                if (task.isOverdue(now)) {
                    Text(
                        text = "متأخرة",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Spacer(Modifier.weight(1f))
                if (!task.isClosed()) {
                    TextButton(onClick = onClose) { Text("إغلاق") }
                }
            }
        }
    }
}

@Composable
private fun AddTaskDialog(
    state: WorkState,
    onDismiss: () -> Unit,
    onAdd: (String, String, Long?) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf(state.projects.firstOrNull { it.status == "نشط" }?.id ?: state.projects.firstOrNull()?.id ?: "") }
    var dueChoice by remember { mutableStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مهمة جديدة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("المهمة") },
                    placeholder = { Text("اكتب المهمة في سطر") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "المشروع",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.projects.size) { i ->
                        val p = state.projects[i]
                        FilterChip(
                            selected = projectId == p.id,
                            onClick = { projectId = p.id },
                            label = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
                Text(
                    text = "الاستحقاق",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(4) { i ->
                        val labels = listOf("بدون تاريخ", "بكرة", "بعد ٣ أيام", "بعد أسبوع")
                        FilterChip(
                            selected = dueChoice == i,
                            onClick = { dueChoice = i },
                            label = { Text(labels[i]) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val due = when (dueChoice) {
                        1 -> System.currentTimeMillis() + 24L * 3600_000
                        2 -> System.currentTimeMillis() + 3L * 24 * 3600_000
                        3 -> System.currentTimeMillis() + 7L * 24 * 3600_000
                        else -> null
                    }
                    onAdd(projectId, text, due)
                },
                enabled = text.isNotBlank() && projectId.isNotBlank(),
            ) { Text("أضف") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        },
    )
}

private fun emptyTitle(filter: String): String = when (filter) {
    F_OVERDUE -> "مفيش مهام متأخرة"
    F_DONE -> "مفيش مهام مكتملة لسه"
    F_DECISION -> "مفيش مهمة مستنية قرارك"
    F_OPEN -> "مفيش مهام مفتوحة"
    else -> "مفيش مهام"
}

private fun emptyBody(filter: String, total: Int, overdue: Int): String = when (filter) {
    F_OVERDUE -> "مفيش ولا مهمة ليها تاريخ استحقاق فات، فمفيش متأخرات. ده مش معناه إن مفيش تأخير — معناه إن محدش سجّل مواعيد. لو عايز تتابع مواعيد، ضيف مهمة بتاريخ استحقاق."
    F_DONE -> "لسه مفيش مهمة اتقفلت. افتح تاب «مفتوحة» واقفل اللي خلص منها."
    F_DECISION -> "مفيش مهمة واقفة على قرارك. المهام اللي بتستنى رأيك هتظهر هنا لوحدها."
    F_OPEN -> "مفيش مهام مفتوحة دلوقتي. كل اللي مسجّل إما خلص أو اتلغى."
    else -> "السجل فيه " + arGroup(total.toLong()) + " مهمة. استخدم الفلاتر فوق تشوف المفتوح والمتأخر."
}
