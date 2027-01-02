package com.commandcenter.nativeapp.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup

// كروت الرئيسية: سطر «الآن»، وحالة التحميل، وحالة الخطأ، وكروت الأرقام.

@Composable
internal fun LoadingCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text("بنحدّث المصادر…", style = MaterialTheme.typography.bodyMedium)
            Text(
                "الأرقام تحت محسوبة من سجل التطبيق وظهرت بالفعل.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ErrorCard(onRefresh: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("تعذر تحديث المصادر", style = MaterialTheme.typography.titleSmall)
            Text(
                "اتأكد من الاتصال بالإنترنت وجرّب تحديث. أرقام التطبيق تحت ظاهرة زي ما هي.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onRefresh) { Text("إعادة المحاولة") }
        }
    }
}

@Composable
internal fun NowStrip(rows: List<NowRow>) {
    if (rows.isEmpty()) return
    val ctx = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            rows.forEachIndexed { index, row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            ar(row.label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            ar(row.text),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            metaLine(row),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val url = row.url
                    if (url != null) {
                        TextButton(onClick = { openUrl(ctx, url) }) { Text("افتح") }
                    }
                }
                if (index != rows.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }
}

internal fun metaLine(row: NowRow): String {
    val parts = mutableListOf<String>()
    if (row.source.isNotEmpty()) parts += row.source
    val ago = HomeTime.ago(row.atMillis)
    if (ago.isNotEmpty()) parts += ago
    val fetched = HomeTime.short(row.fetchedMillis)
    if (fetched.isNotEmpty()) parts += "سحب " + fetched
    // الأرقام في السطر (منذ ٦ ساعة · سحب ٣:٢٧ ص) لازم تطلع عربي-هندي زي باقي الشاشة
    return ar(parts.joinToString(" · "))
}

@Composable
internal fun KpiSection(kpis: List<KpiCard>, columns: Int) {
    if (kpis.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        kpis.chunked(columns).forEach { line ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                line.forEach { card ->
                    Box(modifier = Modifier.weight(1f)) { KpiCardView(card) }
                }
                repeat(columns - line.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun KpiCardView(card: KpiCard) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                ar(card.label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                arGroup(card.value),
                style = MaterialTheme.typography.headlineMedium,
                color = toneColor(card.tone),
            )
            Text(
                ar(card.hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun toneColor(tone: KpiTone): Color = when (tone) {
    KpiTone.GOOD -> MaterialTheme.colorScheme.primary
    KpiTone.BAD -> MaterialTheme.colorScheme.error
    KpiTone.WARN -> MaterialTheme.colorScheme.secondary
    KpiTone.NEUTRAL -> MaterialTheme.colorScheme.onSurface
}

@Composable
internal fun HomeFootnote(state: HomeState) {
    if (state.kpis.isEmpty()) return
    val record = HomeTime.day(state.recordMillis)
    val base = when {
        !state.statsSynced && record.isNotEmpty() -> "أرقام المهام من بذرة أول تشغيل ($record) — لسه ما اتزامنتش مع مخزن المهام"
        !state.statsSynced -> "أرقام المهام من بذرة أول تشغيل — لسه ما اتزامنتش مع مخزن المهام"
        else -> "أرقام المهام من مخزن التطبيق · المشاريع من سجل المشاريع المسجّل"
    }
    val extra = if (state.cachedSources.isNotEmpty()) " · بعض المصادر من نسخة محفوظة" else ""
    Text(
        base + extra,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
