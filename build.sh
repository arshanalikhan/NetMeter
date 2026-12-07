#!/usr/bin/env bash
# Build Net Meter with the plain Android SDK tools (no Gradle).
# Needs: Android SDK (build-tools 36.x, platform android-34) and a JDK 17+.
set -euo pipefail
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$LOCALAPPDATA/Android/Sdk}}"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
AJ="$SDK/platforms/android-34/android.jar"
EXT=""; [[ -f "$BT/d8.bat" ]] && EXT=".bat"
EXE=""; [[ -f "$BT/zipalign.exe" ]] && EXE=".exe"

rm -rf build && mkdir -p build/cls build/dex assets
"$BT/aapt2$EXE" compile --dir res -o build/res.zip
"$BT/aapt2$EXE" link -I "$AJ" --manifest AndroidManifest.xml -A assets -o build/base.apk build/res.zip --java build/gen
javac -encoding UTF-8 -source 8 -target 8 -nowarn -Xlint:none -cp "$AJ" -d build/cls $(find src build/gen -name '*.java')
"$BT/d8$EXT" --min-api 26 --lib "$AJ" --output build/dex $(find build/cls -name '*.class')
cp build/base.apk build/u.apk
(cd build/dex && jar uf ../u.apk classes.dex)
"$BT/zipalign$EXE" -f 4 build/u.apk build/a.apk

KS="${NETMETER_KEYSTORE:-nm.keystore}"
PASS="${NETMETER_KS_PASS:-netmeter}"
[[ -f "$KS" ]] || keytool -genkeypair -keystore "$KS" -alias nm -keyalg RSA -validity 10000 \
  -storepass "$PASS" -keypass "$PASS" -dname CN=NetMeter >/dev/null
"$BT/apksigner$EXT" sign --ks "$KS" --ks-pass "pass:$PASS" --out NetMeter.apk build/a.apk
echo "Built NetMeter.apk"
