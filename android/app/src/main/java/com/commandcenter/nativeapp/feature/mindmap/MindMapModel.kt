package com.commandcenter.nativeapp.feature.mindmap

import com.commandcenter.nativeapp.feature.projects.data.Project
import com.commandcenter.nativeapp.feature.projects.data.Task
import com.commandcenter.nativeapp.feature.projects.data.isOverdue

// نموذج الخريطة الذهنية: شجرة من السجلات الحقيقية (فئة ← مشروع ← مهمة)، بتتعرض
// من فوق لتحت بعرض الشاشة الكامل. الحساب هنا خالص من الواجهة عشان يتختبر.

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

// صف ظاهر في الشجرة: العقدة + مكانها + خطوط الأجداد اللي لازم تتكمل فوقها.
// guides[i] = true يعني الجد على المستوى i لسه عنده إخوة بعده، فالخط العمودي بيكمل.
data class FlatNode(
    val node: MapNode,
    val collapsed: Boolean,
    val hasChildren: Boolean,
    val isLast: Boolean,
    val guides: List<Boolean>,
    val childCount: Int,
)

object MindMapLayout {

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

    // الشجرة المسطّحة بترتيب العرض: الأب قبل أبنائه، والمطوي مش بيفتح فروعه.
    fun flatten(root: MapNode, collapsed: Set<String>): List<FlatNode> {
        val out = ArrayList<FlatNode>()
        fun walk(node: MapNode, guides: List<Boolean>, isLast: Boolean) {
            val isCollapsed = collapsed.contains(node.id)
            out += FlatNode(
                node = node,
                collapsed = isCollapsed,
                hasChildren = node.children.isNotEmpty(),
                isLast = isLast,
                guides = guides,
                childCount = node.children.size,
            )
            if (isCollapsed) return
            node.children.forEachIndexed { index, child ->
                walk(child, guides + (index != node.children.lastIndex), index == node.children.lastIndex)
            }
        }
        walk(root, emptyList(), true)
        return out
    }

    fun projectIds(node: MapNode, out: MutableSet<String> = HashSet()): Set<String> {
        if (node.kind == MapKind.PROJECT) out += node.id
        node.children.forEach { projectIds(it, out) }
        return out
    }

    fun countTasks(node: MapNode): Int =
        (if (node.kind == MapKind.TASK) 1 else 0) + node.children.sumOf { countTasks(it) }
}
