<p align="center"><img src="docs/logo_withtext.png" width="360" alt="PocketLinux"></p>

# PocketLinux

**Your phone is your portable PC.**

Modern phones are fast, and Linux is lightweight. PocketLinux lets you carry your entire desktop computer in your pocket: plug your Android phone into a **monitor** (with keyboard and mouse) or a **laptop**, work on a real screen, then unplug and keep everything on your phone.

- The phone's built-in desktop display is only a **fallback** when no external screen is around.
- The on-phone **terminal** is included purely for quick convenience.
- No root required.

**Website:** https://averagecommit.github.io/PocketLinux/

## Requirements
- 64-bit ARM phone, Android 8+
- 3 GB free space and internet for initial setup

## Quick Start
1. Install the APK from [Releases](https://github.com/averagecommit/PocketLinux/releases).
2. Choose **Ubuntu 24.04** or **Debian 13** and tap **Set up Linux** (keep the app open).
3. Tap **Launch Linux**, then connect to a monitor or laptop.

## Two Ways to Connect

### Monitor mode (direct)
Plug your phone into an external monitor (with keyboard and mouse) and start the desktop.
*(Direct monitor output is currently experimental and depends on device video-out support.)*

### Laptop mode (USB & Wi-Fi client)
Enable USB debugging on your phone. The client automatically downloads `adb` (Android Platform Tools) on first run if it isn't already installed.

**GUI client (Windows, macOS, Linux):**
```bash
python3 client/pocketlinux_client.py
```
- **USB:** Plug in your phone and click **Connect**.
- **Wi-Fi (same network):**
  - *One-click:* Plug in via USB once, click **Enable Wi-Fi** (fills in your phone's IP), unplug, and click **Connect**.
  - *No cable (Android 11+):* Turn on **Developer options → Wireless debugging**, pair once (`adb pair <ip>:<pair-port>` if needed), enter the `IP:port` shown on the phone into the **Wi-Fi** field, and click **Connect**.

<details>
<summary>Full script (<code>client/pocketlinux_client.py</code>)</summary>

```python
"""PocketLinux desktop client: shows the phone's Linux desktop over USB or Wi-Fi."""
import os
import platform
import re
import shutil
import stat
import subprocess
import sys
import tempfile
import threading
import time
import tkinter as tk
import urllib.request
import webbrowser
import zipfile
from pathlib import Path

PACKAGE = "io.github.averagecommit.pocketlinux"
PORT = 6080
URL = f"http://127.0.0.1:{PORT}/vnc.html?autoconnect=1&reconnect=1&resize=remote"
SYSTEM = platform.system()

PLATFORM_TOOLS_URLS = {
    "Windows": "https://dl.google.com/android/repository/platform-tools-latest-windows.zip",
    "Darwin": "https://dl.google.com/android/repository/platform-tools-latest-darwin.zip",
    "Linux": "https://dl.google.com/android/repository/platform-tools-latest-linux.zip",
}


def adb_binary_name():
    return "adb.exe" if SYSTEM == "Windows" else "adb"


def cached_platform_tools_dir():
    if SYSTEM == "Windows":
        base = Path(os.environ.get("LOCALAPPDATA") or Path.home())
        return base / "PocketLinux" / "platform-tools"
    return Path.home() / ".pocketlinux" / "platform-tools"


def find_adb():
    name = adb_binary_name()
    home = Path.home()
    meipass = getattr(sys, "_MEIPASS", None)
    candidates = [
        Path(meipass) / "platform-tools" / name if meipass else None,
        shutil.which("adb"),
        cached_platform_tools_dir() / name,
        Path(os.environ.get("LOCALAPPDATA", "")) / "Android/Sdk/platform-tools" / name,
        home / "Library/Android/sdk/platform-tools" / name,
        home / "Android/Sdk/platform-tools" / name,
        "/opt/homebrew/bin/adb",
        "/usr/local/bin/adb",
    ]
    return next((str(c) for c in candidates if c and Path(c).is_file()), None)


def download_adb(status):
    url = PLATFORM_TOOLS_URLS.get(SYSTEM)
    if not url:
        return None

    dest_dir = cached_platform_tools_dir()
    dest_parent = dest_dir.parent
    dest_parent.mkdir(parents=True, exist_ok=True)
    status("Downloading Android Platform Tools (adb)...")

    tmp_zip = None
    try:
        with tempfile.NamedTemporaryFile(suffix=".zip", delete=False) as tmp:
            tmp_zip = Path(tmp.name)
        with urllib.request.urlopen(url, timeout=60) as resp, open(tmp_zip, "wb") as out:
            shutil.copyfileobj(resp, out)

        status("Extracting adb...")
        with zipfile.ZipFile(tmp_zip) as zf:
            zf.extractall(dest_parent)

        adb_path = dest_dir / adb_binary_name()
        if adb_path.is_file() and SYSTEM != "Windows":
            adb_path.chmod(adb_path.stat().st_mode | stat.S_IXUSR | stat.S_IXGRP | stat.S_IXOTH)
        return str(adb_path) if adb_path.is_file() else None
    finally:
        if tmp_zip and tmp_zip.exists():
            tmp_zip.unlink(missing_ok=True)


def ensure_adb(status):
    path = find_adb()
    if path:
        return path
    try:
        return download_adb(status)
    except Exception as error:
        status(f"Could not download adb: {error}")
        return None


def adb(path, *args):
    flags = subprocess.CREATE_NO_WINDOW if SYSTEM == "Windows" else 0
    return subprocess.run([path, *args], capture_output=True, text=True,
                          timeout=15, creationflags=flags)


def devices(path):
    lines = adb(path, "devices").stdout.splitlines()[1:]
    return [line.split() for line in lines if line.strip()]


def normalize_wifi_target(raw):
    target = raw.strip()
    if not target:
        return ""
    return target if ":" in target else f"{target}:5555"


def pick_usb_device(path, status):
    found = devices(path)
    ready = [d[0] for d in found if d[1] == "device" and not d[0].startswith("emulator") and ":" not in d[0]]
    if not ready:
        if any(d[1] == "unauthorized" for d in found):
            status("Tap 'Allow USB debugging' on the phone, then retry.")
            return None
        status("No USB phone found. Plug it in or enter a Wi-Fi IP:port.")
        return None
    if len(ready) > 1:
        status("More than one USB device. Keep only your phone connected.")
        return None
    return ready[0]


def enable_wifi(status, set_wifi_target):
    path = ensure_adb(status)
    if not path:
        return status("adb not found. Install Android Platform Tools.")

    serial = pick_usb_device(path, status)
    if not serial:
        return

    res = adb(path, "-s", serial, "tcpip", "5555")
    if res.returncode != 0:
        return status(f"Could not enable Wi-Fi ADB: {res.stderr.strip()}")

    out = adb(path, "-s", serial, "shell", "ip", "-f", "inet", "addr", "show", "wlan0").stdout
    match = re.search(r"inet\s+(\d+\.\d+\.\d+\.\d+)", out)
    if not match:
        return status("Wi-Fi ADB enabled on port 5555. Enter your phone's IP and click Connect.")

    target = f"{match.group(1)}:5555"
    set_wifi_target(target)
    status(f"Wi-Fi ready ({target}). Unplug USB and click Connect.")


def desktop_is_up():
    # adb accepts connections even if the phone isn't listening, so ask for a page
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    try:
        with opener.open(f"http://127.0.0.1:{PORT}/vnc.html", timeout=2) as r:
            return r.status == 200
    except Exception:
        return False


def open_window():
    """Prefer a Chrome/Edge app window (no tabs or address bar)."""
    if SYSTEM == "Windows":
        roots = [os.environ.get(v, "") for v in
                 ("PROGRAMFILES", "PROGRAMFILES(X86)", "LOCALAPPDATA")]
        for exe in ("Google/Chrome/Application/chrome.exe",
                    "Microsoft/Edge/Application/msedge.exe"):
            for root in roots:
                if root and (Path(root) / exe).is_file():
                    subprocess.Popen([str(Path(root) / exe), f"--app={URL}"])
                    return
    elif SYSTEM == "Darwin":
        for app in ("Google Chrome", "Microsoft Edge"):
            if Path(f"/Applications/{app}.app").exists():
                subprocess.Popen(["open", "-na", app, "--args", f"--app={URL}"])
                return
    webbrowser.open(URL)


def connect(status, wifi_raw=""):
    path = ensure_adb(status)
    if not path:
        return status("adb not found. Install Android Platform Tools.")

    target = normalize_wifi_target(wifi_raw)
    if target:
        status(f"Connecting over Wi-Fi ({target})...")
        res = adb(path, "connect", target)
        msg = (res.stdout + res.stderr).strip()
        if res.returncode != 0 or ("connected to" not in msg.lower() and "already connected" not in msg.lower()):
            return status(msg or f"Could not connect to {target}.")
        serial = target
    else:
        serial = pick_usb_device(path, status)
        if not serial:
            return

    adb(path, "-s", serial, "shell", "am", "start", "-n", f"{PACKAGE}/.MainActivity")
    result = adb(path, "-s", serial, "forward", f"tcp:{PORT}", f"tcp:{PORT}")
    if result.returncode != 0:
        return status(f"Port forward failed: {result.stderr.strip()}")

    status("Tap 'Launch Linux' on the phone. Waiting...")
    for _ in range(60):
        if desktop_is_up():
            open_window()
            return status("Desktop opened. Enter the password shown in the phone app.")
        time.sleep(1)
    status("Desktop didn't start. Launch it on the phone and retry.")


def main():
    root = tk.Tk()
    root.title("PocketLinux")
    root.geometry("440x270")
    root.configure(bg="#121212")
    latest = {"text": "Plug in USB, or enter your phone's Wi-Fi IP:port."}
    wifi_var = tk.StringVar()

    tk.Label(root, text="PocketLinux", font=("Helvetica", 22, "bold"),
             bg="#121212", fg="#ffffff").pack(pady=(20, 6))
    label = tk.Label(root, wraplength=400, bg="#121212", fg="#bbbbbb")
    label.pack(pady=(4, 10))

    wifi_row = tk.Frame(root, bg="#121212")
    wifi_row.pack(pady=4)
    tk.Label(wifi_row, text="Wi-Fi (optional):", bg="#121212", fg="#9ca3af").pack(side=tk.LEFT, padx=(0, 6))
    tk.Entry(wifi_row, textvariable=wifi_var, width=22, bg="#1e1e1e", fg="#ffffff",
             insertbackground="#ffffff", relief=tk.FLAT).pack(side=tk.LEFT, ipady=3)

    worker = {"thread": None}

    def status(text):
        latest["text"] = text

    def set_wifi_target(val):
        root.after(0, lambda: wifi_var.set(val))

    def launch_worker(fn):
        if worker["thread"] and worker["thread"].is_alive():
            return
        worker["thread"] = threading.Thread(target=fn, daemon=True)
        worker["thread"].start()

    def start_connect():
        status("Connecting...")
        target = wifi_var.get()
        launch_worker(lambda: _safe(lambda: connect(status, target)))

    def start_enable_wifi():
        status("Enabling Wi-Fi ADB over USB...")
        launch_worker(lambda: _safe(lambda: enable_wifi(status, set_wifi_target)))

    def _safe(fn):
        try:
            fn()
        except Exception as error:
            status(f"Error: {error}")

    btn_row = tk.Frame(root, bg="#121212")
    btn_row.pack(pady=14)
    tk.Button(btn_row, text="Connect", width=14, command=start_connect).pack(side=tk.LEFT, padx=6)
    tk.Button(btn_row, text="Enable Wi-Fi", width=14, command=start_enable_wifi).pack(side=tk.LEFT, padx=6)

    def refresh():  # only the main thread touches the window
        label.config(text=latest["text"])
        root.after(200, refresh)

    refresh()
    root.mainloop()


if __name__ == "__main__":
    main()
```

</details>

**Script alternative:** install `adb` and TigerVNC, then run `./connect.sh <serial>`.
The password appears in the app after launch.

## Roadmap
- **Now:** Ubuntu 24.04 & Debian 13 (XFCE desktop), rootless on Android
- **Coming soon:** More desktop environments beyond XFCE
- **Coming soon:** More Linux distributions
- **Future vision:** Running Windows and macOS on your phone too

## Known limits
- No GPU acceleration or sound
- Monitor output is experimental
- Android may stop the desktop (see "child process restrictions")

## License
GPL-3.0. See [THIRD_PARTY.md](THIRD_PARTY.md).
