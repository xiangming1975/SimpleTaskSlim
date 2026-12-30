# Project instructions

## Simpletask 项目规则

- 只要重新生成 APK（执行 assemble/install 构建），小版本号（versionName 最后一位）自动加一，例如 2.0.0 → 2.0.1；color 与 mono 两个版本共用同一版本号。
- Simpletask 默认只构建两个版本：彩色图标版（color）与单色图标版（mono），两个版本都不包含 Lua。
- 以后更新 changelog 使用中文编写，直接写入 `app/src/main/assets/changelog.zh.md`；不再使用 `.github/release-notes-zh.md`。
- 以后本地不再编译 APK。
