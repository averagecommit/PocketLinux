package com.example.pocketlinux

import android.content.Context
import java.io.File
import java.net.URL
import java.security.SecureRandom

private const val ROOTFS_URL =
    "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"

class Linux(private val context: Context) {
    private val libDir = context.applicationInfo.nativeLibraryDir
    private val rootfs = File(context.filesDir, "ubuntu")
    private val marker = File(context.filesDir, "ubuntu.installed")

    private fun proot(args: List<String>): Pair<Int, String> {
        val tmp = File(context.filesDir, "tmp").apply { mkdirs() }
        val pb = ProcessBuilder(listOf("$libDir/libproot.so") + args)
        pb.redirectErrorStream(true)
        pb.environment()["PROOT_LOADER"] = "$libDir/libproot-loader.so"
        pb.environment()["PROOT_TMP_DIR"] = tmp.path
        pb.environment()["LD_LIBRARY_PATH"] = libDir
        val p = pb.start()
        val text = p.inputStream.bufferedReader().readText()
        return p.waitFor() to text
    }

    fun install(log: (String) -> Unit) {
        if (marker.exists()) return
        val archive = File(context.cacheDir, "rootfs.tar.gz")

        log("Downloading Ubuntu...")
        URL(ROOTFS_URL).openStream().use { input ->
            archive.outputStream().use { input.copyTo(it) }
        }

        log("Extracting...")
        rootfs.deleteRecursively()
        rootfs.mkdirs()
        val (code, out) = proot(listOf(
            "--link2symlink", "/system/bin/tar",
            "-xzf", archive.path, "-C", rootfs.path, "--exclude=dev"
        ))
        if (!File(rootfs, "usr/bin/env").exists()) error("Extract failed ($code):\n$out")

        File(rootfs, "dev").mkdirs()
        File(rootfs, "etc/resolv.conf").apply { delete() }.writeText("nameserver 8.8.8.8\n")
        File(rootfs, "etc/apt/apt.conf.d/99proot").writeText("APT::Sandbox::User \"root\";\n")
        archive.delete()
        marker.createNewFile()
    }

    private var desktop: Process? = null

    private fun start(command: String): Process {
        val tmp = File(context.filesDir, "tmp").apply { mkdirs() }
        val pb = ProcessBuilder(
            "$libDir/libproot.so",
            "--kill-on-exit", "--link2symlink", "-0",
            "-r", rootfs.path,
            "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-w", "/root",
            "/usr/bin/env", "-i",
            "HOME=/root", "USER=root",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "TMPDIR=/tmp",
            "DEBIAN_FRONTEND=noninteractive",
            "/bin/sh", "-c", command
        )
        pb.redirectErrorStream(true)
        pb.environment()["PROOT_LOADER"] = "$libDir/libproot-loader.so"
        pb.environment()["PROOT_TMP_DIR"] = tmp.path
        pb.environment()["LD_LIBRARY_PATH"] = libDir
        return pb.start().also { it.outputStream.close() }
    }
    val password: String
        get() {
            val prefs = context.getSharedPreferences("desktop", Context.MODE_PRIVATE)
            prefs.getString("password", null)?.let { return it }

            val chars = "abcdefghjkmnpqrstuvwxyz23456789" // no look-alikes
            val random = SecureRandom()
            val new = (1..8).map { chars[random.nextInt(chars.length)] }.joinToString("")
            prefs.edit().putString("password", new).commit()
            return new
        }

    fun run(command: String, onLine: (String) -> Unit): Int {
        val p = start(command)
        p.inputStream.bufferedReader().forEachLine(onLine)
        return p.waitFor()
    }

    fun installDesktop(log: (String) -> Unit) {
        val code = run(
            "echo 'APT::Sandbox::User \"root\";' > /etc/apt/apt.conf.d/99proot && " +
                    "apt update && apt install -y --no-install-recommends " +
                    "xfce4 xfce4-terminal tigervnc-standalone-server tigervnc-tools " +
                    "dbus-x11 novnc websockify", log
        )
        log("Desktop install finished, exit=$code")
    }

    fun startDesktop(log: (String) -> Unit) {
        if (desktop?.isAlive == true) return
        val p = start(
            "rm -rf /tmp/.X1-lock /tmp/.X11-unix/X1; " +
                    "echo $password | vncpasswd -f > /root/.vncpass; " +
                    "Xtigervnc :1 -localhost -rfbport 5901 -geometry 1280x720 " +
                    "-rfbauth /root/.vncpass & sleep 3; " +
                    "websockify --web /usr/share/novnc 127.0.0.1:6080 127.0.0.1:5901 & " +
                    "DISPLAY=:1 dbus-launch --exit-with-session startxfce4"
        )
        desktop = p
        log("VNC password: $password")
        Thread { p.inputStream.bufferedReader().forEachLine(log) }.start()
    }

    fun stopDesktop() {
        desktop?.destroy()
        desktop = null
    }
}
