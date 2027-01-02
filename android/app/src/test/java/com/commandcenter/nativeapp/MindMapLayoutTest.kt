package com.commandcenter.nativeapp

import com.commandcenter.nativeapp.feature.mindmap.MapKind
import com.commandcenter.nativeapp.feature.mindmap.MapMode
import com.commandcenter.nativeapp.feature.mindmap.MindMapLayout
import com.commandcenter.nativeapp.feature.projects.data.Project
import com.commandcenter.nativeapp.feature.projects.data.ST_DONE
import com.commandcenter.nativeapp.feature.projects.data.ST_OPEN
import com.commandcenter.nativeapp.feature.projects.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// الخريطة الذهنية بتتبني من السجلات: الاختبارات دي بتتأكد إن الشجرة والطي
// وخطوط الفروع كلها من البيانات الحقيقية.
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
    fun expandedTreeListsEveryNodeWithRootFirst() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.GLOBAL, null, null, now)
        val rows = MindMapLayout.flatten(root, emptySet())
        // ١ جذر + ٢ فئة + ٣ مشاريع + ٣ مهام
        assertEquals(9, rows.size)
        assertEquals(MapKind.ROOT, rows.first().node.kind)
        assertEquals(3, MindMapLayout.countTasks(root))
        assertTrue(rows.any { it.node.kind == MapKind.TASK })
    }

    @Test
    fun collapsedProjectsHideTheirTasks() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.GLOBAL, null, null, now)
        val rows = MindMapLayout.flatten(root, MindMapLayout.projectIds(root))
        assertEquals(6, rows.size) // جذر + فئتين + ٣ مشاريع
        assertFalse(rows.any { it.node.kind == MapKind.TASK })
        assertTrue(rows.filter { it.node.kind == MapKind.PROJECT }.all { it.collapsed })
    }

    @Test
    fun guidesFollowSiblingPositions() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.GLOBAL, null, null, now)
        val rows = MindMapLayout.flatten(root, MindMapLayout.projectIds(root))
        // «إعلام» عنده أخ بعده (سياسة)، فخطه العمودي بيكمل لتحت
        val media = rows.first { it.node.label == "إعلام" }
        assertEquals(1, media.guides.size)
        assertTrue(media.guides.last())
        val mirsad = rows.first { it.node.label == "مِرصد" }
        assertTrue(mirsad.guides.last())
        val tagammu = rows.first { it.node.label == "التجمع" }
        assertFalse(tagammu.guides.last())
    }

    @Test
    fun projectIdsCollectsEveryProjectNode() {
        val root = MindMapLayout.tree(projects, tasks, MapMode.GLOBAL, null, null, now)
        assertEquals(setOf("p:P01", "p:P02", "p:P03"), MindMapLayout.projectIds(root))
    }
}
