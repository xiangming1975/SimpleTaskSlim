# SimpleTask Slim

本项目基于 [Simpletask (fork)](https://github.com/willemw12/simpletask-android) 修改而来，原始项目地址：<https://github.com/willemw12/simpletask-android>；其上游原版为 [mpcjanssen/simpletask-android](https://github.com/mpcjanssen/simpletask-android)。Simpletask 是一款基于 todo.txt 格式的 Android 待办事项管理应用。

- 最新安装包：[Releases](https://github.com/xiangming1975/SimpleTaskSlim/releases)
- 问题反馈：[Issues](https://github.com/xiangming1975/SimpleTaskSlim/issues)

## 我们的改进

### 界面与图标
- 应用更名为 **SimpleTask Slim**，包名改为 `xiangming.simpletask.multiwidgets`。
- 使用全新高清彩色图标；另提供单色图标版本，适配墨水屏等黑白显示场景。
- 新增 2×2 到 4×6 共 15 种尺寸的桌面小部件。

### 版本与构建
- 默认只构建两个版本：彩色图标版（`color`）和单色图标版（`mono`），两个版本均不包含 Lua。
- 启用 R8 代码裁剪与资源压缩，APK 体积由约 13.8 MB 降至约 3 MB。
- 每次构建 APK 时小版本号自动加一（例如 2.0.0 → 2.0.1）。

### 功能精简与调整
- 完成任务后自动归档到同目录的 `done.txt`，不再需要手动 Archive；移除 Archive 菜单及 Auto archive 设置。
- 新增“显示已完成任务”菜单，可在未完成任务下方显示 `done.txt` 中的已完成任务；取消勾选会自动移回 `todo.txt`。
- 移除 History（历史数据库）、Force English、Back clears filter、完成复选框开关等不再需要的功能与设置；完成复选框保持常显。
- 移除 Lua 脚本引擎及相关资源；设置分类改为 **Display / Behavior / Advanced**。
- 设置菜单项重新排序，`Open file` 改名为 `Open todo.txt file`；已保存筛选器可在 Filter 界面中加载和保存，同时保留主菜单快捷入口。

### 交互与体验
- 支持任务拖动排序，并优化任务点击编辑、长按选择等操作。
- 快速筛选抽屉支持三态（未选 / 包含 / 排除）；筛选栏改为可移除的 Filter Chips；筛选器支持当前生效标记、更多操作和删除确认。
- 完成或删除任务支持 Snackbar 撤销；优化选择模式、预测返回、通知权限申请和固定任务通知。
- 搜索输入增加防抖；筛选与排序移到后台线程执行。

### 稳定性与测试
- 文件保存、reload、archive 改为串行队列；文件写入改为临时文件 + 原子替换，避免并发覆盖。
- 修复后台添加/分享任务、Widget 点击、日历同步、筛选条件解析等边界问题。
- 补充 Phase1 回归测试，并保留原有任务与工具类单元测试。
