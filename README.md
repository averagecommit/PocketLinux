<p align="center"><img src="docs/logo_withtext.png" width="360" alt="PocketLinux"></p>
# PocketLinux
Run an Ubuntu XFCE desktop on an Android phone. No root needed.

## Requirements
- 64-bit ARM phone, Android 8+
- 3 GB free space, internet for setup

## Use
1. Install the APK and tap **Set up Linux** (keep the app open).
2. Tap **Launch Linux**.

## Laptop mode
Enable USB debugging on your phone and install `adb` (Android Platform Tools).

**GUI client (Windows, macOS, Linux):**
```bash
python3 client/pocketlinux_client.py
```
Click **Connect** in the window—it forwards port `6080` over USB and opens your Linux desktop in a clean browser window.

**Script alternative:** install `adb` and TigerVNC, then run `./connect.sh <serial>`.
The password appears in the app after launch.

## Known limits
- No GPU acceleration or sound
- Monitor output is experimental
- Android may stop the desktop (see "child process restrictions")

## License
GPL-3.0. See THIRD_PARTY.md.
