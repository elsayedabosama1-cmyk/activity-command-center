package com.commandcenter.nativeapp.feature.indicators

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.SectionTitle
import com.commandcenter.nativeapp.feature.projects.StatusPill
import com.commandcenter.nativeapp.feature.projects.data.ST_CANCELLED
import com.commandcenter.nativeapp.feature.projects.data.ST_DECISION
import com.commandcenter.nativeapp.feature.projects.data.ST_DOING
import com.commandcenter.nativeapp.feature.projects.data.ST_DONE
import com.commandcenter.nativeapp.feature.projects.data.ST_OPEN
import com.commandcenter.nativeapp.feature.projects.data.ST_STUCK
import com.commandcenter.nativeapp.feature.projects.data.ST_UNSURE
import com.commandcenter.nativeapp.feature.projects.data.Task
import com.commandcenter.nativeapp.feature.projects.data.WorkStore
import com.commandcenter.nativeapp.feature.projects.data.arabicDay
import com.commandcenter.nativeapp.feature.projects.data.isClosed
import com.commandcenter.nativeapp.feature.projects.data.isOverdue
import com.commandcenter.nativeapp.feature.projects.data.toneForTask
import com.commandcenter.nativeapp.ui.Gold
import com.commandcenter.nativeapp.ui.StateColor
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup
import java.util.Calendar
import java.util.TimeZone

// المؤشرات والأرقام: كل رقم هنا محسوب من سجل التطبيق لحظيًا — مفيش رقم مزروع،
// ومفيش شبكة. نفس أرقام شاشة «الرئيسية» بس بالتفصيل والرسومات.

private val STATUS_ORDER = listOf(ST_OPEN, ST_DOING, ST_DECISION, ST_STUCK, ST_DONE, ST_CANCELLED, ST_UNSURE)

data class DayBucket(val label: String, val count: Int)

// نشاط آخر ١٤ يوم: بنحسب المهام المسجّلة أو المتحدّثة أو المقفولة في اليوم ده.
fun activityByDay(tasks: List<Task>, now: Long, days: Int): List<DayBucket> {
    val zone = TimeZone.getTimeZone("Africa/Cairo")
    val cal = Calendar.getInstance(zone)
    val buckets = ArrayList<DayBucket>(days)
    for (i in days - 1 downTo 0) {
        cal.timeInMillis = now
        cal.add(Calendar.DAY_OF_YEAR, -i)
        val startOfDay = startOfDay(cal)
        val endOfDay = startOfDay + 24L * 60L * 60L * 1000L
        val count = tasks.count { t ->
            listOfNotNull(t.created, t.updated, t.completed).any { it >= startOfDay && it < endOfDay }
        }
        buckets += DayBucket(arabicDay(startOfDay), count)
    }
    return buckets
}

private fun startOfDay(cal: Calendar): Long {
    val c = cal.clone() as Calendar
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

@Composable
fun IndicatorsScreen(wide: Boolean) {
    val ctx = LocalContext.current
    val state by WorkStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { WorkStore.ensureLoaded(ctx) }

    val now = System.currentTimeMillis()
    val projects = state.projects
    val tasks = state.tasks
    val activeProjects = projects.count { it.status == "نشط" }
    val openTasks = tasks.count { !it.isClosed() }
    val overdue = tasks.count { it.isOverdue(now) }
    val done = tasks.count { it.status == ST_DONE }
    val decision = tasks.count { it.status == ST_DECISION }
    val stuck = tasks.count { it.status == ST_STUCK }
    val unsure = tasks.count { it.status == ST_UNSURE }
    val days = activityByDay(tasks, now, 14)
    val byStatus = STATUS_ORDER.map { s -> s to tasks.count { it.status == s } }
    val maxStatus = (byStatus.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val maxDay = (days.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)

    Rtl {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("المؤشرات والأرقام", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    ar(projects.size) + " مشروع · " + ar(tasks.size) + " مهمة في السجل · محسوبة على الجهاز",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val perRow = if (wide) 4 else 2
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    Triple("مشاريع نشطة", activeProjects.toLong(), "من إجمالي " + ar(projects.size)),
                    Triple("مهام مفتوحة", openTasks.toLong(), "تشمل بانتظار قرار ومتعثر"),
                    Triple("مهام متأخرة", overdue.toLong(), "تجاوزت تاريخ استحقاقها"),
                    Triple("مهام مكتملة", done.toLong(), "مقفولة بإنجاز"),
                    Triple("بانتظار قرار", decision.toLong(), "مستنية قرار المستخدم"),
                    Triple("أنشطة متعثرة", stuck.toLong(), "متعطلة ومسجّلة"),
                    Triple("غير مؤكدة", unsure.toLong(), "محتاجة تأكيد"),
                    Triple("مشاريع مغلقة", projects.count { it.status == "مغلق" }.toLong(), "مقفولة نهائيًا"),
                ).chunked(perRow).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowItems.forEach { (label, value, hint) ->
                            KpiTile(label = label, value = value, hint = hint, modifier = Modifier.weight(1f))
                        }
                        repeat(perRow - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("المهام حسب الحالة", ar(tasks.size) + " مهمة")
                    byStatus.forEach { (label, count) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ar(label),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(96.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(count.toFloat() / maxStatus)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(StateColor.of(label)),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(ar(count), style = MaterialTheme.typography.labelMedium, color = Gold)
                        }
                    }
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("نشاط آخر ١٤ يوم", "أعلى يوم " + ar(maxDay))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        days.forEach { bucket ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Text(
                                    if (bucket.count > 0) ar(bucket.count) else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Gold,
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((6 + (bucket.count.toFloat() / maxDay) * 78f).dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (bucket.count > 0) Gold else MaterialTheme.colorScheme.surfaceVariant),
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        days.forEach { bucket ->
                            Text(
                                ar(bucket.label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("المشاريع الأكثر انشغالًا", ar(projects.size) + " مشروع")
                    val ranked = projects
                        .map { p -> p to tasks.count { it.projectId == p.id && !it.isClosed() } }
                        .filter { it.second > 0 }
                        .sortedByDescending { it.second }
                        .take(6)
                    if (ranked.isEmpty()) {
                        Text("مفيش مهام مفتوحة على أي مشروع دلوقتي.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val top = ranked.first().second
                        ranked.forEach { (p, count) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(StateColor.of(p.status)))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    ar(p.name),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(ar(count) + " مفتوحة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(count.toFloat() / top)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Gold),
                                )
                            }
                        }
                    }
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("محتاجة قرارك", ar(decision + stuck) + " مهمة")
                    val waiting = tasks.filter { it.status == ST_DECISION || it.status == ST_STUCK }.take(8)
                    if (waiting.isEmpty()) {
                        Text("مفيش حاجة مستنية قرار.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        waiting.forEach { t ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    ar(t.description),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                StatusPill(ar(t.status), toneForTask(t.status))
                            }
                        }
                    }
                }
            }

            Text(
                "كل الأرقام دي محسوبة على الجهاز من سجل المشاريع والمهام، وبتتحدّث لحظة أي تغيير في التطبيق. " +
                    "مفيش أرقام من الخادم هنا، فمفيش أرقام بتقف على الاتصال.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(arGroup(tasks.size.toLong()) + " مهمة · " + ar(projects.size) + " مشروع", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun KpiTile(label: String, value: Long, hint: String, modifier: Modifier = Modifier) {
    OutlineCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(ar(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(arGroup(value), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Gold)
            Text(ar(hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
