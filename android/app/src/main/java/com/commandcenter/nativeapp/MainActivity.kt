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
import com.commandcenter.nativeapp.feature.engagement.EngagementScreen
import com.commandcenter.nativeapp.feature.home.HomeScreen
import com.commandcenter.nativeapp.feature.more.MoreScreen
import com.commandcenter.nativeapp.feature.projects.ProjectsScreen
import com.commandcenter.nativeapp.feature.tasks.TasksScreen
import com.commandcenter.nativeapp.ui.CommandCenterTheme

enum class Tab(val key: String, val label: String, val icon: ImageVector) {
    HOME("home", "الرئيسية", Icons.Filled.Home),
    PROJECTS("projects", "المشاريع", Icons.Filled.List),
    TASKS("tasks", "المهام", Icons.Filled.Check),
    ENGAGEMENT("engagement", "التفاعلات", Icons.Filled.ThumbUp),
    MORE("more", "المزيد", Icons.Filled.MoreVert),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // اللقطة الآلية بتفتح تاب معيّن بالاسم: adb shell am start ... -e tab engagement
        val startTab = Tab.entries.firstOrNull { it.key == intent?.getStringExtra("tab") } ?: Tab.HOME
        val prefs = getSharedPreferences("cc_settings", MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(prefs.getBoolean("dark_theme", true)) }
            CommandCenterTheme(dark = dark) {
                // التطبيق عربي: اتجاه التخطيط من اليمين مهما كانت لغة الجهاز،
                // فالـNavigationRail يقف على اليمين (بداية السطر) مش الشمال.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppShell(
                            startTab = startTab,
                            darkTheme = dark,
                            onDarkThemeChange = { on ->
                                dark = on
                                prefs.edit().putBoolean("dark_theme", on).apply()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppShell(startTab: Tab, darkTheme: Boolean, onDarkThemeChange: (Boolean) -> Unit) {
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
                Screen(tab, wide, darkTheme, onDarkThemeChange)
            }
        } else {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        Tab.entries.forEach { t ->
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
                Screen(tab, wide, darkTheme, onDarkThemeChange, Modifier.padding(inner))
            }
        }
    }
}

@Composable
private fun Screen(tab: Tab, wide: Boolean, darkTheme: Boolean, onDarkThemeChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    when (tab) {
        Tab.HOME -> HomeScreen(wide = wide)
        Tab.PROJECTS -> ProjectsScreen()
        Tab.TASKS -> TasksScreen()
        Tab.ENGAGEMENT -> EngagementScreen()
        Tab.MORE -> MoreScreen(darkTheme, onDarkThemeChange)
    }
}
