package com.commandcenter.nativeapp.feature.mindmap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.commandcenter.nativeapp.feature.projects.FilterRow
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.data.ST_CANCELLED
import com.commandcenter.nativeapp.feature.projects.data.ST_DECISION
import com.commandcenter.nativeapp.feature.projects.data.ST_DOING
import com.commandcenter.nativeapp.feature.projects.data.ST_DONE
import com.commandcenter.nativeapp.feature.projects.data.ST_OPEN
import com.commandcenter.nativeapp.feature.projects.data.ST_STUCK
import com.commandcenter.nativeapp.feature.projects.data.ST_UNSURE
import com.commandcenter.nativeapp.feature.projects.data.WorkStore
import com.commandcenter.nativeapp.ui.Gold
import com.commandcenter.nativeapp.ui.StateColor
import com.commandcenter.nativeapp.ui.ar

// الخرائط الذهنية: شجرة من فوق لتحت بعرض الشاشة — الجذر فوق والفروع تحته،
// كل صف بياخد عرضه الكامل فمفيش عقدة تتقص ولا نص صغير. الطي والفتح بالضغط.

private const val STATUS_ALL = "كل الحالات"
private val INDENT = 26.dp

@Composable
fun MindMapScreen(wide: Boolean) {
    val ctx = LocalContext.current
    val state by WorkStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { WorkStore.ensureLoaded(ctx) }

    var mode by remember { mutableStateOf(MapMode.GLOBAL) }
    var projectId by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var collapsed by remember { mutableStateOf<Set<String>>(emptySet()) }

    val projects = state.projects
    val tasks = state.tasks
    val activeProject = projectId.ifBlank { projects.firstOrNull()?.id ?: "" }
    val root = remember(projects, tasks, mode, activeProject, status) {
        MindMapLayout.tree(projects, tasks, mode, activeProject, status, System.currentTimeMillis())
    }

    // أول ما السجل يتحمّل: المشاريع مطوية في العرض العام، فالشاشة تبدأ مقروءة.
    LaunchedEffect(root, mode) {
        if (projects.isNotEmpty() && collapsed.isEmpty() && mode == MapMode.GLOBAL) {
            collapsed = MindMapLayout.projectIds(root)
        }
    }

    val rows = remember(root, collapsed) { MindMapLayout.flatten(root, collapsed) }
    val taskCount = remember(root) { MindMapLayout.countTasks(root) }
    val labelSize = if (wide) 16.sp else 15.sp

    Rtl {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("الخرائط الذهنية", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    ar(rows.size) + " عقدة ظاهرة · " + ar(taskCount) + " مهمة في الشجرة · من سجل التطبيق",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterRow(
                        options = listOf("عرض عام" to "", "عرض مشروع" to ""),
                        selected = if (mode == MapMode.GLOBAL) "عرض عام" else "عرض مشروع",
                        onSelect = {
                            val next = if (it == "عرض عام") MapMode.GLOBAL else MapMode.PROJECT
                            if (next != mode) {
                                mode = next
                                collapsed = if (next == MapMode.GLOBAL) MindMapLayout.projectIds(root) else emptySet()
                            }
                        },
                    )
                    if (mode == MapMode.PROJECT && projects.isNotEmpty()) {
                        FilterRow(
                            options = projects.map { it.name to "" },
                            selected = projects.firstOrNull { it.id == activeProject }?.name ?: "",
                            onSelect = { name -> projectId = projects.firstOrNull { it.name == name }?.id ?: "" },
                        )
                    }
                    ScrollChips(
                        options = listOf(STATUS_ALL) + listOf(ST_OPEN, ST_DOING, ST_DECISION, ST_STUCK, ST_DONE, ST_CANCELLED, ST_UNSURE),
                        selected = status ?: STATUS_ALL,
                        onSelect = { status = if (it == STATUS_ALL) null else it },
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("بحث في العقد") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (collapsed.isEmpty()) "كل الفروع مفتوحة" else ar(collapsed.size) + " عقدة مطوية",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { collapsed = emptySet() }) { Text("افتح الكل") }
                        TextButton(onClick = { collapsed = MindMapLayout.projectIds(root) }) { Text("اطوِ الكل") }
                    }
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)) {
                    rows.forEach { row ->
                        TreeRow(
                            row = row,
                            query = query.trim(),
                            labelSize = labelSize,
                            onToggle = { id ->
                                collapsed = if (collapsed.contains(id)) collapsed - id else collapsed + id
                            },
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                LegendDot("مكتمل", StateColor.done)
                LegendDot("قيد التنفيذ", StateColor.doing)
                LegendDot("بانتظار قرار", StateColor.decision)
                LegendDot("متعثر", StateColor.stuck)
                LegendDot("متأخر", StateColor.overdue)
            }

            Text(
                "الشجرة بتتبني من سجلات المشاريع والمهام بس: فئة ← مشروع ← مهمة. " +
                    "اضغط على أي عقدة عندها فروع عشان تطويها أو تفتحها. الاعتماديات بين المهام مش مسجّلة في نسخة الموبايل.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TreeRow(row: FlatNode, query: String, labelSize: androidx.compose.ui.unit.TextUnit, onToggle: (String) -> Unit) {
    val node = row.node
    val tone = StateColor.of(node.status)
    val hit = query.isNotEmpty() && node.label.contains(query, ignoreCase = true)
    val borderColor = when {
        hit -> Gold
        node.overdue -> StateColor.overdue
        else -> tone
    }
    val guideColor = MaterialTheme.colorScheme.outline
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // خطوط الشجرة: عمودي لكل جد لسه عنده إخوة، وخط أفقي بيدخل على العقدة
        if (row.guides.isNotEmpty()) {
            val depth = row.guides.size
            Canvas(
                modifier = Modifier
                    .width(INDENT * depth)
                    .heightIn(min = 46.dp)
                    .fillMaxHeight(),
            ) {
                val step = INDENT.toPx()
                val midY = size.height / 2f
                row.guides.forEachIndexed { level, continues ->
                    val x = level * step + step / 2f
                    if (continues) {
                        drawLine(guideColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                    }
                    if (level == depth - 1) {
                        drawLine(guideColor, Offset(x, 0f), Offset(x, if (row.isLast) midY else size.height), strokeWidth = 2.dp.toPx())
                        drawLine(guideColor, Offset(x, midY), Offset(size.width, midY), strokeWidth = 2.dp.toPx())
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (node.kind == MapKind.ROOT) 0.9f else 0.35f))
                .border(if (hit || node.overdue) 2.dp else 1.dp, borderColor, shape)
                .clickable { if (row.hasChildren) onToggle(node.id) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(if (node.kind == MapKind.ROOT) 11.dp else 8.dp).clip(CircleShape).background(tone))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = ar(node.label),
                    fontSize = labelSize,
                    lineHeight = labelSize * 1.35f,
                    fontWeight = if (node.kind == MapKind.ROOT || node.kind == MapKind.PROJECT) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.hasChildren && !row.collapsed) {
                    Text(
                        ar(row.childCount) + " فرع",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (row.hasChildren) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onToggle(node.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (row.collapsed) "+" else "−",
                        style = MaterialTheme.typography.titleMedium,
                        color = Gold,
                    )
                }
            }
        }
    }
}

// شريط حالات أفقي بيتزحلق بدل ما يلف على ٣ سطور وياخد نص الشاشة على الموبايل.
@Composable
private fun ScrollChips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { label ->
            FilterChip(
                selected = label == selected,
                onClick = { onSelect(label) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
