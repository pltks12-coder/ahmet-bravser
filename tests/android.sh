#!/bin/bash
set -euo pipefail
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
image='system-images;android-30;default;x86_64'
sdkmanager "$image" "emulator" >/tmp/sdk.log || { tail -c 1000 /tmp/sdk.log; exit 1; }
export ANDROID_USER_HOME="$HOME/.android" ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd --force -n demo -k "$image" -d pixel_2
if [[ ! -f "$ANDROID_AVD_HOME/demo.ini" ]]; then export ANDROID_AVD_HOME="$(dirname "$(find "$HOME" -name demo.ini -print -quit)")"; fi
ls -al "$ANDROID_AVD_HOME"
emulator -list-avds | grep demo
if [[ ! -w /dev/kvm ]]; then sudo setfacl -m "u:$USER:rw" /dev/kvm; fi
mkdir -p /tmp/web
cat >/tmp/web/index.html <<'HTML'
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Test Video</title>
<body style="margin:0;background:black">
<video style="width:100%;height:70vh" preload="none"><source src="a.mp4" label="720p"><source src="b.mp4" label="480p"></video>
<a style="position:absolute;inset:0" href="/other">Link overlay</a>
HTML
python3 -m http.server 8102 --bind 127.0.0.1 --directory /tmp/web >/tmp/server.log 2>&1 &
emulator -avd demo -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader -cores 2 -memory 2048 >/tmp/em.log 2>&1 &
trap 'tail -25 /tmp/em.log; cat /tmp/server.log; timeout 5 adb logcat -d -s AndroidRuntime:E | tail -40; adb emu kill || true' EXIT
timeout 70 adb wait-for-device
for i in {1..80}; do
  if [[ $(adb shell getprop sys.boot_completed | tr -d '\r') == 1 ]]; then break; fi
  sleep 2
done
adb shell input keyevent 82
adb reverse tcp:8102 tcp:8102
adb install Ahmet-bravser.apk
adb shell am start -W -n com.ahmet.bravser.media/com.ahmet.bravser.MainActivity
sleep 4
python3 tests/touch.py
