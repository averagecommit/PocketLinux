"""PocketLinux desktop client: shows the phone's Linux desktop over USB."""
import os
import platform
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


def connect(status):
    path = ensure_adb(status)
    if not path:
        return status("adb not found. Install Android Platform Tools.")

    found = devices(path)
    ready = [d[0] for d in found if d[1] == "device" and not d[0].startswith("emulator")]
    if not ready:
        if any(d[1] == "unauthorized" for d in found):
            return status("Tap 'Allow USB debugging' on the phone, then retry.")
        return status("No phone found. Plug it in and enable USB debugging.")
    if len(ready) > 1:
        return status("More than one device. Keep only your phone connected.")

    serial = ready[0]
    adb(path, "-s", serial, "shell", "am", "start", "-n", f"{PACKAGE}/.MainActivity")
    result = adb(path, "-s", serial, "forward", f"tcp:{PORT}", f"tcp:{PORT}")
    if result.returncode != 0:
        return status(f"USB forward failed: {result.stderr.strip()}")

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
    root.geometry("420x220")
    root.configure(bg="#121212")
    latest = {"text": "Connect your phone with a USB cable."}

    tk.Label(root, text="PocketLinux", font=("Helvetica", 22, "bold"),
             bg="#121212", fg="#ffffff").pack(pady=(24, 8))
    label = tk.Label(root, wraplength=380, bg="#121212", fg="#bbbbbb")
    label.pack(pady=8)
    worker = {"thread": None}

    def status(text):
        latest["text"] = text

    def run():
        try:
            connect(status)
        except Exception as error:
            status(f"Error: {error}")

    def start():
        if worker["thread"] and worker["thread"].is_alive():
            return
        status("Connecting...")
        worker["thread"] = threading.Thread(target=run, daemon=True)
        worker["thread"].start()

    def refresh():  # only the main thread touches the window
        label.config(text=latest["text"])
        root.after(200, refresh)

    tk.Button(root, text="Connect", width=16, command=start).pack(pady=8)
    refresh()
    root.mainloop()


if __name__ == "__main__":
    main()
