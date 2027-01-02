package com.commandcenter.nativeapp.feature.mindmap

import com.commandcenter.nativeapp.feature.projects.data.Project
import com.commandcenter.nativeapp.feature.projects.data.Task
import com.commandcenter.nativeapp.feature.projects.data.isOverdue

// نموذج الخريطة الذهنية: نفس فكرة src/MindMap.tsx — شجرة من السجلات الحقيقية
// (فئة ← مشروع ← مهمة)، بلا أي عقدة مزروعة. الحساب هنا خالص من الواجهة عشان يتختبر.

enum class MapMode { GLOBAL, PROJECT }

enum class MapKind { ROOT, CATEGORY, PROJECT, TASK }

data class MapNode(
    val id: String,
    val label: String,
    val kind: MapKind,
    val depth: Int,
    val status: String?,
    val overdue: Boolean,
    val children: List<MapNode>,
)

data class PlacedNode(
    val node: MapNode,
    val x: Float,
    val y: Float,
    val collapsed: Boolean,
) {
    val hasChildren: Boolean get() = node.children.isNotEmpty()
    val centerY: Float get() = y + MindMapLayout.NODE_HEIGHT / 2f
}

data class MapEdge(val from: PlacedNode, val to: PlacedNode)

data class MapLayout(
    val placed: List<PlacedNode>,
    val edges: List<MapEdge>,
    val width: Float,
    val height: Float,
    val rows: Int,
    val maxDepth: Int,
)

object MindMapLayout {

    const val NODE_WIDTH = 186f
    const val NODE_HEIGHT = 40f
    const val ROW_GAP = 48f
    const val COL_GAP = 250f
    const val PAD = 24f

    // كل عقدة بتتحسب من السجل: المشروع من مشاريعه، والمهمة من مهامه، والفلتر بيقلّم الفروع.
    fun tree(
        projects: List<Project>,
        tasks: List<Task>,
        mode: MapMode,
        projectId: String?,
        statusFilter: String?,
        now: Long,
    ): MapNode {
        fun tasksOf(id: String, depth: Int): List<MapNode> = tasks
            .filter { it.projectId == id }
            .filter { statusFilter == null || it.status == statusFilter }
            .map {
                MapNode(
                    id = "t:" + it.id,
                    label = it.description.ifBlank { "مهمة بدون وصف" },
                    kind = MapKind.TASK,
                    depth = depth,
                    status = it.status,
                    overdue = it.isOverdue(now),
                    children = emptyList(),
                )
            }

        if (mode == MapMode.PROJECT) {
            val p = projects.firstOrNull { it.id == projectId } ?: projects.firstOrNull()
            val kids = if (p == null) emptyList() else tasksOf(p.id, 1)
            return MapNode(
                id = "root",
                label = p?.name ?: "مفيش مشروع مسجّل",
                kind = MapKind.ROOT,
                depth = 0,
                status = p?.status,
                overdue = false,
                children = kids,
            )
        }

        val categories = projects.map { it.category.ifBlank { "غير مصنّف" } }.distinct()
        val catNodes = categories.map { cat ->
            val inCat = projects.filter { it.category.ifBlank { "غير مصنّف" } == cat }
            MapNode(
                id = "g:" + cat,
                label = cat,
                kind = MapKind.CATEGORY,
                depth = 1,
                status = null,
                overdue = false,
                children = inCat.map { p ->
                    MapNode(
                        id = "p:" + p.id,
                        label = p.name,
                        kind = MapKind.PROJECT,
                        depth = 2,
                        status = p.status,
                        overdue = false,
                        children = tasksOf(p.id, 3),
                    )
                },
            )
        }
        return MapNode(
            id = "root",
            label = "كل المشاريع",
            kind = MapKind.ROOT,
            depth = 0,
            status = null,
            overdue = false,
            children = catNodes,
        )
    }

    fun build(
        projects: List<Project>,
        tasks: List<Task>,
        mode: MapMode,
        projectId: String?,
        statusFilter: String?,
        now: Long,
        collapsed: Set<String>,
    ): MapLayout {
        val root = tree(projects, tasks, mode, projectId, statusFilter, now)
        val depth = maxDepth(root)
        val placed = mutableListOf<PlacedNode>()
        val byId = HashMap<String, PlacedNode>()
        var row = 0

        // ترتيب الورقة من فوق لتحت، والأب في نص أبنائه — زي تخطيط نسخة الويب.
        fun place(node: MapNode): Float {
            val isCollapsed = collapsed.contains(node.id)
            val kids = if (isCollapsed) emptyList() else node.children
            val y: Float = if (kids.isEmpty()) {
                val at = PAD + row * ROW_GAP
                row += 1
                at
            } else {
                val ys = kids.map { place(it) }
                (ys.first() + ys.last()) / 2f
            }
            val x = PAD + (depth - node.depth) * COL_GAP
            val self = PlacedNode(node, x, y, isCollapsed)
            placed += self
            byId[node.id] = self
            return y
        }
        place(root)

        val edges = mutableListOf<MapEdge>()
        placed.forEach { parent ->
            if (!parent.collapsed) {
                parent.node.children.forEach { child ->
                    byId[child.id]?.let { edges += MapEdge(parent, it) }
                }
            }
        }

        val width = PAD * 2 + NODE_WIDTH + depth * COL_GAP
        val height = PAD * 2 + (row - 1).coerceAtLeast(0) * ROW_GAP + NODE_HEIGHT
        return MapLayout(placed, edges, width, height, row, depth)
    }

    fun maxDepth(node: MapNode): Int =
        node.children.maxOfOrNull { maxDepth(it) }?.let { it + 1 } ?: 0

    // كل المشاريع مطوية افتراضيًا في العرض العام، عشان الشاشة تبدأ مفهومة مش مزدحمة.
    fun projectIds(node: MapNode, out: MutableSet<String> = HashSet()): Set<String> {
        if (node.kind == MapKind.PROJECT) out += node.id
        node.children.forEach { projectIds(it, out) }
        return out
    }
}
