package io.github.averagecommit.pocketlinux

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
            var theme by remember { mutableStateOf(loadTheme(this@MainActivity)) }
            var output by remember { mutableStateOf("") }
            var stage by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var ready by remember { mutableStateOf(linux.isReady) }
            val scope = rememberCoroutineScope()
            val service = Intent(this, DesktopService::class.java)
            val stages = listOf("Finding", "Downloading", "Extracting", "Installing the",
                "Setup complete", "Deleted", "Error", "No internet")
            val log: (String) -> Unit = { line ->
                output = (output + line + "\n").takeLast(8000)
                if (stages.any { line.startsWith(it) }) stage = line
            }

            fun work(block: () -> Unit, then: () -> Unit = {}) {
                scope.launch {
                    busy = true
                    stage = ""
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

            AppTheme(theme) {
                Surface(Modifier.fillMaxSize()) {
                    HomeScreen(
                        theme = theme,
                        onTheme = { theme = it; saveTheme(this@MainActivity, it) },
                        ready = ready,
                        running = DesktopService.running,
                        busy = busy,
                        stage = stage,
                        output = output,
                        onSetup = { work({ linux.setup(log) }) },
                        onLaunch = {
                            DesktopService.log = log
                            startForegroundService(service)
                            work({ waitForDesktop() }) { openDesktop() }
                        },
                        onOpen = { openDesktop() },
                        onStop = { stopService(service) },
                        onDelete = {
                            stopService(service)
                            work({ linux.delete(); log("Deleted.") })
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