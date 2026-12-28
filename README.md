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
Enable USB debugging, install adb and TigerVNC, run `./connect.sh <serial>`.
The password appears in the app after launch.

## Known limits
- No GPU acceleration or sound
- Monitor output is experimental
- Android may stop the desktop (see "child process restrictions")

## License
GPL-3.0. See THIRD_PARTY.md.
