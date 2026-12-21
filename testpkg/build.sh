#!/bin/bash
# 最小测试包。环境变量同 ../build.sh：ANDROID_SDK_ROOT、JAVA_HOME、
# KEYSTORE_PATH、KEYSTORE_PASSWORD 必填；OUTPUT_APK 可选。
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
for v in SDK JAVA_HOME KEYSTORE_PATH KEYSTORE_PASSWORD; do
  [ -n "${!v:-}" ] || { echo "缺少环境变量：$v（说明见 ../README.md）" >&2; exit 1; }
done
BT="$SDK/build-tools/${BUILD_TOOLS_VERSION:-34.0.0}"
AJ="$SDK/platforms/android-${COMPILE_SDK:-34}/android.jar"
case "$KEYSTORE_PATH" in /*) ;; *) KEYSTORE_PATH="$PWD/$KEYSTORE_PATH" ;; esac
mkdir -p build/gen build/classes
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link --min-sdk-version 21 --target-sdk-version 34 -o build/unsigned.apk -I "$AJ" --manifest AndroidManifest.xml --java build/gen build/res.zip
"$JAVA_HOME/bin/javac" -encoding UTF-8 -cp "$AJ" -d build/classes build/gen/cn/lanjing/test/R.java src/cn/lanjing/test/*.java
export PATH="$JAVA_HOME/bin:$PATH"
"$BT/d8" --lib "$AJ" --output build/ $(find build/classes -name "*.class")
cd build && cp unsigned.apk app.apk && zip -q app.apk classes.dex
"$BT/zipalign" -f 4 app.apk aligned.apk
"$BT/apksigner" sign --ks "$KEYSTORE_PATH" --ks-pass env:KEYSTORE_PASSWORD --out test.apk aligned.apk
cd ..
[ -n "${OUTPUT_APK:-}" ] && cp build/test.apk "$OUTPUT_APK"
echo OK
