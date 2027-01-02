package com.commandcenter.nativeapp.feature.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.commandcenter.nativeapp.data.SYNC_INTERVAL_MS
import kotlinx.coroutines.delay

// الرئيسية: شريط «الآن» فوق، وتحته أرقام التطبيق. الأرقام من سجل التطبيق نفسه،
// وسطور «الآن» من المصادر الحية بس — مفيش سطر بيتقالد ومفيش رقم بيتزرع.
@Composable
fun HomeScreen(wide: Boolean) {
    val ctx = LocalContext.current
    var state by remember { mutableStateOf(HomeState()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // مزامنة فورية عند فتح التطبيق أو الرجوع له من الخلفية، وبعدها كل ٥ دقايق.
    // repeatOnLifecycle بيوقف الحلقة لما التطبيق يروح للخلفية، فمفيش سحب وهو مقفول.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                state = state.copy(loading = true)
                state = HomeFeed.load(ctx)
                delay(SYNC_INTERVAL_MS)
            }
        }
    }

    // السحب للتحديث أو زرار «تحديث»: مزامنة فورية.
    LaunchedEffect(refreshKey) {
        if (refreshKey > 0) {
            state = state.copy(loading = true)
            state = HomeFeed.load(ctx)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // موبايل: عمودين. تابلت: تلاتة. شاشة عريضة: أربعة.
            val columns = when {
                maxWidth < 600.dp -> 2
                maxWidth < 900.dp -> if (wide) 3 else 3
                else -> 4
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HomeHeader(state = state, onRefresh = { refreshKey += 1 })
                NowSection(state = state, onRefresh = { refreshKey += 1 })
                KpiSection(kpis = state.kpis, columns = columns)
                HomeFootnote(state = state)
            }
        }
    }
}

@Composable
private fun HomeHeader(state: HomeState, onRefresh: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "الرئيسية",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                statusLine(state),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onRefresh, enabled = !state.loading) {
            Text(if (state.loading) "بيحدّث…" else "تحديث")
        }
    }
}

private fun statusLine(state: HomeState): String = when {
    state.loading -> "بنحدّث المصادر…"
    state.failedSources.isNotEmpty() -> "بيانات محفوظة — تعذر تحديث " + state.failedSources.joinToString("، ")
    state.refreshedAt > 0L -> "المصادر متصلة · آخر سحب " + HomeTime.short(state.refreshedAt)
    else -> "المصادر متصلة"
}

@Composable
private fun NowSection(state: HomeState, onRefresh: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "الآن",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        when {
            state.rows.isNotEmpty() -> NowStrip(state.rows)
            state.loading -> LoadingCard()
            else -> ErrorCard(onRefresh = onRefresh)
        }
    }
}

internal fun openUrl(ctx: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    } catch (_: Exception) {
    }
}
