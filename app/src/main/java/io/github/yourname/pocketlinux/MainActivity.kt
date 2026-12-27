package io.github.yourname.pocketlinux

import android.app.ActivityOptions
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val linux = Linux(applicationContext)

        setContent {
            var output by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var ready by remember { mutableStateOf(linux.isReady) }
            var confirmDelete by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val log: (String) -> Unit = { output = (output + it + "\n").takeLast(8000) }
            val service = Intent(this, DesktopService::class.java)

            fun work(block: () -> Unit, then: () -> Unit = {}) {
                scope.launch {
                    busy = true
                    val ok = withContext(Dispatchers.IO) {
                        try {
                            block()
                            true
                        } catch (e: java.net.UnknownHostException) {
                            log("No internet connection.")
                            false
                        } catch (e: Exception) {
                            log("Error: ${e.message}")
                            false
                        }
                    }
                    ready = linux.isReady
                    busy = false
                    if (ok) then()
                }
            }

            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(16.dp)) {
                        Text(
                            output,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState(), reverseScrolling = true)
                        )
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

                        if (!ready) {
                            Button(
                                enabled = !busy,
                                onClick = { work({ linux.setup(log) }) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Set up Linux") }
                        } else {
                            Button(
                                enabled = !busy,
                                onClick = {
                                    DesktopService.log = log
                                    startForegroundService(service)
                                    work({ waitForDesktop() }) { openDesktop() }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Launch Linux") }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { stopService(service) }) { Text("Stop") }
                            TextButton(enabled = !busy, onClick = { work({ linux.setup(log) }) }) {
                                Text("Repair")
                            }
                            TextButton(enabled = !busy, onClick = { confirmDelete = true }) {
                                Text("Delete Linux")
                            }
                        }
                    }

                    if (confirmDelete) AlertDialog(
                        onDismissRequest = { confirmDelete = false },
                        title = { Text("Delete Linux?") },
                        text = { Text("All files and apps inside Linux will be erased.") },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmDelete = false
                                stopService(service)
                                work({ linux.delete(); log("Deleted.") })
                            }) { Text("Delete") }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
                        }
                    )
                }
            }
        }
    }

    private fun waitForDesktop() {
        repeat(60) {
            try {
                java.net.Socket("127.0.0.1", 6080).close()
                return
            } catch (e: java.io.IOException) {
                Thread.sleep(1000)
            }
        }
        error("Desktop did not start.")
    }

    private fun openDesktop() {
        val intent = Intent(this, DesktopActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val screen = getSystemService(DisplayManager::class.java)
            .getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull()
        try {
            val options = ActivityOptions.makeBasic()
            screen?.let { options.launchDisplayId = it.displayId }
            startActivity(intent, options.toBundle())
        } catch (e: Exception) {
            startActivity(intent)
        }
    }
}