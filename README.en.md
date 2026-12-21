# Lanjing Xiaodao (Blue Whale Island) — Android

An original Android home-screen widget app, inspired by WidgetIsland. No code from WidgetIsland was used.
Package name: `cn.widgetisland.app`, version 1.0.

Download: https://lanjingxiaodao.mysxl.cn/

Source: https://github.com/jingyu-island/lanjing

[中文说明](README.md)

![Overview of the 26 widgets (sample data)](docs/component-overview.png)

## Features

- 26 resizable home-screen widgets: clock, calendar, battery, weather, music, to-dos, Pomodoro timer, countdown, anniversary, photo frame, step counter, and more
- Main app: widget library (search / categories / favorites / manual-add tutorial), home-screen preview, theme colors, and a "Mine" section (appearance / widgets / permissions / backup & restore / about)
- Adding widgets: manual on all phones — long-press the home screen, search for “蓝鲸” in the widget list, and drag a widget out. The app does not place widgets directly.
- Diagnostics: "Mine → About" shows a read-only summary of version, device, placed widgets, permissions, and recent errors, which can be copied. It does not include photos, to-do/note contents, update URLs, or full stack traces.
- Requirements: Android 5.0 (API 21) or later. Adaptive icons on API 26+, regular mipmap icons on API 21–25.
- Privacy & network: settings, to-dos, notes, and photos stay on the device. Network access is used only for update checks (version info / APK download) and weather. Weather data comes from Open-Meteo.com (CC BY 4.0); city names entered in search are sent to the Open-Meteo API, and the selected city's coordinates are sent when fetching weather. Step, music, Bluetooth, and similar permissions are read only when the related widget needs them; see "Mine → Permissions".

## License

The source code and original assets are licensed under the PolyForm Noncommercial License 1.0.0 (noncommercial use, modification, and distribution; commercial use requires prior written permission). See [LICENSE](LICENSE).

The project name “蓝鲸小岛”, the blue-whale mascot, the app icon, and the desktop-pet renders are brand assets. All rights are reserved and they are **not** covered by the license above: forks and redistributions must rename the project and replace the mascot, icon, and pet renders, and must not be published under the name “蓝鲸小岛” (factual references to the origin are allowed). See [BRAND.md](BRAND.md).

Third-party assets and fonts keep their own licenses; see [ASSETS.md](ASSETS.md) (fonts are under the SIL Open Font License 1.1).

This is source-available, noncommercial free software — not open source in the OSI sense.

## Building

Manual pipeline (aapt2 → javac → kotlinc → d8 → zipalign → apksigner) via `build.sh`; Gradle files are included so the project can also be opened in Android Studio.

Requires: JDK 17, Android SDK (platform 34 + build-tools 34.0.0), and the Kotlin compiler (kotlinc).
SDK paths and signing credentials are read from environment variables only; the script stops with an error if a required one is missing:

| Variable | Required | Description |
|---|---|---|
| `ANDROID_SDK_ROOT` | Yes | Android SDK directory (or `ANDROID_HOME`) |
| `JAVA_HOME` | Yes | JDK 17 directory |
| `KEYSTORE_PATH` | Yes | Signing keystore path (keep it outside the repo) |
| `KEYSTORE_PASSWORD` | Yes | Keystore password |
| `KOTLIN_HOME` | No | Kotlin compiler directory; otherwise `kotlinc` from PATH |
| `KEY_ALIAS` / `KEY_PASSWORD` | No | Key alias / key password if different from the keystore password |
| `BUILD_TOOLS_VERSION` / `COMPILE_SDK` | No | Defaults: 34.0.0 / 34 |
| `OUTPUT_APK` | No | Also copy the APK to this path |

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk17
export KOTLIN_HOME=/path/to/kotlinc   # omit if kotlinc is on PATH
export KEYSTORE_PATH=/path/to/release.keystore
export KEYSTORE_PASSWORD='your password'
./build.sh
# Output: build/widget-island.apk, plus update/lanjing-<version>.apk and update/version.json (with SHA-256)
```

If you do not have a keystore yet, generate one (every later release must use the same key, or it cannot be installed over the previous version):

```bash
keytool -genkeypair -keystore release.keystore -alias lanjing -keyalg RSA -keysize 2048 -validity 10000
```

Never commit the keystore or its password (`.gitignore` already ignores `*.keystore` / `*.jks`), and keep a separate backup.
