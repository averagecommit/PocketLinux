package io.github.yourname.pocketlinux // change to your package name

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

enum class Mode { SYSTEM, LIGHT, DARK }
enum class Style { APP, MATERIAL_YOU, MONOCHROME }
data class ThemeSettings(val mode: Mode, val style: Style, val pureBlack: Boolean)

fun loadTheme(context: Context): ThemeSettings {
    val p = context.getSharedPreferences("theme", Context.MODE_PRIVATE)
    return ThemeSettings(
        Mode.entries[p.getInt("mode", 0)],
        Style.entries[p.getInt("style", 0)],
        p.getBoolean("black", false)
    )
}

fun saveTheme(context: Context, t: ThemeSettings) {
    context.getSharedPreferences("theme", Context.MODE_PRIVATE).edit()
        .putInt("mode", t.mode.ordinal)
        .putInt("style", t.style.ordinal)
        .putBoolean("black", t.pureBlack)
        .apply()
}

@Composable
fun AppTheme(settings: ThemeSettings, content: @Composable () -> Unit) {
    val dark = when (settings.mode) {
        Mode.SYSTEM -> isSystemInDarkTheme()
        Mode.LIGHT -> false
        Mode.DARK -> true
    }
    val context = LocalContext.current
    var colors = when {
        settings.style == Style.MONOCHROME -> monochrome(dark)
        settings.style == Style.MATERIAL_YOU && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFF7DD3A7), onPrimary = Color(0xFF00391F),
            secondaryContainer = Color(0xFF1F4D38), onSecondaryContainer = Color(0xFFC2F1D7))
        else -> lightColorScheme(primary = Color(0xFF146C48), onPrimary = Color.White,
            secondaryContainer = Color(0xFFCDEEDC), onSecondaryContainer = Color(0xFF002112))
    }
    if (dark && settings.pureBlack) {
        colors = colors.copy(background = Color.Black, surface = Color.Black)
    }

    val view = LocalView.current
    SideEffect {
        val window = (view.context as Activity).window
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = colors, content = content)
}

private fun monochrome(dark: Boolean): ColorScheme =
    if (dark) darkColorScheme(
        primary = Color(0xFFE6E6E6), onPrimary = Color(0xFF1A1A1A),
        secondaryContainer = Color(0xFF444444), onSecondaryContainer = Color.White,
        background = Color(0xFF121212), surface = Color(0xFF121212)
    ) else lightColorScheme(
        primary = Color(0xFF222222), onPrimary = Color.White,
        secondaryContainer = Color(0xFFD9D9D9), onSecondaryContainer = Color.Black,
        background = Color(0xFFFAFAFA), surface = Color(0xFFFAFAFA)
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeButton(settings: ThemeSettings, onChange: (ThemeSettings) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FilledTonalIconButton(onClick = { open = true }) { Text("🎨", fontSize = 18.sp) }

    if (!open) return
    ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Theme", style = MaterialTheme.typography.headlineSmall)

            Text("Theme mode", style = MaterialTheme.typography.titleMedium)
            Choices(
                listOf("📱" to "System", "☀️" to "Light", "🌙" to "Dark"),
                settings.mode.ordinal
            ) { onChange(settings.copy(mode = Mode.entries[it])) }

            Text("Color style", style = MaterialTheme.typography.titleMedium)
            val styles = mutableListOf("🐧" to "Pocket", "✨" to "Material You", "◐" to "Mono")
            Choices(styles, settings.style.ordinal) { onChange(settings.copy(style = Style.entries[it])) }
            if (Build.VERSION.SDK_INT < 31) {
                Text("Material You needs Android 12 or newer.", style = MaterialTheme.typography.bodySmall)
            }

            Card {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pure Black", style = MaterialTheme.typography.titleMedium)
                        Text("True black backgrounds in dark mode", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(settings.pureBlack, { onChange(settings.copy(pureBlack = it)) })
                }
            }
        }
    }
}

@Composable
private fun Choices(items: List<Pair<String, String>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            val outer = 40.dp
            val inner = 8.dp
            // selected is a pill; the others are round only on the outer edges
            val shape = if (on) RoundedCornerShape(outer) else RoundedCornerShape(
                topStart = if (i == 0) outer else inner,
                bottomStart = if (i == 0) outer else inner,
                topEnd = if (i == items.lastIndex) outer else inner,
                bottomEnd = if (i == items.lastIndex) outer else inner
            )
            Surface(
                onClick = { onSelect(i) },
                shape = shape,
                color = if (on) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    if (on) 2.dp else 1.dp,
                    if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.weight(1f).height(92.dp)
            ) {
                Column(
                    Modifier.padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(icon, fontSize = 22.sp)
                    Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
