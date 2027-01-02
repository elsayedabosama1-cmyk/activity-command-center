package com.commandcenter.nativeapp.feature.mindmap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import androidx.compose.foundation.gestures.detectTransformGestures

// الخرائط الذهنية: شجرة المشاريع والمهام مرسومة بالكود، بالسحب والتكبير والطي.
// كل عقدة جاية من سجل التطبيق — مفيش عقدة متألّفة.

private const val STATUS_ALL = "كل الحالات"

@Composable
fun MindMapScreen() {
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

    // أول ما السجل يتحمّل: نطوي المشاريع في العرض العام، عشان الخريطة تبدأ مقروءة
    // بدل ما تفتح على ٦٠ صف مرة واحدة.
    LaunchedEffect(projects, mode) {
        if (projects.isNotEmpty() && collapsed.isEmpty() && mode == MapMode.GLOBAL) {
            collapsed = MindMapLayout.projectIds(
                MindMapLayout.tree(projects, tasks, mode, activeProject, status, System.currentTimeMillis())
            )
        }
    }

    val layout = remember(projects, tasks, mode, activeProject, status, collapsed) {
        MindMapLayout.build(
            projects = projects,
            tasks = tasks,
            mode = mode,
            projectId = activeProject,
            statusFilter = status,
            now = System.currentTimeMillis(),
            collapsed = collapsed,
        )
    }

    Rtl {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("الخرائط الذهنية", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        ar(layout.placed.size) + " عقدة · " + ar(layout.rows) + " صف · من سجل التطبيق",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
                                collapsed = if (next == MapMode.GLOBAL) {
                                    MindMapLayout.projectIds(MindMapLayout.tree(projects, tasks, next, activeProject, status, System.currentTimeMillis()))
                                } else {
                                    emptySet()
                                }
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
                    FilterRow(
                        options = listOf(STATUS_ALL to "") + listOf(ST_OPEN, ST_DOING, ST_DECISION, ST_STUCK, ST_DONE, ST_CANCELLED, ST_UNSURE).map { it to "" },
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (collapsed.isEmpty()) "كل الفروع مفتوحة" else ar(collapsed.size) + " عقدة مطوية",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { collapsed = emptySet() }) { Text("افتح الكل") }
                        TextButton(onClick = {
                            collapsed = MindMapLayout.projectIds(MindMapLayout.tree(projects, tasks, mode, activeProject, status, System.currentTimeMillis()))
                        }) { Text("اطوِ الكل") }
                    }
                }
            }

            MapCanvas(
                layout = layout,
                query = query,
                onToggle = { id -> collapsed = if (collapsed.contains(id)) collapsed - id else collapsed + id },
            )

            Text(
                "الخريطة بتتبني من سجلات المشاريع والمهام بس. الاعتماديات بين المهام مش مسجّلة في نسخة الموبايل، " +
                    "فالخطوط هنا للفرع مش للاعتمادية. اسحب الخلفية للتحريك، وزوّم بالزرار أو بإصبعين.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MapCanvas(layout: MapLayout, query: String, onToggle: (String) -> Unit) {
    var scale by remember { mutableStateOf(0.85f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val localDensity = LocalDensity.current
    val edgeColor = MaterialTheme.colorScheme.outlineVariant
    val q = query.trim()

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(430.dp)) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        LaunchedEffect(layout.width, layout.height, viewportWidth, layout.placed.size) {
            scale = 0.85f
            offset = startOffset(layout, viewportWidth, viewportHeight, localDensity)
        }

        OutlineCard {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(0.35f, 2.2f)
                            offset += pan
                        }
                    },
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
                ) {
                    Canvas(modifier = Modifier.size(layout.width.dp, layout.height.dp)) {
                        val stroke = Stroke(width = 1.6.dp.toPx())
                        layout.edges.forEach { edge ->
                            val x1 = edge.from.x * localDensity.density
                            val y1 = edge.from.centerY * localDensity.density
                            val x2 = (edge.to.x + MindMapLayout.NODE_WIDTH) * localDensity.density
                            val y2 = edge.to.centerY * localDensity.density
                            val midX = (x1 + x2) / 2f
                            val path = Path().apply {
                                moveTo(x1, y1)
                                cubicTo(midX, y1, midX, y2, x2, y2)
                            }
                            drawPath(path, color = edgeColor, style = stroke)
                        }
                    }
                    layout.placed.forEach { placed ->
                        val hit = q.isNotEmpty() && placed.node.label.contains(q, ignoreCase = true)
                        NodeChip(placed = placed, highlight = hit, onClick = { onToggle(placed.node.id) })
                    }
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ZoomButton("+") { scale = (scale * 1.2f).coerceIn(0.35f, 2.2f) }
            ZoomButton("−") { scale = (scale / 1.2f).coerceIn(0.35f, 2.2f) }
            ZoomButton("ضبط") {
                scale = 0.85f
                offset = startOffset(layout, viewportWidth, viewportHeight, localDensity)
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
}

// البداية عند الجذر (يمين الخريطة) ومنتصف الطول — الجذر هو أول حاجة المستخدم يشوفها.
private fun startOffset(
    layout: MapLayout,
    viewportWidth: androidx.compose.ui.unit.Dp,
    viewportHeight: androidx.compose.ui.unit.Dp,
    density: androidx.compose.ui.unit.Density,
): Offset {
    val contentW = with(density) { layout.width.dp.toPx() }
    val contentH = with(density) { layout.height.dp.toPx() }
    val viewW = with(density) { viewportWidth.toPx() }
    val viewH = with(density) { viewportHeight.toPx() }
    return Offset(minOf(0f, viewW - contentW), minOf(0f, (viewH - contentH) / 2f))
}

@Composable
private fun ZoomButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Gold)
    }
}

@Composable
private fun LegendDot(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NodeChip(placed: PlacedNode, highlight: Boolean, onClick: () -> Unit) {
    val tone = StateColor.of(placed.node.status)
    val borderColor = when {
        highlight -> Gold
        placed.node.overdue -> StateColor.overdue
        else -> tone
    }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .absoluteOffset(placed.x.dp, placed.y.dp)
            .size(MindMapLayout.NODE_WIDTH.dp, MindMapLayout.NODE_HEIGHT.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(if (highlight || placed.node.overdue) 2.dp else 1.dp, borderColor, shape)
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(tone))
        Spacer(Modifier.width(6.dp))
        Text(
            text = ar(placed.node.label),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(1f),
        )
        if (placed.hasChildren) {
            Text(
                if (placed.collapsed) "+" else "−",
                style = MaterialTheme.typography.labelLarge,
                color = Gold,
            )
        }
    }
}
