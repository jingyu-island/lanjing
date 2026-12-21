# 蓝鲸小岛发版说明

## 签名密钥（最重要）
- 密钥文件不进仓库（`.gitignore` 忽略 `*.keystore`/`*.jks`，`build/` 整个忽略）。
  当前签名文件在 `build/debug.keystore`，仓库外备份在 `~/workspace/backups/lanjing-signing/`
  （keystore + SHA256SUMS + README，权限 600），两处为同一把钥匙。
- 打包时通过环境变量传入：`KEYSTORE_PATH`（路径）+ `KEYSTORE_PASSWORD`（密码），
  仓库和脚本里不保存密码。环境变量全表见 README「构建」。
- 所有版本必须同一把钥匙签名，否则覆盖安装/应用内更新会被系统拒绝。
  建议再把备份拷一份到自己的网盘/U盘，不要传公开仓库、不要发给任何人。

## 版本号
- 唯一来源：`version.properties`（versionCode / versionName），build.sh 注入 Manifest。
- 发新版：`./release.sh` 自动把 versionCode +1 并打包；
  要改版本名：`./release.sh 1.1`。
- 不要手改 Manifest/version.json 里的版本号，build.sh 会同步生成
  `update/version.json`（含 APK 的 SHA-256）和 `update/lanjing-<版本>.apk`。
- versionCode 只能递增，降了用户装不上（只能卸载重装）。

## 上传更新源（CNB）
1. 先传 `update/lanjing-<版本>.apk` 到 stable Release，确认直链可下载。
2. 再覆盖 `version.json`（顺序不能反，否则用户会下到不存在的包）。
3. 用户在 App「我的 → 检查更新」即可覆盖安装，数据和桌面组件保留。
