#!/usr/bin/env bash
SERIAL="${1:-RZCX70TLBNN}"
PORT=5901
ADB="adb -s $SERIAL"

$ADB get-state >/dev/null 2>&1 || { echo "Phone $SERIAL not found. Check USB."; exit 1; }

# open the app on the phone
$ADB shell am start -n io.github.averagecommit.pocketlinux/.MainActivity >/dev/null
$ADB forward tcp:$PORT tcp:$PORT >/dev/null

echo "Tap Start on the phone if the desktop isn't running..."
for i in $(seq 1 60); do
    # a real VNC server greets with "RFB"
    hello=$(timeout 2 bash -c "exec 3<>/dev/tcp/127.0.0.1/$PORT && head -c 3 <&3" 2>/dev/null)
    if [ "$hello" = "RFB" ]; then
        vncviewer 127.0.0.1::$PORT
        exit
    fi
    sleep 1
done
echo "Desktop did not start within the time limit."
exit 1
