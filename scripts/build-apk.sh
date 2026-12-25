#!/usr/bin/env bash
set -euo pipefail
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
test -f "$jar"; test -x "$bt/aapt2"; test -x "$bt/d8"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/gen" "$work/classes" "$work/dex"
# AGP normally supplies the application package; aapt2 requires it in the manifest.
python3 - "$work/AndroidManifest.xml" <<'PY'
from pathlib import Path
import sys
manifest=Path('app/src/main/AndroidManifest.xml').read_text()
manifest=manifest.replace('<manifest ', '<manifest package="com.ahmet.bravser.media" ', 1)
Path(sys.argv[1]).write_text(manifest)
PY
"$bt/aapt2" compile --dir app/src/main/res -o "$work/res.zip"
"$bt/aapt2" link -o "$work/base.apk" --manifest "$work/AndroidManifest.xml" -I "$jar" --java "$work/gen" --min-sdk-version 26 --target-sdk-version 34 --version-code 6 --version-name 0.6 "$work/res.zip"
find app/src/main/java "$work/gen" -type f -name '*.java' > "$work/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -classpath "$jar" -d "$work/classes" @"$work/sources.txt"
javac -encoding UTF-8 -cp "$work/classes" -d "$work/tests" tests/StreamTest.java
java -ea -cp "$work/classes:$work/tests" com.ahmet.bravser.StreamTest
python3 tests/probe.py
mapfile -d '' classes < <(find "$work/classes" -name '*.class' -print0)
"$bt/d8" --release --min-api 26 --lib "$jar" --output "$work/dex" "${classes[@]}"
zip -q -j "$work/base.apk" "$work/dex/"*.dex
"$bt/zipalign" -f 4 "$work/base.apk" "$work/aligned.apk"
keytool -genkeypair -keystore "$work/debug.jks" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US' -noprompt
"$bt/apksigner" sign --ks "$work/debug.jks" --ks-pass pass:android --key-pass pass:android --out Ahmet-bravser.apk "$work/aligned.apk"
"$bt/apksigner" verify --verbose Ahmet-bravser.apk
"$bt/zipalign" -c 4 Ahmet-bravser.apk
"$bt/aapt2" dump badging Ahmet-bravser.apk | head -12 || true
