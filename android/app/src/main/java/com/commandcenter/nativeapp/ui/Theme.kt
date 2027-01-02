package com.commandcenter.nativeapp.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4FC3F7),
    onPrimary = Color(0xFF04121A),
    secondary = Color(0xFFB388FF),
    background = Color(0xFF08090B),
    onBackground = Color(0xFFEDEFF5),
    surface = Color(0xFF12141A),
    onSurface = Color(0xFFEDEFF5),
    surfaceVariant = Color(0xFF1A1D25),
    onSurfaceVariant = Color(0xFFB9C0CE),
    outlineVariant = Color(0xFF262A33),
    error = Color(0xFFFFB4AB),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6E99),
    secondary = Color(0xFF6A3FD1),
)

// الشاشات بتعرف من هنا إذا كان المظهر غامق أو فاتح، عشان ألوان الحالات تتبع التطبيق
// مش ثيم الجهاز.
val LocalDarkTheme = staticCompositionLocalOf { true }

// المظهر الغامق هو الافتراضي دايمًا، مش تابع لثيم الجهاز.
// الفاتح اختيار صريح من «المزيد» وبيتحفظ على الجهاز ويفضل بعد إعادة التشغيل.
object ThemePref {

    private const val PREFS = "cc_theme"
    private const val KEY = "mode"
    private const val DARK = "dark"
    private const val LIGHT = "light"

    private val _dark = MutableStateFlow(true)
    val dark: StateFlow<Boolean> = _dark

    fun load(ctx: Context) {
        _dark.value = prefs(ctx).getString(KEY, DARK) != LIGHT
    }

    fun isDark(ctx: Context): Boolean = prefs(ctx).getString(KEY, DARK) != LIGHT

    fun setDark(ctx: Context, dark: Boolean) {
        prefs(ctx).edit().putString(KEY, if (dark) DARK else LIGHT).apply()
        _dark.value = dark
    }

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

@Composable
fun CommandCenterTheme(dark: Boolean? = null, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { ThemePref.load(ctx) }
    val stored by ThemePref.dark.collectAsStateWithLifecycle()
    val effective = dark ?: stored
    CompositionLocalProvider(LocalDarkTheme provides effective) {
        MaterialTheme(colorScheme = if (effective) DarkColors else LightColors, content = content)
    }
}
