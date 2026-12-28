package io.github.averagecommit.pocketlinux

import android.content.Context
import android.os.Build
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

private const val BASE = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/"

class Linux(private val context: Context) {
    private val libDir = context.applicationInfo.nativeLibraryDir
    var distro: Distro
        get() = Distro.entries[context.getSharedPreferences("desktop", Context.MODE_PRIVATE).getInt("distro", 0)]
        set(value) {
            context.getSharedPreferences("desktop", Context.MODE_PRIVATE)
                .edit().putInt("distro", value.ordinal).commit()
        }
    private val rootfs get() = File(context.filesDir, distro.id)
    private val baseDone get() = File(context.filesDir, "${distro.id}.installed")
    private val desktopDone get() = File(context.filesDir,
        if (distro == Distro.UBUNTU) "desktop.installed" else "${distro.id}.desktop")

    fun stopTerminal() {
        terminal?.destroy()
        terminal = null
    }
    private var desktop: Process? = null

    val isReady get() = baseDone.exists() && desktopDone.exists()

    val password: String
        get() {
            val prefs = context.getSharedPreferences("desktop", Context.MODE_PRIVATE)
            prefs.getString("password", null)?.let { return it }
            val chars = "abcdefghjkmnpqrstuvwxyz23456789"
            val random = SecureRandom()
            val new = (1..8).map { chars[random.nextInt(chars.length)] }.joinToString("")
            prefs.edit().putString("password", new).commit()
            return new
        }

    fun setup(log: (String) -> Unit) {
        if ("arm64-v8a" !in Build.SUPPORTED_ABIS) error("This phone is not 64-bit ARM.")
        if (!baseDone.exists()) installBase(log)
        installDesktop(log)
    }

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        if (c.responseCode != 200) throw IOException("Server returned ${c.responseCode}")
        return c
    }

    private fun installBase(log: (String) -> Unit) {
        if (context.filesDir.usableSpace < 3_000_000_000L) error("Free at least 3 GB first.")

        log("Finding ${distro.label}...")
        val (hash, url) = if (distro == Distro.DEBIAN) DEBIAN_HASH to DEBIAN_URL else
            open(BASE + "SHA256SUMS").inputStream.bufferedReader().readLines()
                .filter { it.endsWith("base-arm64.tar.gz") }
                .map { it.substringBefore(" ") to BASE + it.substringAfterLast(" ").removePrefix("*") }
                .maxByOrNull { it.second } ?: error("No arm64 image found.")

        val archive = File(context.cacheDir, "rootfs.tar.gz")
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = open(url)
        val total = connection.contentLengthLong
        var done = 0L
        var shown = -10L
        connection.inputStream.use { input ->
            archive.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    done += n
                    val percent = if (total > 0) done * 100 / total else 0
                    if (percent >= shown + 10) {
                        shown = percent
                        log("Downloading: $percent%")
                    }
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != hash) {
            archive.delete()
            error("Download was corrupted. Try again.")
        }

        log("Extracting...")
        delete()
        rootfs.mkdirs()
        val tar = start(
            listOf("--link2symlink", "/system/bin/tar", "-xzf", archive.path,
                "-C", rootfs.path, "--exclude=dev")
        )
        val out = tar.inputStream.bufferedReader().readText()
        if (tar.waitFor() != 0 && !File(rootfs, "usr/bin/env").exists()) error("Extract failed:\n$out")

        File(rootfs, "dev").mkdirs()
        File(rootfs, "etc/resolv.conf").apply { delete() }.writeText("nameserver 8.8.8.8\n")
        File(rootfs, "etc/apt/apt.conf.d/99proot").writeText("APT::Sandbox::User \"root\";\n")
        archive.delete()
        baseDone.createNewFile()
    }

    private fun installDesktop(log: (String) -> Unit) {
        desktopDone.delete()
        log("Installing the desktop...")
        val extra = if (distro == Distro.UBUNTU) "ttyd" else "xfonts-base ca-certificates"
        val code = run(
            "dpkg --configure -a && apt-get update && " +
                    "apt-get install -y --no-install-recommends xfce4 xfce4-terminal " +
                    "tigervnc-standalone-server tigervnc-tools dbus-x11 novnc websockify $extra", log
        )
        if (code == 0 && distro == Distro.DEBIAN) {
            val ttyd = File(rootfs, "usr/local/bin/ttyd")
            open(TTYD_URL).inputStream.use { input -> ttyd.outputStream().use { input.copyTo(it) } }
            ttyd.setExecutable(true)
        }
        if (code != 0) error("Desktop install failed (exit $code). Check internet and retry.")
        desktopDone.createNewFile()
        log("Setup complete.")
    }

    private fun start(args: List<String>): Process {
        val tmp = File(context.filesDir, "tmp").apply { mkdirs() }
        val pb = ProcessBuilder(listOf("$libDir/libproot.so") + args)
        pb.redirectErrorStream(true)
        pb.environment()["PROOT_LOADER"] = "$libDir/libproot-loader.so"
        pb.environment()["PROOT_TMP_DIR"] = tmp.path
        pb.environment()["LD_LIBRARY_PATH"] = libDir
        return pb.start().also { it.outputStream.close() }
    }

    private fun shell(command: String) = start(listOf(
        "--kill-on-exit", "--link2symlink", "-0", "-r", rootfs.path,
        "-b", "/dev", "-b", "/proc", "-b", "/sys", "-w", "/root",
        "/usr/bin/env", "-i", "HOME=/root", "USER=root", "TMPDIR=/tmp",
        "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
        "DEBIAN_FRONTEND=noninteractive", "/bin/sh", "-c", command
    ))

    fun run(command: String, onLine: (String) -> Unit): Int {
        val p = shell(command)
        p.inputStream.bufferedReader().forEachLine(onLine)
        return p.waitFor()
    }

    fun startDesktop(log: (String) -> Unit) {
        if (desktop?.isAlive == true) return
        val p = shell(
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

    fun delete() {
        baseDone.delete()
        desktopDone.delete()
        // system tools don't follow symlinks out of the folder
        ProcessBuilder("/system/bin/chmod", "-R", "u+rwX", rootfs.path).start().waitFor()
        ProcessBuilder("/system/bin/rm", "-rf", rootfs.path).start().waitFor()
    }
    companion object { private var terminal: Process? = null }

    fun startTerminal() {
        if (terminal?.isAlive == true) return
        val p = shell(
            "exec ttyd -W -i lo -p 7681 -c pocket:$password " +
                    "-t disableLeaveAlert=true bash -l > /tmp/ttyd.log 2>&1"
        )
        terminal = p
        Thread { p.inputStream.bufferedReader().forEachLine { } }.start()
    }
}