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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.SectionTitle
import com.commandcenter.nativeapp.ui.Gold
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup
import kotlinx.coroutines.delay

// وحدة الاستخبارات: وحدة بحث واستكشاف — خانة بحث فوق بتدوّر في الأخبار وإشارات
// الرادار ومنشوراتها وأسعار الذهب، والنتايج مرتبة بالأحدث وكل واحدة بتفتح تفاصيلها.
// أزرار التصنيف تحت البحث. ولما البحث فاضي بتعرض آخر الأخبار والإشارات والأسعار.

private const val TYPE_ALL = "الكل"
private const val CAT_ALL = "كل التصنيفات"

@Composable
fun IntelScreen(wide: Boolean, initialQuery: String = "") {
    val ctx = LocalContext.current
    val state by LiveIntel.state.collectAsStateWithLifecycle()
    var refreshKey by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf(initialQuery) }
    var kind by remember { mutableStateOf(TYPE_ALL) }
    var cat by remember { mutableStateOf(CAT_ALL) }
    var openHit by remember { mutableStateOf<String?>(null) }
    var openTopic by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { LiveIntel.ensureLoaded(ctx) }
    LaunchedEffect(initialQuery) { if (initialQuery.isNotBlank()) query = initialQuery }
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
    val typeChips = listOf(TYPE_ALL, HitKind.NEWS.label, HitKind.TOPIC.label, HitKind.ITEM.label, HitKind.PAGE.label, HitKind.GOLD.label)
    val activeKind = when (kind) {
        HitKind.NEWS.label -> HitKind.NEWS
        HitKind.TOPIC.label -> HitKind.TOPIC
        HitKind.ITEM.label -> HitKind.ITEM
        HitKind.PAGE.label -> HitKind.PAGE
        HitKind.GOLD.label -> HitKind.GOLD
        else -> null
    }
    val hits = remember(state, query, activeKind) { searchAll(state, query, activeKind) }
    val searching = query.trim().isNotEmpty()

    val feedNews = state.news
        .filter { cat == CAT_ALL || it.cat == cat }
        .take(8)
    val topics = remember(radar) {
        (radar?.topics ?: emptyList())
            .sortedByDescending { parseIsoPublic(it.lastActivityAt) ?: 0L }
            .take(8)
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

            // ---------- البحث أول حاجة في الشاشة ----------
            OutlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("ابحث في الأخبار والإشارات والأسعار") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "امسح البحث")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // أزرار التصنيف تحت البحث زي ما المستخدم طلب
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(typeChips) { label ->
                            FilterChip(
                                selected = label == kind,
                                onClick = { kind = label },
                                label = { Text(label) },
                            )
                        }
                    }
                    if (searching && (kind == TYPE_ALL || kind == HitKind.NEWS.label)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(categories) { label ->
                                FilterChip(
                                    selected = label == cat,
                                    onClick = { cat = label },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                    Text(
                        if (searching) {
                            ar(hits.size) + " نتيجة عن «" + ar(query.trim()) + "» · مرتبة بالأحدث"
                        } else {
                            "اكتب كلمة أو موضوع وهنرجّع لك من الأخبار والإشارات والأسعار."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (searching) {
                OutlineCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("النتايج", ar(hits.size))
                        if (hits.isEmpty()) {
                            Text(
                                if (kind != TYPE_ALL) {
                                    "مفيش نتايج في تصنيف «" + kind + "». دوس «" + TYPE_ALL + "» أو جرّب كلمة أقصر."
                                } else {
                                    "مفيش نتايج عن «" + ar(query.trim()) + "». جرّب كلمة واحدة قصيرة زي «المحلة» أو «ملجا» أو «ايتام»."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        hits.take(60).forEach { hit ->
                            val open = openHit == hit.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { openHit = if (open) null else hit.id }
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Chip(hit.kind.label, if (hit.kind == HitKind.GOLD) Gold else MaterialTheme.colorScheme.surfaceVariant)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        HomeTime.ago(hit.at),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    ar(hit.title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = if (open) 6 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    ar(hit.subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (open) {
                                    if (hit.body.isNotBlank()) {
                                        Text(
                                            ar(hit.body.take(600)) + if (hit.body.length > 600) "…" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    if (hit.url.isNotBlank()) {
                                        TextButton(onClick = { openUrl(ctx, hit.url) }) { Text("افتح المصدر ↗", style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniMetric("مصادر متصلة", ar(radar?.sourcesOk ?: 0) + "/" + ar(radar?.sources?.size ?: 0), Modifier.weight(1f))
                    MiniMetric("موضوع مرصود", arGroup((radar?.topicsCount ?: 0).toLong()), Modifier.weight(1f))
                    MiniMetric("أخبار مِرصد", arGroup(state.news.size.toLong()), Modifier.weight(1f))
                }

                OutlineCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle("أسعار الذهب الآن", if (gold?.confirmed == true) "مؤكد" else "قيد التأكيد")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("24", "21", "18").forEach { k ->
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
                        Text(
                            gold?.let { "آخر تحديث للأسعار " + HomeTime.short(parseIsoPublic(it.updatedAt)) } ?: "لم تصل أسعار الذهب بعد.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlineCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle("أحدث الأخبار", ar(state.news.size) + " خبر")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(categories) { label ->
                                FilterChip(
                                    selected = label == cat,
                                    onClick = { cat = label },
                                    label = { Text(label) },
                                )
                            }
                        }
                        if (feedNews.isEmpty()) {
                            Text(
                                if (state.loading) "بنجيب الأخبار…" else "لا أخبار في هذا التصنيف.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        feedNews.forEach { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(ar(item.title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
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

                OutlineCard(modifier = Modifier.fillMaxWidth()) {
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
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        HomeTime.ago(parseIsoPublic(t.lastActivityAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (open) {
                                    if (t.summary.isNotBlank()) {
                                        Text(ar(t.summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    t.items.take(4).forEach { item ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                ar(item.title),
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (item.url.isNotBlank()) {
                                                TextButton(onClick = { openUrl(ctx, item.url) }) { Text("افتح ↗", style = MaterialTheme.typography.labelSmall) }
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }

            OutlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Gold))
                        Spacer(Modifier.width(8.dp))
                        Text("ضوابط الدقة والصلاحيات", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "كل نتيجة مصدرها ظاهر مع توقيتها: أخبار وأسعار مِرصد المنشورة تلقائيًا، وشبكة الرادار الشخصي. " +
                            "بنفرّق بين الخبر المؤكد وإشارة الرادار والتحليل والتوقع. التنبؤ احتمالي وليس حقيقة.",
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
