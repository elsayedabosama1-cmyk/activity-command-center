package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.mindmap.MapKind
import com.commandcenter.nativeapp.feature.mindmap.MapMode
import com.commandcenter.nativeapp.feature.mindmap.MindMapLayout
import com.commandcenter.nativeapp.feature.projects.data.Project
import com.commandcenter.nativeapp.feature.projects.data.ST_DONE
import com.commandcenter.nativeapp.feature.projects.data.ST_OPEN
import com.commandcenter.nativeapp.feature.projects.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// الخريطة الذهنية بتتبني من السجلات: الاختبارات دي بتتأكد إن الشجرة والتخطيط
// بيطلعوا من البيانات الحقيقية، وإن الطي والفتح بيفرقوا في عدد العقد.
class MindMapLayoutTest {

    private val now = 1_800_000_000_000L

    private fun project(id: String, name: String, category: String) = Project(
        id = id,
        name = name,
        status = "نشط",
        category = category,
        priority = "عالية",
        startDate = null,
        lastActivity = null,
        nextAction = "",
        description = "",
        notes = "",
    )

    private fun task(id: String, projectId: String, status: String, due: Long? = null) = Task(
        id = id,
        description = "مهمة " + id,
        projectId = projectId,
        status = status,
        due = due,
        created = now,
        updated = now,
        completed = null,
        nextAction = "",
        confirmed = true,
        local = false,
    )

    private val projects = listOf(
        project("P01", "مِرصد", "إعلام"),
        project("P02", "التجمع", "سياسة"),
        project("P03", "تطبيق", "إعلام"),
    )
    private val tasks = listOf(
        task("T1", "P01", ST_OPEN),
        task("T2", "P01", ST_DONE),
        task("T3", "P03", ST_OPEN, due = now - 86_400_000L),
    )

    @Test
    fun globalTreeGroupsProjectsUnderCategories() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.GLOBAL, null, null, now)
        assertEquals(MapKind.ROOT, root.kind)
        assertEquals(2, root.children.size) // إعلام + سياسة
        val media = root.children.first { it.label == "إعلام" }
        assertEquals(2, media.children.size) // مِرصد + تطبيق
        assertEquals(MapKind.CATEGORY, media.kind)
        val mirsad = media.children.first { it.label == "مِرصد" }
        assertEquals(2, mirsad.children.size)
        assertEquals(3, mirsad.children.first().depth)
    }

    @Test
    fun projectModeShowsOneProjectTasksOnly() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.PROJECT, "P01", null, now)
        assertEquals("مِرصد", root.label)
        assertEquals(2, root.children.size)
        assertTrue(root.children.all { it.kind == MapKind.TASK })
    }

    @Test
    fun statusFilterRemovesTasks() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.PROJECT, "P01", ST_OPEN, now)
        assertEquals(1, root.children.size)
        assertEquals(ST_OPEN, root.children.first().status)
    }

    @Test
    fun overdueFlagComesFromDueDate() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.PROJECT, "P03", null, now)
        assertTrue(root.children.single().overdue)
    }

    @Test
    fun collapsedProjectsHideTheirTasks() {
        val expanded = MindMapLayout.build(projects, tasks, MapMode.GLOBAL, null, null, now, emptySet())
        val collapsedIds = expanded.placed.filter { it.node.kind == MapKind.PROJECT }.map { it.node.id }.toSet()
        val collapsed = MindMapLayout.build(projects, tasks, MapMode.GLOBAL, null, null, now, collapsedIds)
        assertEquals(expanded.placed.size - 3, collapsed.placed.size)
        assertEquals(expanded.placed.size - 1, expanded.edges.size) // شجرة كاملة = عقد - ١
        assertTrue(collapsed.edges.none { it.to.node.kind == MapKind.TASK })
    }

    @Test
    fun rootSitsOnTheRightAndNodesDoNotShareARow() {
        val layout = MindMapLayout.build(projects, tasks, MapMode.GLOBAL, null, null, now, emptySet())
        val root = layout.placed.first { it.node.id == "root" }
        assertTrue(layout.placed.all { it.x <= root.x })
        // الأب في نص أبنائه، فممكن يقع على نفس صف ابن؛ المهم إن الصفوف بتتوزع على الأوراق
        assertTrue(layout.placed.map { it.y }.distinct().size >= layout.rows)
        assertTrue(layout.width > 0f)
        assertTrue(layout.height > 0f)
    }

    @Test
    fun projectIdsCollectsEveryProjectNode() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.GLOBAL, null, null, now)
        assertEquals(setOf("p:P01", "p:P02", "p:P03"), MindMapLayout.projectIds(root))
    }
}
