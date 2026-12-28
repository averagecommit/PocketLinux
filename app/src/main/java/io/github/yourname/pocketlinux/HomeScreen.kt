package io.github.yourname.pocketlinux // change to your package name

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(
    theme: ThemeSettings,
    onTheme: (ThemeSettings) -> Unit,
    ready: Boolean,
    running: Boolean,
    busy: Boolean,
    stage: String,
    output: String,
    onSetup: () -> Unit,
    onLaunch: () -> Unit,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val freeGb = remember(busy) { context.filesDir.usableSpace / 1_000_000_000.0 }
    val percent = stage.removePrefix("Downloading: ").removeSuffix("%").toIntOrNull()

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.textimage_nobg),
                contentDescription = "PocketLinux",
                alignment = Alignment.CenterStart,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                modifier = Modifier.weight(1f).height(48.dp)
            )
            ThemeButton(theme, onTheme)
            Box {
                IconButton(onClick = { menu = true }) { Text("⋮", fontSize = 24.sp) }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Repair") }, enabled = !busy,
                        onClick = { menu = false; onSetup() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Linux") }, enabled = !busy,
                        onClick = { menu = false; confirm = true }
                    )
                }
            }
        }
        DistroPicker(enabled = !busy && !running)
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val title = when {
                    busy -> "Working…"
                    running -> "Running"
                    ready -> "Ready"
                    else -> "Not installed"
                }
                Text(title, style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary)
                Text("${Linux(context).distro.label} · XFCE · %.1f GB free".format(freeGb))
                if (stage.isNotEmpty()) Text(stage, style = MaterialTheme.typography.bodyMedium)
                if (busy) {
                    if (percent != null) {
                        LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Text("Keep the app open.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Button(
            onClick = when {
                !ready -> onSetup
                running -> onOpen
                else -> onLaunch
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
            Text(
                when {
                    !ready -> "Set up Linux"
                    running -> "Open desktop"
                    else -> "Launch Linux"
                },
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (running) {
            OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
        }
        if (ready) {
            FilledTonalButton(
                onClick = {
                    context.startActivity(android.content.Intent(context, TerminalActivity::class.java))
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Terminal") }
        }
        TextButton(onClick = { details = !details }) {
            Text(if (details) "Hide details" else "Show details")
        }
        if (details) {
            Text(
                output,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(rememberScrollState(), reverseScrolling = true)
            )
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete Linux?") },
        text = { Text("All files and apps inside Linux will be erased.") },
        confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
    )
}
