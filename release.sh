#!/bin/bash
# 发新版：递增 versionCode（可选传新 versionName，如 ./release.sh 1.1），
# 打包并生成 update/version.json + update/lanjing-<versionName>.apk。
# 上传顺序：先传 APK 到 CNB stable，确认直链可下，再覆盖 version.json。
# 构建所需的环境变量（SDK/签名等）见 build.sh 头部与 README，缺失会先报错、不递增版本号。
set -e
cd "$(dirname "$0")"
./build.sh --check-env
code=$(grep '^versionCode=' version.properties | cut -d= -f2)
name=$(grep '^versionName=' version.properties | cut -d= -f2)
code=$((code + 1))
if [ -n "$1" ]; then name="$1"; fi
printf 'versionCode=%s\nversionName=%s\n' "$code" "$name" > version.properties
echo "新版本：v$name (versionCode $code)"
./build.sh
echo "待传：update/lanjing-$name.apk 和 update/version.json（先传 APK 再覆盖 version.json）"
