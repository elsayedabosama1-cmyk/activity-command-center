package com.commandcenter.nativeapp.feature.more

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.commandcenter.nativeapp.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.feature.projects.OutlineCard
import com.commandcenter.nativeapp.feature.projects.Rtl
import com.commandcenter.nativeapp.ui.ThemePref
import com.commandcenter.nativeapp.ui.ar
import com.commandcenter.nativeapp.ui.arGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// شاشة «المزيد»: المظهر، المساعدة والدعم بالبريد، فحص التحديثات، سياسة الخصوصية، ورقم الإصدار.
// كل بند هنا بيفتح حاجة حقيقية: بريد فعلي، صفحة سياسة منشورة، وفحص على آخر إصدار على GitHub.

private const val SUPPORT_EMAIL = "elsayed.app.support@gmail.com"
private const val POLICY_URL = "https://elsayed-app-support.github.io/policies/activity-command-center.html"
private const val RELEASES_API =
    "https://api.github.com/repos/elsayedabosama2/activity-command-center/releases/latest"

@Composable
fun MoreScreen(onOpenTab: (String) -> Unit = {}, onOpenExtra: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    var dark by remember { mutableStateOf(ThemePref.isDark(ctx)) }
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var checkLine by remember { mutableStateOf<String?>(null) }

    val versionName = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    }
    val versionCode = remember {
        runCatching {
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        }.getOrDefault(0L)
    }

    fun openMail() {
        try {
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + SUPPORT_EMAIL))
            i.putExtra(Intent.EXTRA_SUBJECT, "دعم — مركز القيادة الإعلامي " + versionName)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (_: Exception) {
        }
    }

    fun openPolicy() {
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(POLICY_URL))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (_: Exception) {
        }
    }

    fun checkNow() {
        if (checking) return
        checking = true
        checkLine = "بنفحص…"
        scope.launch {
            val result = runCatching {
                val body = withContext(Dispatchers.IO) { httpGet(RELEASES_API) }
                val rel = JSONObject(body)
                val tag = rel.optString("tag_name", "")
                val fromTag = Regex("vc(\\d+)", RegexOption.IGNORE_CASE)
                    .find(tag)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val fromBody = Regex("versionCode[^0-9]{0,12}(\\d+)", RegexOption.IGNORE_CASE)
                    .find(rel.optString("body", ""))?.groupValues?.getOrNull(1)?.toIntOrNull()
                val latest = fromTag ?: fromBody ?: 0
                if (latest > versionCode) "فيه نسخة أحدث منشورة: " + tag else "إنت على آخر نسخة منشورة."
            }.getOrElse { "تعذر الفحص دلوقتي — اتأكد من الإنترنت وجرّب تاني." }
            checkLine = result
            checking = false
        }
    }

    Rtl {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "المزيد",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            // الشاشات اللي مش في الشريط السفلي: كلها موجودة وبتتفتح من هنا،
            // عشان الشريط يفضل ٥ أزرار مقروءة على الموبايل.
            OutlineCard {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "شاشات التطبيق",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    listOf(
                        "projects" to "المشاريع",
                        "engagement" to "التفاعلات",
                        "indicators" to "المؤشرات والأرقام",
                        "monitor" to "الرصد والتنبؤ",
                        "assistant" to "المساعد",
                    ).forEach { (key, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTab(key) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text("‹", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // وحدات زيادة من نسخة الويب، بتتفتح كشاشة كاملة وترجع منها.
            OutlineCard {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "وحدات إضافية",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    listOf(
                        "videos" to "الفيديوهات",
                        "repos" to "المستودعات",
                        "audit" to "التدقيق اليومي",
                    ).forEach { (key, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenExtra(key) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text("‹", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            OutlineCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            dark = !dark
                            ThemePref.setDark(ctx, dark)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "المظهر الغامق",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "الغامق هو الافتراضي. لو قفلته يفضل فاتح على الجهاز ده بعد إعادة التشغيل.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = dark,
                        onCheckedChange = {
                            dark = it
                            ThemePref.setDark(ctx, it)
                        },
                    )
                }
            }

            MoreSection(
                title = "المساعدة والدعم",
                body = "لو عندك مشكلة أو سؤال في التطبيق، ابعت على البريد ده وهو بيوصل مباشرة للدعم.",
                action = "افتح البريد: " + SUPPORT_EMAIL,
                onClick = { openMail() },
            )

            OutlineCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "فحص التحديثات",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "بيقرأ آخر إصدار منشور على GitHub ويقارنه بالنسخة اللي على الجهاز.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val line = checkLine
                    if (line != null) {
                        Text(
                            text = ar(line),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    TextButton(onClick = { checkNow() }, enabled = !checking) {
                        Text(if (checking) "بيبحث…" else "افحص دلوقتي")
                    }
                }
            }

            MoreSection(
                title = "سياسة الخصوصية",
                body = "السياسة الكاملة منشورة على الويب، وبتغطي الصلاحيات والبيانات المحفوظة على الجهاز.",
                action = "افتح سياسة الخصوصية",
                onClick = { openPolicy() },
            )

            OutlineCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "الإصدار الحالي",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = ar(versionName) + " (" + arGroup(versionCode) + ")",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "ده رقم النسخة اللي على الجهاز. أي نسخة أحدث بتظهر في «فحص التحديثات».",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlineCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "عن التطبيق",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Image(
                        painter = painterResource(R.drawable.logo_full),
                        contentDescription = "شعار مركز القيادة الإعلامي",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.Fit,
                    )
                    Text(
                        text = "مركز القيادة الإعلامي",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "متابعة المشاريع والمهام والتفاعلات. كل رقم معروض مصدره ووقت سحبه ظاهرين معاه، ومفيش رقم بيتقالد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun MoreSection(
    title: String,
    body: String,
    action: String,
    onClick: () -> Unit,
) {
    OutlineCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = action,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun httpGet(url: String): String {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 12000
        readTimeout = 12000
        requestMethod = "GET"
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "command-center-native")
    }
    try {
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("HTTP " + code)
        return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}
