package com.commandcenter.nativeapp.feature.projects

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.ui.LocalDarkTheme
import com.commandcenter.nativeapp.feature.projects.data.PJ_ACTIVE
import com.commandcenter.nativeapp.feature.projects.data.PJ_CLOSED
import com.commandcenter.nativeapp.feature.projects.data.PJ_HOLD
import com.commandcenter.nativeapp.feature.projects.data.PJ_IDLE
import com.commandcenter.nativeapp.feature.projects.data.PJ_PAUSED
import com.commandcenter.nativeapp.feature.projects.data.ST_CANCELLED
import com.commandcenter.nativeapp.feature.projects.data.ST_DECISION
import com.commandcenter.nativeapp.feature.projects.data.ST_DOING
import com.commandcenter.nativeapp.feature.projects.data.ST_DONE
import com.commandcenter.nativeapp.feature.projects.data.ST_OPEN
import com.commandcenter.nativeapp.feature.projects.data.ST_STUCK
import com.commandcenter.nativeapp.feature.projects.data.ST_UNSURE

// الشاشات دي عربية بالكامل، فاتجاهها من اليمين للشمال مهما كانت لغة الجهاز.
@Composable
fun Rtl(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { content() }
}

enum class Tone { GOOD, INFO, WARN, BAD, MUTED }

fun toneForProject(status: String): Tone = when (status) {
    PJ_ACTIVE -> Tone.GOOD
    PJ_PAUSED -> Tone.WARN
    PJ_HOLD -> Tone.WARN
    PJ_IDLE -> Tone.MUTED
    PJ_CLOSED -> Tone.MUTED
    else -> Tone.MUTED
}

fun toneForTask(status: String): Tone = when (status) {
    ST_DONE -> Tone.GOOD
    ST_DOING, ST_OPEN -> Tone.INFO
    ST_DECISION, ST_STUCK -> Tone.WARN
    ST_CANCELLED -> Tone.BAD
    ST_UNSURE -> Tone.MUTED
    else -> Tone.MUTED
}

@Composable
private fun toneColors(tone: Tone): Pair<Color, Color> {
    val dark = LocalDarkTheme.current
    return when (tone) {
        Tone.GOOD -> if (dark) Color(0xFF9BE8A8) to Color(0xFF16351D) else Color(0xFF17601F) to Color(0xFFDCF2DE)
        Tone.INFO -> if (dark) Color(0xFF9BD8F5) to Color(0xFF0E2E3F) else Color(0xFF0B4F71) to Color(0xFFDCEEF9)
        Tone.WARN -> if (dark) Color(0xFFF3D48A) to Color(0xFF3A2C08) else Color(0xFF6B4B00) to Color(0xFFFBEFC8)
        Tone.BAD -> if (dark) Color(0xFFF2A9A9) to Color(0xFF3A1414) else Color(0xFF7A1C1C) to Color(0xFFFADCDC)
        Tone.MUTED -> if (dark) Color(0xFFC6CBD6) to Color(0xFF23262E) else Color(0xFF3C4250) to Color(0xFFE9ECF2)
    }
}

@Composable
fun StatusPill(text: String, tone: Tone) {
    val (fg, bg) = toneColors(tone)
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    // الفلاتر بتتلف على أكتر من سطر بدل ما تتقطع عند حد الشاشة على الموبايل
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (label, count) ->
            FilterChip(
                selected = label == selected,
                onClick = { onSelect(label) },
                label = { Text(if (count.isBlank()) label else label + " " + count) },
            )
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector?,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    footnote: String? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
        // تفاصيل تقنية صغيرة تحت، مش في وش المستخدم
        if (!footnote.isNullOrBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = footnote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, trailing: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun OutlineCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.material3.Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = { content() },
    )
}
