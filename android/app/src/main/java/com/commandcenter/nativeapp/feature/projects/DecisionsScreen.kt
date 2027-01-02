package com.commandcenter.nativeapp.feature.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.feature.projects.data.WorkState
import com.commandcenter.nativeapp.feature.projects.data.awaitsDecision
import com.commandcenter.nativeapp.ui.arGroup

// «تحتاج قرارك»: اسم المشروع وحالته بس. مفيش أي كود داخلي في الشاشة دي.
@Composable
fun DecisionsScreen(state: WorkState, onBack: () -> Unit) {
    val waiting = state.projects.filter { it.awaitsDecision(state.tasks) }

    Column(modifier = Modifier.fillMaxSize()) {
        BackRow(title = "تحتاج قرارك", onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = if (waiting.isEmpty()) {
                    "مفيش حاجة مستنية قرارك دلوقتي."
                } else {
                    arGroup(waiting.size.toLong()) + " مشاريع واقفة على قرارك"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "دي المشاريع اللي خطوتها الجاية محتاجة رأيك قبل ما تتحرك.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        if (waiting.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Check,
                title = "مفيش حاجة مستنية قرارك",
                body = "كل المشاريع المفتوحة ماشية من غير ما تحتاج منك حاجة. لما مشروع يوقف على رأيك، هيتكتب هنا باسمه وحالته.",
                actionLabel = "ارجع للمشاريع",
                onAction = onBack,
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(waiting, key = { it.id }) { p ->
                    OutlineCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = p.name,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusPill(p.status, toneForProject(p.status))
                        }
                    }
                }
            }
        }
    }
}
