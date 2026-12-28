package io.github.yourname.pocketlinux // change to your package name

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class Distro(val id: String, val label: String) {
    UBUNTU("ubuntu", "Ubuntu 24.04"),
    DEBIAN("debian", "Debian 13")
}

// Pinned official Debian slim image (arm64) and its SHA-256
const val DEBIAN_URL = "https://github.com/debuerreotype/docker-debian-artifacts/raw/" +
    "cf1f4a45447842b45e9952e0f018ae734a7341c7/trixie/slim/oci/blobs/rootfs.tar.gz"
const val DEBIAN_HASH = "bbeda6b4abb749f743f4547ef5a28070a14de8caef211daa5afb78d5b5fa21ba"
const val TTYD_URL = "https://github.com/tsl0922/ttyd/releases/download/1.7.7/ttyd.aarch64"

@Composable
fun DistroPicker(enabled: Boolean) {
    val context = LocalContext.current
    val linux = Linux(context.applicationContext)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Distro.entries.forEach { d ->
            FilterChip(
                selected = linux.distro == d,
                enabled = enabled,
                label = { Text(d.label) },
                onClick = {
                    if (linux.distro != d) {
                        context.stopService(Intent(context, DesktopService::class.java))
                        linux.stopTerminal()
                        linux.distro = d
                        (context as Activity).recreate()
                    }
                }
            )
        }
    }
}
