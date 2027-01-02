package com.commandcenter.nativeapp.feature.projects

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.commandcenter.nativeapp.feature.projects.data.PJ_ACTIVE
import com.commandcenter.nativeapp.feature.projects.data.PJ_CLOSED
import com.commandcenter.nativeapp.feature.projects.data.PJ_HOLD
import com.commandcenter.nativeapp.feature.projects.data.PJ_IDLE
import com.commandcenter.nativeapp.feature.projects.data.PJ_PAUSED
import com.commandcenter.nativeapp.feature.projects.data.Project
import com.commandcenter.nativeapp.feature.projects.data.Task
import com.commandcenter.nativeapp.feature.projects.data.WorkSeed
import com.commandcenter.nativeapp.feature.projects.data.WorkState
import com.commandcenter.nativeapp.feature.projects.data.WorkStore
import com.commandcenter.nativeapp.feature.projects.data.agoText
import com.commandcenter.nativeapp.feature.projects.data.arabicDate
import com.commandcenter.nativeapp.feature.projects.data.awaitsDecision
import com.commandcenter.nativeapp.feature.projects.data.isClosed
import com.commandcenter.nativeapp.feature.projects.data.repoOf
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup

internal fun intentExtra(ctx: Context, key: String): String? {
    val act = ctx as? Activity ?: return null
    return act.intent?.getStringExtra(key)
}

@Composable
fun ProjectsScreen() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { WorkStore.ensureLoaded(ctx) }
    val st by WorkStore.state.collectAsStateWithLifecycle()

    // مسار الشاشة: القايمة، أو مشروع بعينه، أو «تحتاج قرارك».
    // اللقطة الآلية بتفتحها من غير لمس: am start -e route project:P01
    var route by remember { mutableStateOf(intentExtra(ctx, "route") ?: "list") }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("الكل") }

    BackHandler(enabled = route != "list") { route = "list" }

    Rtl {
        when {
            route == "decisions" -> DecisionsScreen(
                state = st,
                onBack = { route = "list" },
            )
            route.startsWith("project:") -> ProjectDetailScreen(
                state = st,
                projectId = route.removePrefix("project:"),
                onBack = { route = "list" },
            )
            else -> ProjectsList(
                state = st,
                query = query,
                onQuery = { query = it },
                filter = filter,
                onFilter = { filter = it },
                onOpen = { route = "project:" + it },
                onDecisions = { route = "decisions" },
            )
        }
    }
}

@Composable
private fun ProjectsList(
    state: WorkState,
    query: String,
    onQuery: (String) -> Unit,
    filter: String,
    onFilter: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDecisions: () -> Unit,
) {
    val projects = state.projects
    val counts = remember(projects) { projects.groupingBy { it.status }.eachCount() }
    val decisions = remember(state.projects, state.tasks) { projects.filter { it.awaitsDecision(state.tasks) } }
    val filtered = remember(projects, query, filter) {
        projects.filter { p ->
            (filter == "الكل" || p.status == filter) &&
                (query.isBlank() || p.name.contains(query, true) || p.description.contains(query, true))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "المشاريع",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = arGroup(projects.size.toLong()) + " مشروع",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("دوّر باسم مشروع أو بوصفه") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                    }
                }
            },
            shape = MaterialTheme.shapes.large,
        )
        Spacer(Modifier.height(10.dp))
        FilterRow(
            options = listOf(
                "الكل" to arGroup(projects.size.toLong()),
                PJ_ACTIVE to arGroup((counts[PJ_ACTIVE] ?: 0).toLong()),
                PJ_PAUSED to arGroup((counts[PJ_PAUSED] ?: 0).toLong()),
                PJ_HOLD to arGroup((counts[PJ_HOLD] ?: 0).toLong()),
                PJ_IDLE to arGroup((counts[PJ_IDLE] ?: 0).toLong()),
                PJ_CLOSED to arGroup((counts[PJ_CLOSED] ?: 0).toLong()),
            ),
            selected = filter,
            onSelect = onFilter,
        )
        if (decisions.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            DecisionsBanner(count = decisions.size, onClick = onDecisions)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "بيانات نسخة " + arabicDate(parseRecordDate()) + " — التحديث الحي لسه مش موصول",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.weight(1f)) {
            EmptyState(
                icon = Icons.Filled.Info,
                title = "مفيش مشروع بالشكل ده",
                body = if (query.isNotBlank()) {
                    "مفيش مشروع اسمه أو وصفه فيه «" + query + "». جرّب كلمة أقصر، أو شيل الفلتر وارجع للكل."
                } else {
                    "مفيش ولا مشروع في الحالة «" + filter + "» دلوقتي. دوس «الكل» تشوف الـ" + arGroup(projects.size.toLong()) + " مشروع."
                },
                actionLabel = "شوف كل المشاريع",
                onAction = {
                    onQuery("")
                    onFilter("الكل")
                },
            )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 290.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { p ->
                    ProjectCard(
                        project = p,
                        tasks = state.tasksOf(p.id),
                        onClick = { onOpen(p.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DecisionsBanner(count: Int, onClick: () -> Unit) {
    OutlineCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = arGroup(count.toLong()) + " مشاريع مستنية قرارك",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "كل واحدة واقفة على حاجة محتاجة رأيك.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "اعرضها",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ProjectCard(project: Project, tasks: List<Task>, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val open = tasks.count { !it.isClosed() }
    val repo = repoOf(project.id)
    OutlineCard {
        Column(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = project.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                StatusPill(project.status, toneForProject(project.status))
            }
            if (project.category.isNotBlank()) {
                Text(
                    text = project.category,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = arGroup(tasks.size.toLong()) + " مهمة",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = arGroup(open.toLong()) + " مفتوحة",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = agoText(project.lastActivity),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (repo != null) {
                Text(
                    text = "المستودع: " + repo.removePrefix("https://github.com/"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable {
                        try {
                            ctx.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(repo))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        } catch (_: Exception) {
                        }
                    },
                )
            } else {
                Text(
                    text = "بدون مستودع مرتبط",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun parseRecordDate(): Long? = try {
    java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", java.util.Locale.US)
        .parse(WorkSeed.RECORD_ISO)?.time
} catch (_: Exception) {
    null
}
