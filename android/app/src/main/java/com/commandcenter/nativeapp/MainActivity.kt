package com.commandcenter.nativeapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.commandcenter.nativeapp.feature.assistant.AssistantScreen
import com.commandcenter.nativeapp.feature.engagement.EngagementScreen
import com.commandcenter.nativeapp.feature.home.HomeScreen
import com.commandcenter.nativeapp.feature.indicators.IndicatorsScreen
import com.commandcenter.nativeapp.feature.intel.IntelScreen
import com.commandcenter.nativeapp.feature.mindmap.MindMapScreen
import com.commandcenter.nativeapp.feature.monitor.MonitorScreen
import com.commandcenter.nativeapp.feature.more.MoreScreen
import com.commandcenter.nativeapp.feature.projects.ProjectsScreen
import com.commandcenter.nativeapp.feature.tasks.TasksScreen
import com.commandcenter.nativeapp.ui.CommandCenterTheme

// ترتيب التابات زي ما المستخدم طلبه. الشريط السفلي بياخد الأساسي بس (٥ أزرار)،
// والباقي بيتفتح من «المزيد»؛ وعلى التابلت الـrail بيعرضهم كلهم.
enum class Tab(val key: String, val label: String, val icon: ImageVector, val primary: Boolean) {
    HOME("home", "الرئيسية", Icons.Filled.Home, true),
    PROJECTS("projects", "المشاريع", Icons.Filled.List, false),
    TASKS("tasks", "المهام", Icons.Filled.Check, true),
    ENGAGEMENT("engagement", "التفاعلات", Icons.Filled.ThumbUp, false),
    MAPS("maps", "الخرائط", Icons.Filled.Share, true),
    INDICATORS("indicators", "المؤشرات", Icons.Filled.Star, false),
    INTEL("intel", "الاستخبارات", Icons.Filled.Search, true),
    MONITOR("monitor", "الرصد", Icons.Filled.Notifications, false),
    // تاب المساعد الصوتي: نفس خادم personal-assistant وقاعدته، مش نسخة تانية.
    ASSISTANT("assistant", "المساعد", Icons.Filled.PlayArrow, false),
    MORE("more", "المزيد", Icons.Filled.MoreVert, true),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // اللقطة الآلية بتفتح تاب معيّن بالاسم: adb shell am start ... -e tab engagement
        val startTab = Tab.entries.firstOrNull { it.key == intent?.getStringExtra("tab") } ?: Tab.HOME
        setContent {
            // الثيم بقى مسؤول عن نفسه: غامق افتراضي، والفاتح اختيار محفوظ (ThemeMode).
            CommandCenterTheme {
                // التطبيق عربي: اتجاه التخطيط من اليمين مهما كانت لغة الجهاز،
                // فالـNavigationRail يقف على اليمين (بداية السطر) مش الشمال.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppShell(startTab)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppShell(startTab: Tab) {
    var tab by remember { mutableStateOf(startTab) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        if (wide) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail {
                    Tab.entries.forEach { t ->
                        NavigationRailItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label) },
                        )
                    }
                }
                Screen(tab, wide, onGo = { next -> tab = next })
            }
        } else {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        Tab.entries.filter { it.primary }.forEach { t ->
                            NavigationBarItem(
                                selected = tab == t,
                                onClick = { tab = t },
                                icon = { Icon(t.icon, contentDescription = t.label) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                },
            ) { inner ->
                Screen(tab, wide, Modifier.padding(inner), onGo = { next -> tab = next })
            }
        }
    }
}

@Composable
private fun Screen(tab: Tab, wide: Boolean, modifier: Modifier = Modifier, onGo: (Tab) -> Unit = {}) {
    when (tab) {
        Tab.HOME -> HomeScreen(wide = wide)
        Tab.PROJECTS -> ProjectsScreen()
        Tab.TASKS -> TasksScreen(wide = wide)
        Tab.ENGAGEMENT -> EngagementScreen()
        Tab.MAPS -> MindMapScreen()
        Tab.INDICATORS -> IndicatorsScreen(wide = wide)
        Tab.INTEL -> IntelScreen(wide = wide)
        Tab.MONITOR -> MonitorScreen()
        Tab.ASSISTANT -> AssistantScreen(wide = wide)
        Tab.MORE -> MoreScreen(onOpenTab = { key -> Tab.entries.firstOrNull { it.key == key }?.let { onGo(it) } })
    }
}
