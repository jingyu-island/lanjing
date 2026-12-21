#!/bin/bash
# 手动流水线打包：aapt2 -> javac -> kotlinc -> d8 -> zipalign -> apksigner
# 路径与签名信息全部从环境变量读取（开源安全：仓库里不写死本机路径/密码）。
#
# 必填环境变量：
#   ANDROID_SDK_ROOT  Android SDK 目录（或用 ANDROID_HOME，二选一）
#                     需含 build-tools/<版本> 与 platforms/android-<版本>/android.jar
#   JAVA_HOME         JDK 17 目录
#   KEYSTORE_PATH     签名 keystore 文件路径（不要放进仓库，不要提交）
#   KEYSTORE_PASSWORD keystore 密码
# 可选：
#   KOTLIN_HOME       Kotlin 编译器目录（含 bin/kotlinc 与 lib/kotlin-stdlib.jar）；
#                     不填则用 PATH 里的 kotlinc，stdlib 从其同级 lib/ 推导
#   KEY_ALIAS         密钥别名（keystore 里只有一个密钥时可不填）
#   KEY_PASSWORD      密钥密码（与 KEYSTORE_PASSWORD 不同时才填）
#   BUILD_TOOLS_VERSION  默认 34.0.0
#   COMPILE_SDK       默认 34
#   OUTPUT_APK        额外拷贝一份 APK 到此路径（不填只产出 build/widget-island.apk）
set -euo pipefail
cd "$(dirname "$0")"

missing=()
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
[ -n "$SDK" ] || missing+=("ANDROID_SDK_ROOT（或 ANDROID_HOME）")
[ -n "${JAVA_HOME:-}" ] || missing+=("JAVA_HOME")
[ -n "${KEYSTORE_PATH:-}" ] || missing+=("KEYSTORE_PATH")
[ -n "${KEYSTORE_PASSWORD:-}" ] || missing+=("KEYSTORE_PASSWORD")
if [ "${#missing[@]}" -gt 0 ]; then
  echo "缺少必填环境变量：${missing[*]}" >&2
  echo "说明见 README「构建」一节。示例：" >&2
  echo "  ANDROID_SDK_ROOT=/path/to/android-sdk JAVA_HOME=/path/to/jdk17 \\" >&2
  echo "  KEYSTORE_PATH=/path/to/release.keystore KEYSTORE_PASSWORD='***' ./build.sh" >&2
  exit 1
fi

BT="$SDK/build-tools/${BUILD_TOOLS_VERSION:-34.0.0}"
AJ="$SDK/platforms/android-${COMPILE_SDK:-34}/android.jar"
for p in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$AJ" \
         "$JAVA_HOME/bin/javac" "$JAVA_HOME/bin/java" "$KEYSTORE_PATH"; do
  if [ ! -e "$p" ]; then echo "找不到：$p" >&2; exit 1; fi
done

if [ -n "${KOTLIN_HOME:-}" ]; then
  KOTLINC="$KOTLIN_HOME/bin/kotlinc"
  KOTLIN_STDLIB="$KOTLIN_HOME/lib/kotlin-stdlib.jar"
else
  KOTLINC="$(command -v kotlinc || true)"
  [ -n "$KOTLINC" ] || { echo "找不到 kotlinc：请设置 KOTLIN_HOME 或把 kotlinc 加入 PATH" >&2; exit 1; }
  KOTLIN_STDLIB="$(dirname "$(dirname "$KOTLINC")")/lib/kotlin-stdlib.jar"
fi
[ -e "$KOTLINC" ] && [ -e "$KOTLIN_STDLIB" ] || { echo "Kotlin 编译器不完整：$KOTLINC / $KOTLIN_STDLIB" >&2; exit 1; }
# 签名时工作目录在 build/，相对路径先转绝对
case "$KEYSTORE_PATH" in /*) ;; *) KEYSTORE_PATH="$PWD/$KEYSTORE_PATH" ;; esac

# release.sh 用它在递增版本号之前先验环境，避免 bump 了却打不了包
if [ "${1:-}" = "--check-env" ]; then echo "环境变量 OK"; exit 0; fi

mkdir -p build/gen build/classes
# 版本号以 version.properties 为唯一来源，注入 Manifest
VCODE=$(grep '^versionCode=' version.properties | cut -d= -f2)
VNAME=$(grep '^versionName=' version.properties | cut -d= -f2)
sed -e 's/<manifest /<manifest package="cn.widgetisland.app" /' \
    -e "s/android:versionCode=\"[0-9]*\"/android:versionCode=\"$VCODE\"/" \
    -e "s/android:versionName=\"[^\"]*\"/android:versionName=\"$VNAME\"/" \
    app/src/main/AndroidManifest.xml > build/AndroidManifest.xml
"$BT/aapt2" compile --dir app/src/main/res -o build/res.zip
"$BT/aapt2" link --min-sdk-version 21 --target-sdk-version 34 -A app/src/main/assets -o build/unsigned.apk -I "$AJ" --manifest build/AndroidManifest.xml --java build/gen build/res.zip
"$JAVA_HOME/bin/javac" -cp "$AJ" -d build/classes build/gen/cn/widgetisland/app/R.java
JAVA_HOME="$JAVA_HOME" JAVA_OPTS="-Xmx512m" "$KOTLINC" -cp "$AJ:build/classes" -d build/classes app/src/main/java/cn/widgetisland/app/*.kt
# d8/zipalign/apksigner 是 shell 脚本，内部调 PATH 里的 java；确保用的是 JAVA_HOME 的
export PATH="$JAVA_HOME/bin:$PATH"
"$BT/d8" --release --lib "$AJ" --output build/ $(find build/classes -name "*.class") "$KOTLIN_STDLIB"
cd build && cp unsigned.apk app.apk && zip -q app.apk classes.dex
"$BT/zipalign" -f 4 app.apk aligned.apk
# 密码走环境变量引用（env:），不出现在命令行参数里
SIGN_ARGS=(sign --ks "$KEYSTORE_PATH" --ks-pass env:KEYSTORE_PASSWORD --out widget-island.apk)
[ -n "${KEY_ALIAS:-}" ] && SIGN_ARGS+=(--ks-key-alias "$KEY_ALIAS")
[ -n "${KEY_PASSWORD:-}" ] && SIGN_ARGS+=(--key-pass env:KEY_PASSWORD)
"$BT/apksigner" "${SIGN_ARGS[@]}" aligned.apk
cd ..
if [ -n "${OUTPUT_APK:-}" ]; then
  mkdir -p "$(dirname "$OUTPUT_APK")"
  cp build/widget-island.apk "$OUTPUT_APK"
fi
# 同步待传文件与 version.json（sha256 必须与 APK 一致，应用内更新靠它校验，不要去掉）
mkdir -p update
cp build/widget-island.apk "update/lanjing-$VNAME.apk"
VCODE=$VCODE VNAME=$VNAME python3 - <<'PYEOF'
import hashlib, json, os, pathlib
name = os.environ["VNAME"]; code = int(os.environ["VCODE"])
apk = pathlib.Path(f"update/lanjing-{name}.apk")
sha = hashlib.sha256(apk.read_bytes()).hexdigest()
old = {}
vf = pathlib.Path("update/version.json")
if vf.exists():
    try: old = json.loads(vf.read_text())
    except Exception: old = {}
data = {
    "versionCode": code,
    "versionName": name,
    "apkUrl": old.get("apkUrl", "").rsplit("/", 1)[0] + f"/lanjing-{name}.apk"
        if old.get("apkUrl") else f"lanjing-{name}.apk",
    "sha256": sha,
    "notes": old.get("notes", ""),
}
vf.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n")
print(f"version.json: v{name} code={code} sha256={sha[:12]}...")
PYEOF
echo "OK: build/widget-island.apk (v$VNAME, versionCode $VCODE)${OUTPUT_APK:+，已拷贝到 $OUTPUT_APK}"
