package com.example.pocketlinux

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
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val linux = Linux(applicationContext)

        setContent {
            var output by remember { mutableStateOf("") }
            var command by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(true) }
            val scope = rememberCoroutineScope()
            val log: (String) -> Unit = { output = (output + it + "\n").takeLast(8000) }

            suspend fun work(block: () -> Unit) {
                busy = true
                withContext(Dispatchers.IO) {
                    try { block() } catch (e: Exception) { log("Error: ${e.message}") }
                }
                busy = false
            }

            LaunchedEffect(Unit) { work { linux.install(log); log("Ready.") } }

            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().imePadding().padding(8.dp)) {
                        Text(
                            output,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState(), reverseScrolling = true)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !busy, onClick = {
                                DesktopService.log = log
                                startForegroundService(android.content.Intent(this@MainActivity, DesktopService::class.java))
                            }) { Text("Start") }
                            Button(onClick = {
                                stopService(android.content.Intent(this@MainActivity, DesktopService::class.java))
                            }) { Text("Stop") }
                        }
                        OutlinedTextField(
                            value = command,
                            onValueChange = { command = it },
                            label = { Text("Command") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = !busy && command.isNotBlank(),
                            onClick = {
                                val c = command
                                command = ""
                                scope.launch {
                                    work {
                                        log("$ $c")
                                        log("exit=${linux.run(c, log)}")
                                    }
                                }
                            }
                        ) { Text(if (busy) "Running..." else "Run") }
                    }
                }
            }
        }
    }
}