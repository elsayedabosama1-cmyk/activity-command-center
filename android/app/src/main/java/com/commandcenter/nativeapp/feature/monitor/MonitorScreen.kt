package com.commandcenter.nativeapp.feature.monitor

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.commandcenter.nativeapp.feature.intel.LiveIntel
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.feature.projects.SectionTitle
import com.commandcenter.nativeapp.ui.Gold
import com.commandcenter.nativeapp.ui.StateColor
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup
import kotlinx.coroutines.delay

// الرصد والتنبؤ: شبكة المصادر، حجم الرصد في آخر ٢٤ ساعة، وتوقع احتمالي للساعات الجاية.
// كل رقم جاي من ملف الرادار الحقيقي (radar.json) — والتوقع مكتوب صريح إنه احتمال مش حقيقة.

@Composable
fun MonitorScreen() {
    val ctx = LocalContext.current
    val state by LiveIntel.state.collectAsStateWithLifecycle()
    var refreshKey by remember { mutableIntStateOf(0) }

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
    val now = System.currentTimeMillis()
    val buckets = remember(radar) { hourlyCounts(radar?.topics ?: emptyList(), System.currentTimeMillis(), 24) }
    val counts = buckets.map { it.count }
    val maxCount = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    val projected = forecastNext(counts, 6)
    val avg = movingAverage(counts)
    val trends = remember(radar) { trendBreakdown(radar?.topics ?: emptyList()) }
    val busiest = remember(radar) { busiestSources(radar?.topics ?: emptyList()) }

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
                    Text("الرصد والتنبؤ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            state.loading -> "بيحدّث شبكة الرصد…"
                            state.errors.isNotEmpty() -> "بيانات محفوظة — " + state.errors.joinToString(" · ")
                            state.fetchedAt > 0L -> "آخر سحب " + HomeTime.short(state.fetchedAt) + (if (state.fromCache) " · نسخة محفوظة" else "")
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
                MetricTile("مصادر متصلة", (radar?.sourcesOk ?: 0).toString(), "من " + ar(radar?.sources?.size ?: 0), Modifier.weight(1f))
                MetricTile("موضوع مرصود", (radar?.topicsCount ?: 0).toString(), "نافذة " + ar(radar?.windowHours ?: 24) + " ساعة", Modifier.weight(1f))
                MetricTile("منشور", (radar?.itemsCount ?: 0).toString(), "آخر ٢٤ ساعة", Modifier.weight(1f))
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("حجم الرصد آخر ٢٤ ساعة", "أعلى ساعة " + ar(maxCount))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(110.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        buckets.forEach { b ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((4 + (b.count.toFloat() / maxCount) * 76f).dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (b.count > 0) Gold else MaterialTheme.colorScheme.surfaceVariant),
                            )
                        }
                    }
                    Text(
                        "كل عمود ساعة: من أول ساعة في النافذة (يمين) لآخر ساعة (شمال). الارتفاع بعدد الموضوعات اللي اتحرّكت فيها.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("التنبؤ — الست ساعات الجاية", "احتمالي")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                ar(Math.round(projected * 10.0) / 10.0) + " موضوع متوقع",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Gold,
                            )
                            Text(
                                "متوسط متحرك لآخر ٣ ساعات (" + ar(Math.round(avg * 10.0) / 10.0) + " موضوع/ساعة) × ٦ ساعات",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (trends.isNotEmpty()) {
                        Text("حالات الاتجاه في النافذة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        trends.take(6).forEach { (label, count) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ar(label), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(ar(count) + " موضوع", style = MaterialTheme.typography.labelSmall, color = Gold)
                            }
                        }
                    }
                    Text(
                        "التوقع هنا متوسط متحرك على أرقام الرادار نفسها — مش نموذج تنبؤ ولا حقيقة مؤكدة. " +
                            "بيقول اتجاه الحركة بس، وبيتغيّر مع كل سحب جديد.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (busiest.isNotEmpty()) {
                OutlineCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle("أكثر المصادر إنتاجًا", "آخر ٢٤ ساعة")
                        busiest.forEach { (name, count) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ar(name), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(ar(count) + " منشور", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            OutlineCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("شبكة الرصد", ar(radar?.sources?.size ?: 0) + " مصدر")
                    val sources = radar?.sources ?: emptyList()
                    if (sources.isEmpty()) {
                        Text("لسه مفيش مصادر متحمّلة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        sources.sortedByDescending { it.items24h }.forEach { s ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (s.error == null && s.status == "active") StateColor.done else StateColor.stuck),
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ar(s.name), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        ar(s.platform.ifBlank { "rss" }) + (if (s.error != null) " · خطأ" else ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(ar(s.items24h) + " منشور", style = MaterialTheme.typography.labelSmall, color = Gold)
                            }
                        }
                    }
                    val failed = radar?.sources?.filter { it.error != null } ?: emptyList()
                    if (failed.isNotEmpty()) {
                        Text(
                            "مصادر عليها أخطاء: " + failed.joinToString(" · ") { it.name },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (radar != null) {
                        Text(
                            "ملف الرادار اتولّد " + HomeTime.short(parseIso(radar.generatedAt)) +
                                " · " + ar(radar.sourcesFailed) + " مصدر فاشل من " + ar(radar.sources.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    OutlineCard(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(ar(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(ar(value), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Gold)
            Text(ar(hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
