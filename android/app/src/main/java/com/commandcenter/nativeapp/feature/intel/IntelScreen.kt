package com.commandcenter.nativeapp.feature.intel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.commandcenter.nativeapp.feature.home.HomeTime
import com.commandcenter.nativeapp.feature.home.openUrl
import com.commandcenter.nativeapp.feature.monitor.parseIso
import com.commandcenter.nativeapp.feature.projects.FilterRow
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.SectionTitle
import com.commandcenter.nativeapp.ui.Gold
import com.commandcenter.nativeapp.ui.StateColor
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup
import kotlinx.coroutines.delay

// وحدة الاستخبارات: أخبار مِرصد، أسعار الذهب، وإشارات الرادار — نفس محتوى شاشة
// «الرصد والتحليل والتنبؤ» في نسخة الويب، بس أصلية على الموبايل.

private const val CAT_ALL = "الكل"

@Composable
fun IntelScreen(wide: Boolean) {
    val ctx = LocalContext.current
    val state by LiveIntel.state.collectAsStateWithLifecycle()
    var refreshKey by remember { mutableIntStateOf(0) }
    var cat by remember { mutableStateOf(CAT_ALL) }
    var openTopic by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { LiveIntel.ensureLoaded(ctx) }
    LaunchedEffect(refreshKey) {
        LiveIntel.refresh(ctx)
        if (refreshKey == 0) {
            while (true) {
                delay(300_000L)
                LiveIntel.refresh(ctx)
            }
        }
    }

    val radar = state.radar
    val gold = state.gold
    val categories = listOf(CAT_ALL) + state.categories
    val news = state.news.filter { cat == CAT_ALL || it.cat == cat }.take(14)
    val topics = remember(radar) {
        (radar?.topics ?: emptyList())
            .sortedByDescending { parseIso(it.lastActivityAt) ?: 0L }
            .take(14)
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
                    Text("وحدة الاستخبارات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            state.loading -> "بنسحب المصادر…"
                            state.errors.isNotEmpty() -> "بيانات محفوظة — " + state.errors.joinToString(" · ")
                            state.fetchedAt > 0L -> "المصادر متصلة · آخر سحب " + HomeTime.short(state.fetchedAt)
                            else -> "لسه مفيش بيانات"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = { refreshKey += 1 }, enabled = !state.loading) {
                    Text(if (state.loading) "بيحدّث…" else "تحديث")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniMetric("مصادر متصلة", ar((radar?.sourcesOk ?: 0)) + "/" + ar(radar?.sources?.size ?: 0), Modifier.weight(1f))
                MiniMetric("موضوع مرصود", arGroup((radar?.topicsCount ?: 0).toLong()), Modifier.weight(1f))
                MiniMetric("أخبار مِرصد", arGroup(state.news.size.toLong()), Modifier.weight(1f))
                MiniMetric("متعدد المصادر", arGroup((radar?.multiSourceTopics ?: 0).toLong()), Modifier.weight(1f))
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("أسعار الذهب الآن", if (gold?.confirmed == true) "مؤكد" else "قيد التأكيد")
                    val karats = listOf("24", "21", "18")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        karats.forEach { k ->
                            val row = gold?.karat?.get(k)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("عيار " + ar(k), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    row?.let { arGroup(it.sell.toLong()) } ?: "—",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Gold,
                                )
                                Text(
                                    row?.let { "شراء " + arGroup(it.buy.toLong()) } ?: "غير متاح",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmallFact("الجنيه الذهب", gold?.pound?.let { arGroup(it.toLong()) } ?: "—", Modifier.weight(1f))
                        SmallFact("الأونصة", gold?.ounceUsd?.let { arGroup(it.toLong()) } ?: "—", Modifier.weight(1f))
                        SmallFact("دولار الصاغة", gold?.usdEgp?.let { ar(String.format(java.util.Locale.US, "%.2f", it)) } ?: "—", Modifier.weight(1f))
                    }
                    Text(
                        gold?.let { "آخر تحديث للأسعار " + HomeTime.short(parseIso(it.updatedAt)) } ?: "لم تصل أسعار الذهب بعد.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("أخبار مِرصد الآن", ar(state.news.size) + " خبر")
                    if (categories.size > 1) {
                        FilterRow(
                            options = categories.map { it to "" },
                            selected = cat,
                            onSelect = { cat = it },
                        )
                    }
                    if (news.isEmpty()) {
                        Text(
                            if (state.loading) "بنجيب الأخبار…" else "لا أخبار في هذا التصنيف.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    news.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(ar(item.title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (item.body.isNotBlank()) {
                                Text(
                                    ar(item.body.take(180)) + if (item.body.length > 180) "…" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    ar(item.src) + " · " + ar(item.cat) + " · " + HomeTime.ago(item.at),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.url.isNotBlank()) {
                                    TextButton(onClick = { openUrl(ctx, item.url) }) { Text("المصدر ↗", style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("إشارات الرادار", ar(radar?.topicsCount ?: 0) + " موضوع في النافذة")
                    if (topics.isEmpty()) {
                        Text(
                            if (state.loading) "بنسحب الرادار…" else "لا موضوعات في النافذة الحالية.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    topics.forEach { t ->
                        val open = openTopic == t.id
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { openTopic = if (open) null else t.id }
                                .padding(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(ar(t.title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Chip(ar(t.sourceCount) + " مصدر", if (t.sourceCount > 1) Gold else MaterialTheme.colorScheme.surfaceVariant)
                                Spacer(Modifier.width(6.dp))
                                Chip(ar(t.itemCount) + " منشور", MaterialTheme.colorScheme.surfaceVariant)
                                t.trendScore?.let {
                                    Spacer(Modifier.width(6.dp))
                                    Chip("إشارة " + ar(it.toInt()), MaterialTheme.colorScheme.surfaceVariant)
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    HomeTime.ago(parseIso(t.lastActivityAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (open) {
                                if (t.summary.isNotBlank()) {
                                    Text(ar(t.summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                t.items.forEach { item ->
                                    Column(modifier = Modifier.padding(start = 8.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(ar(item.title), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                ar(item.sourceName) + " · " + HomeTime.ago(parseIso(item.publishedAt)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (item.url.isNotBlank()) {
                                                TextButton(onClick = { openUrl(ctx, item.url) }) { Text("افتح ↗", style = MaterialTheme.typography.labelSmall) }
                                            }
                                        }
                                    }
                                }
                                t.confidence?.let { c ->
                                    val pct = if (c <= 1.0) (c * 100).toInt() else c.toInt()
                                    Text(
                                        "ثقة الرادار " + ar(pct) + "٪ · " + ar(t.trendStateLabel.ifBlank { "غير محدّد" }) +
                                            (if (t.geoScope.isNotBlank()) " · " + ar(t.geoScope) else ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Gold))
                        Spacer(Modifier.width(8.dp))
                        Text("ضوابط الدقة والصلاحيات", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "كل رقم هنا مصدره ظاهر مع توقيته: أخبار وأسعار مِرصد المنشورة تلقائيًا، وشبكة الرادار الشخصي. " +
                            "بنفرّق بين الخبر المؤكد وإشارة الرادار والتحليل والتوقع. التنبؤ احتمالي وليس حقيقة، " +
                            "وتوصيات الرصد لا تنشر تلقائيًا.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    OutlineCard(modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(ar(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ar(value), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Gold, maxLines = 1)
        }
    }
}

@Composable
private fun SmallFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(ar(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(ar(value), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun Chip(text: String, bg: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}
