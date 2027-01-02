package com.commandcenter.nativeapp.feature.update

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.ui.ar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// واجهة التحديث: نافذة واحدة عند الفتح + كارت الفحص اليدوي في «المزيد».
// الزر بينزّل الـAPK جوه التطبيق وبعدها بيفتح شاشة التثبيت — مفيش نزول يدوي.

private enum class Phase { CONFIRM, PERMISSION, DOWNLOADING, FAILED }

@Composable
fun UpdateDialog(ctx: Context, info: UpdateInfo, onDismiss: () -> Unit, onSkip: () -> Unit) {
    var phase by remember { mutableStateOf(Phase.CONFIRM) }
    var downloadId by remember { mutableStateOf(-1L) }
    val scope = rememberCoroutineScope()

    // متابعة التنزيل لحد ما يخلص، وبعدها فتح شاشة التثبيت
    LaunchedEffect(downloadId) {
        if (downloadId < 0) return@LaunchedEffect
        while (true) {
            val (done, file) = withContext(Dispatchers.IO) { UpdateInstaller.status(ctx, downloadId, info) }
            if (done && file != null) {
                UpdateInstaller.install(ctx, info)
                onDismiss()
                break
            }
            delay(800)
        }
    }

    fun startDownload() {
        if (!UpdateInstaller.canInstall(ctx)) {
            UpdateInstaller.openInstallPermission(ctx)
            phase = Phase.PERMISSION
            return
        }
        phase = Phase.DOWNLOADING
        scope.launch {
            downloadId = withContext(Dispatchers.IO) { UpdateInstaller.download(ctx, info) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فيه تحديث جديد", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "الإصدار " + ar(info.versionName) + " نزل. تقدر تنزّله وتثبّته من هنا من غير ما تنزل ملف بنفسك.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                when (phase) {
                    Phase.DOWNLOADING -> Text("بننزّل التحديث… سيب التطبيق مفتوح لحظة.", style = MaterialTheme.typography.bodySmall)
                    Phase.PERMISSION -> Text(
                        "محتاج تسمح للتطبيق إنه يثبّت تطبيقات. لما ترجع اضغط «نزّل وثبّت» تاني.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Phase.FAILED -> Text(
                        "التنزيل مكملش. جرّب تاني بعد شوية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Phase.CONFIRM -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = phase != Phase.DOWNLOADING,
                onClick = { startDownload() },
            ) { Text(if (phase == Phase.PERMISSION || phase == Phase.FAILED) "جرّب تاني" else "نزّل وثبّت") }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text("مش دلوقتي") }
        },
    )
}

// كارت «فحص التحديثات» في «المزيد»: فحص يدوي + نفس التنزيل والتثبيت.
@Composable
fun UpdateSection() {
    val ctx = LocalContext.current
    var checking by remember { mutableStateOf(false) }
    var line by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<UpdateInfo?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val current = remember { UpdateChecker.currentVersionName(ctx) }

    OutlineCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("فحص التحديثات", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "التطبيق بيقرا آخر إصدار منشور على GitHub ويقارنه بالنسخة اللي على الجهاز. الفحص التلقائي بيحصل مرة كل ٦ ساعات.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "النسخة اللي على الجهاز: " + ar(current),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            line?.let {
                Text(ar(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            TextButton(
                enabled = !checking,
                onClick = {
                    checking = true
                    line = "بنفحص…"
                },
            ) { Text(if (checking) "بيبحث…" else "افحص دلوقتي") }

            if (checking) {
                LaunchedEffect(Unit) {
                    val info = withContext(Dispatchers.IO) {
                        runCatching { UpdateChecker.check(ctx, force = true) }.getOrNull()
                    }
                    checking = false
                    if (info == null) {
                        found = null
                        line = "إنت على آخر نسخة منشورة، أو مفيش اتصال دلوقتي."
                    } else {
                        UpdateChecker.clearSkip(ctx)
                        found = info
                        line = "فيه إصدار أحدث: " + info.versionName
                    }
                }
            }

            found?.let { info ->
                TextButton(onClick = { showDialog = true }) { Text("نزّل وثبّت " + ar(info.versionName)) }
                if (showDialog) {
                    UpdateDialog(
                        ctx = ctx,
                        info = info,
                        onDismiss = { showDialog = false },
                        onSkip = { showDialog = false },
                    )
                }
            }
        }
    }
}
