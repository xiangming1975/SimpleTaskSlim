# 更新日志

本应用是 Simpletask 的修改版，基于开源项目克隆并改造：

- 克隆来源：[willemw12/simpletask-android](https://github.com/willemw12/simpletask-android)
- 上游原版：[mpcjanssen/simpletask-android](https://github.com/mpcjanssen/simpletask-android)

Simpletask 是一款基于 todo.txt 格式的待办事项管理应用，支持优先级、列表/标签、日期、筛选、桌面小部件等功能。

## 2.0.12

- 重新分类设置：新增顶层“任务颜色”入口（直接打开颜色编辑页）；“显示”分为外观/任务显示/术语；“行为”分为交互/任务处理/分享；“高级”分为文件与存储/数据/调试。“排序时区分大小写”从高级设置移到 Filter 界面的排序页。
- 移除剩余 Lua/脚本残留：删除脚本筛选页（FilterScriptFragment）、Lua 配置页（ScriptConfigScreen）、相关布局与菜单入口、Interpreter/InternalQueryStore、脚本筛选字段及全部 lua_*/script_* 文案和帮助文档。
- 移除排序页残留的 Lua 相关内容：删除“Lua 脚本 / by_lua”排序选项、相关文案及 MultiComparator 中的 Lua 排序代码。
- 调整筛选界面：Other 页更名为“可见性”，仅保留筛选条件（显示已完成任务、显示启动日期未到的任务、显示隐藏任务、创建日期作为启动日期）；将“在任务文本中显示清单/标签、显示任务创建日期”移到 设置 → 显示，作为全局显示选项。
- 修复 Filter 界面 Other 页设置不生效的问题：显示清单/标签/创建日期等开关变化后主列表会立即重绘；“显示已完成任务”现在同时控制 done.txt 中已完成任务的显示，并与主菜单开关同步。

## 2.0.11

- 修复编辑任务时编辑框显示 uuid 的问题：编辑时隐藏 uuid 元数据，保存时自动保留原任务的 uuid。

## 2.0.10

- 新增“任务颜色”功能：设置 → 显示中新增入口，优先级提供紧急/重要/一般/较低/不急五个默认等级（对应 (A)-(E)），列表与项目提供工作、生活、会议等常用预设项；预设项自带默认颜色，也可为任意条目自定义颜色（预设色板 + #RRGGBB 输入，可恢复默认）；主界面与桌面小部件同步生效。
- 移除任务列表空状态视图与底部空状态提示行及对应一键动作，恢复默认空列表展示。
- 修复 Filter 界面左上角关闭时可能闪退的问题（ViewModel 未初始化保护）。

## 2.0.9

- 主界面拆分：筛选栏与已保存筛选抽屉抽取为独立控制器，主 Activity 减少约 200 行。
- 筛选栏分类配色：计数、包含、排除、显示选项四类视觉样式；排除条件长按可一键反转为包含；筛选未变时不再整栏重建。
- 任务列表空状态区分“没有任务 / 筛选后无结果 / 加载失败”，分别提供新建、清除筛选、重试的一键动作。
- 拖动排序后提示“已保存手动排序”，并提供“恢复排序”动作；恢复时跟随主列表的 Widget 一同还原，用户自定义排序的 Widget 不受影响。
- 排序策略提取为纯函数（OrderOps）：Widget 仅在排序与主列表一致时跟随切换；文件顺序重排保留隐藏任务槽位。
- 精简资源：移除 20 篇非英语帮助文档（缺失时自动回退英文）、不完整的立陶宛语翻译和无引用图片。
- 拖动排序同步 Widget 时仅更新排序与主列表一致的 Widget，保留用户自定义的 Widget 排序。
- 修复任务编辑后 `id` 与排序用 `alphaParts` 未同步更新的问题。
- 已保存筛选的当前标记改为忽略排序字段的过滤指纹，拖动排序后筛选仍正确显示为当前激活。
- 帮助页在缺少对应语言文档时自动回退英文，避免空白页。
- 精简帮助图片资源：西班牙语文档复用通用排序截图，移除重复的 `MYN_sort.es.webp`（约 126 KB）。
- 移除不完整的 `es-rAR` 语言资源，减少冗余资源体积。

## 2.0.6（第 3 阶段架构优化）

- 引入生命周期、协程、ViewPager2 和 ViewModel 依赖。
- 用应用内 `SharedFlow` 事件总线替换已废弃的 `LocalBroadcastManager`。
- 任务列表、选择变化、同步状态、主题变更等事件改为 Flow 事件分发。
- 新增 TasksRepository 与 MainViewModel，使用 StateFlow 管理主界面状态。
- Simpletask 的任务写操作改由 ViewModel/Repository 统一处理。
- FilterActivity 迁移到 ViewPager2 + FragmentStateAdapter，并引入共享 FilterViewModel 管理筛选编辑状态。
- 加载已保存筛选器时通过共享 ViewModel 重建分页，避免旧 Fragment 状态覆盖新筛选条件。

## 2.0.8

- 任务列表引入 DiffUtil 与稳定 ID，刷新时只重绘变化的行，并保留列表动画。
- 提取归档/撤销与日历提醒的纯计算用例，补充单元测试；修正日历提醒分钟数方向，恢复提醒正常创建。
- 版本自增规则完善：build/bundle 任务也触发；color/mono 短间隔连续构建共用同一版本号；构建失败不消耗版本号。

## 2.0.7

- 修复任务拖动排序后自动恢复原顺序的问题：拖拽结束后按当前可见顺序写回任务列表，并切换为纯 File Order 手动排序。

## 2.0.5

- 帮助页“项目地址”和“问题反馈”链接已改为 SimpleTaskSlim 仓库。
- 新增 GitHub Actions 自动构建与发布流程，发布时同时提供彩色图标版与单色图标版 APK。

## 2.0.4

- Filter 界面新增“已保存筛选器”入口：可加载已有筛选方案到当前筛选条件，并支持保存当前筛选；主菜单的 Saved filters 快捷入口保留。
- 主菜单项重新排序：显示已完成任务、已保存筛选器、分享、打开 todo.txt 文件、同步、设置、帮助；Open file 更名为 Open todo.txt file。

## 2.0.3

- 设置分类重命名为 Display / Behavior / Advanced。

## 2.0.2

- 任务支持长按后自由拖动排序；移除右侧拖动手柄以及 Features 中的“Drag tasks to reorder”选项。

## 2.0.1

### 新增
- 新增“显示已完成任务”菜单项：开启后，在未完成任务列表下方显示 `done.txt` 中的全部已完成任务。
- 已完成任务默认勾选并显示删除线；取消勾选时自动移除完成标记和删除线，并将任务从 `done.txt` 移回 `todo.txt`。
- 项目规则：每次重新生成 APK，小版本号自动加一。

### 调整与精简
- 完成任务后自动归档到同目录的 `done.txt`，无需再手动点击 Archive；移除了 Archive 菜单项和 Auto archive 设置。
- 移除 History（任务历史）功能，以及对应的 Room 数据库、界面、依赖和资源。
- 移除设置中的 Force English、Show completion checkboxes、Back clears filter 选项；任务前的完成复选框固定显示。
- 清理未使用的字符串、图标、布局和死代码。

## 2.0.0

### 项目改造
- 克隆自 [willemw12/simpletask-android](https://github.com/willemw12/simpletask-android)，包名改为 `xiangming.simpletask.multiwidgets`，应用显示名改为 **SimpleTask Slim**。
- 新增 2×2 到 4×6 共 15 种尺寸的桌面小部件。
- 重构并启用 R8 代码裁剪与资源压缩，APK 体积由约 13.8 MB 降至约 3 MB。
- 移除 Lua 脚本引擎（LuaJ）及相关脚本资源；默认构建彩色图标版（color）与单色图标版（mono）两个版本，均不包含 Lua。
- 使用全新高清彩色图标，并为单色版提供专用黑白线条图标。

## 1.0.4（基线）

- 基于 [willemw12/simpletask-android](https://github.com/willemw12/simpletask-android) 原始版本（版本号 1.0.4）。
