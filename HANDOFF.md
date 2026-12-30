# SimpleTask 优化 Handoff

## 当前状态

- 工作区：`C:\Users\xiang\Downloads\SimpleTask\simpletask-android`
- 当前优化基于 SimpleTask fork，已完成第一阶段 P0 修复、第二阶段体验优化，以及第三阶段架构重构（事件总线/ViewModel/Repository/DiffUtil/统一用例/版本规则）。
- 约束：不执行本地 APK 构建（assemble/install，dry-run 允许）；changelog 使用 `app/src/main/assets/changelog.zh.md`。
- 尚未提交 Git commit，所有修改都在工作区中。
- 尚未重新生成 APK；`version.properties` 仍为 `2.0.4`，未触发版本自增。
- 最近一次验证通过：

```powershell
$env:JAVA_HOME='C:\Program Files\Android\openjdk\jdk-21.0.8'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
gradle :app:testColorDebugUnitTest --rerun-tasks --offline
```

结果：`BUILD SUCCESSFUL`，单元测试通过。

## 项目规则（来自 AGENTS.md）

- 只要重新生成 APK（执行 `assemble`/`install` 构建），`versionName` 最后一位自动加一，例如 `2.0.0 -> 2.0.1`。
- color 与 mono 两个版本共用同一版本号。
- 默认只构建两个版本：彩色图标版（`color`）与单色图标版（`mono`），两个版本都不包含 Lua。
- 不要读取或输出 `keystore.properties` 等签名敏感内容。

## 已完成工作

### 第一阶段：数据安全与正确性

- `util/ActionQueues.kt`
  - 改为真正的单线程串行队列，避免保存、reload、archive 并发覆盖文件。
- `remote/FileStore.kt`
  - 未授权读写不再静默成功，改为抛出 `IOException`。
  - 保存改为临时文件 + 原子替换写入。
  - `appendTaskToFile` 失败不再被当作成功。
  - 修复 `loadFileList()` 中 `txtOnly` 过滤失效。
  - 修复 `FileObserver` 事件路径匹配。
  - Android 11 以下实际检查 `WRITE_EXTERNAL_STORAGE`。
- `task/TodoList.kt`
  - `uncomplete()` 先成功写 done.txt 再改内存状态。
  - 新增 `completeAndArchive()` 统一完成/归档/保存流程。
  - 新增 `addFromBackground()`，后台分享/Widget 添加任务先 reload 再 add/save。
  - 新增 `undoComplete()`，支持完成/归档撤销、删除 done.txt 行、恢复优先级、清理重复任务 extras。
  - `fileFormat` 改为 getter，修复分享使用旧内容。
  - 修复 `moveAbove()/moveBelow()` 向下拖拽 off-by-one。
  - done.txt 任务也应用当前过滤条件。
  - `getTaskWithId()` 支持持久化 `uuid:`。
- `MarkTaskDone.kt`
  - 通知“完成”按钮走 `completeAndArchive()`，会真正保存/归档。
- `task/Task.kt`
  - 任务 ID 优先使用 `uuid:` token；没有时使用文本确定性 UUID，避免每次解析生成随机 ID。
- `task/TaskAdapter.kt`
  - 修复已完成任务点击时本地 activated 状态与数据不一致。
- `Query.kt`
  - `clear()` 重置所有隐藏/显示/脚本/排序条件。
  - `hasFilter()` 纳入隐藏条件、脚本、排除方向等。
  - 旧 JSON 缺少 `HIDEHIDDEN` 时默认 `true`。
  - `initFromIntent()` 捕获 malformed JSON，避免外部 Intent 导致崩溃。
- `FilterOtherFragment.java`
  - 旋转状态保存补齐 `HIDEHIDDEN`。
  - 修复 getter 错用 `cbHideCompleted` 判断字段的问题。
  - 统一 `createAsThreshold` 默认值。
- `FilterActivity.kt`
  - Tab key 改为稳定常量 `prio/other/sort/script`。
  - 修复返回键重复 finish / 应用语义。
  - 修复 Widget 重配置时 `EXTRA_WIDGET_ID` 与 `EXTRA_APPWIDGET_ID` 错配。
- `QueryStore.kt`
  - 同名保存改为更新已有项，避免重复保存过滤器。
- `TodoApplication.kt`
  - 周期刷新使用独立 `requestCode=1` 与非唤醒 `ELAPSED_REALTIME`，避免覆盖每日闹钟或高频唤醒设备。
  - 固定通知对应任务失效时取消通知。
- `Simpletask.kt`
  - 首次初始化 DrawerToggle/layout manager/scroll listener，避免每次 onResume 泄漏。
  - 移除完成/取消完成回调重复 notify。
  - 应用 `ACTION_SEARCH` / `SearchManager.QUERY`。
  - 修复日历 Intent 覆盖 Activity 自身 Intent；日期解析与 ActivityNotFound/Security 异常保护。
  - Widget 点击改为传递稳定 task id，同时保留旧行号兼容。
- `AppWidgetService.kt` / `Constants.kt`
  - 增加稳定任务 ID extra。
- `cloudless/.../LoginScreen.kt`
  - 全文件访问权限结果改由 `onActivityResult` 处理。
- `AddTaskBackground.kt` / `AddLinkBackground.kt`
  - 修复后台任务 action/type 判断、空内容 finish、后台串行添加、分享后编辑路径。
- `CalendarSync.kt`
  - 修复提醒分钟数方向，确保 `Reminders.MINUTES` 为正且提醒早于事件。
- `util/Util.kt`
  - 修复 `addHeaderLines()` 逻辑运算符优先级与越界。
  - `createCachedFile()` 每次覆盖写入。
  - 修复硬件 Enter 键 action/keyCode 混用。
  - 多选对话框新项目按空白拆分。

### 第二阶段：交互与性能优化

- `Simpletask.kt`
  - 搜索输入 200ms 防抖，提交时立即应用。
  - 保存过滤器显示当前生效 `✓` 标记；当前过滤器按 JSON 匹配。
  - 保存过滤器删除增加确认；新增每行“更多”按钮。
  - 快速筛选抽屉三态：未选 / 包含 / 排除。
  - 筛选栏改为可移除 Filter Chips（包含/排除、优先级、搜索、隐藏选项等）。
  - 删除任务支持 Snackbar Undo。
  - 完成任务支持 Snackbar Undo。
  - 选择模式统一为顶部单工具栏；底部旧 toolbar 保持隐藏。
  - 选择模式颜色改为主题 `colorPrimaryDark`。
  - 通知 Android 13+ 权限申请流程，授权后继续固定任务；循环结束后统一清理选择。
  - 预测返回迁移到 `OnBackPressedDispatcher`。
  - 任务点击逻辑：无选择时打开单任务编辑；已有选择时切换选择；长按进入选择；拖拽手柄显式启动拖拽。
- `task/TaskAdapter.kt`
  - 过滤/排序移到后台单线程执行，增加 generation token 防止旧结果覆盖新结果。
  - 支持长按选择回调与拖拽手柄触摸回调。
  - `@context`/`+project` 颜色使用主题 `textColorSecondary`。
- `task/DragTasksCallback.kt`
  - 关闭默认长按拖拽，改由手柄启动。
- `res/layout/list_item.xml`
  - 新增 `drag_handle` 右侧拖拽手柄。
- `res/layout/main.xml`
  - 新增 `filter_chips` 横向滚动容器。
  - `selection_fab` 初始 `gone`，FAB 增加 `contentDescription`。
- `res/menu/task_context_actionbar.xml`
  - 合并原顶部/底部选择工具栏菜单项。
- 新增资源/适配器：
  - `drawable/ic_drag_handle.xml`
  - `drawable/ic_more_vert.xml`
  - `drawable/bg_filter_chip.xml`
  - `layout/saved_filter_item.xml`
  - `adapters/SavedFilterAdapter.kt`
  - `adapters/FilterTriStateAdapter.kt`
- `Query.kt`
  - 新增 `contextsExclude`、`projectsExclude` 及 JSON 序列化/解析/清除/过滤。
  - 原 `contextsNot`/`projectsNot` 仍保持兼容。
- `Preferences.kt`
  - Edge-to-edge insets 工作区条件从仅 Android 15 扩展到 Android 15+。
- `HelpScreen.kt` / `FilterActivity.kt` / `AddTask.kt`
  - 迁移到 `OnBackPressedDispatcher`。
- `util/Util.kt`
  - 新增 `resolveThemeColor()`。
- `styles.xml`
  - `SimpleSelectionBar` 背景改为 `?attr/colorPrimaryDark`。
- `strings.xml`
  - 新增撤销、通知权限、拖拽手柄、更多选项、筛选 Chip、删除过滤器等字符串。

## 测试

- 已有测试：`TTaskTest`、`BugsTest`、`UtilTest`
- 新增：`app/src/test/java/nl/mpcjanssen/simpletask/Phase1RegressionTest.kt`
  - `Query.clear()` / `hasFilter()` 完整重置
  - 排除条件触发过滤及清除
  - `Task` 稳定 ID 与 `uuid:` 优先规则
  - 单一 `in_future` 排序不会导致表头生成越界

## 需要注意/未完成事项

1. **FilterActivity 编辑器尚未展示 `contextsExclude`/`projectsExclude`**  
   主界面快速筛选三态和 Filter Chips 已支持排除条件；但 `FilterActivity` 的列表 Fragment 只编辑 `contexts`/`projects`。加载已有排除条件时字段会保留，但编辑器中没有对应勾选/排除 UI，后续可补充。

2. **完整 edge-to-edge 全页面 insets 尚未统一**  
   当前主体布局已有 `fitsSystemWindows="true"`，`Preferences` 已覆盖 Android 15+，`Simpletask` 仍有 `window.statusBarColor` 兼容代码；若要彻底适配 targetSdk 37，建议统一用 `enableEdgeToEdge()` + insets listener 处理所有页面并移除旧状态栏颜色设置。

3. **深色/黑色主题细节仍可继续整理**  
   已替换选择栏和任务 tag/list 颜色为部分主题属性，但 `AppWidgetService`、部分 palette/drawable 仍使用固定颜色，可后续统一。

4. **构建版本自增逻辑**  
   `app/build.gradle.kts` 在 task 名包含 `assemble`/`install` 时递增 patch。若分别执行 color 与 mono 两次构建，可能产生不同版本号；需要保证同一构建调用同时生成两个版本，或后续修改构建脚本按批次共享版本号。`build`/`bundle` 任务名当前不会被检测。

5. **增量 Kotlin 编译异常**  
   修改某些 Kotlin 文件后，普通增量编译曾短暂出现跨文件 unresolved reference；使用 `--rerun-tasks` 或 clean 后正常。遇到类似问题先执行完整重编译确认。

6. **运行时 UI 未在真机验证**  
   目前验证了 Kotlin/Java 编译和单元测试；新增的拖拽手柄、三态抽屉、Filter Chips、Snackbar Undo、Material 布局和预测返回建议在设备/模拟器上手动过一遍。

## 主要改动文件

```text
app/build.gradle.kts (版本自增规则重写)
gradle/libs.versions.toml (依赖变更)
app/src/main/java/nl/mpcjanssen/simpletask/Simpletask.kt
app/src/main/java/nl/mpcjanssen/simpletask/Query.kt
app/src/main/java/nl/mpcjanssen/simpletask/FilterActivity.kt
app/src/main/java/nl/mpcjanssen/simpletask/FilterOtherFragment.java
app/src/main/java/nl/mpcjanssen/simpletask/TodoApplication.kt
app/src/main/java/nl/mpcjanssen/simpletask/AddTask.kt
app/src/main/java/nl/mpcjanssen/simpletask/AddTaskBackground.kt
app/src/main/java/nl/mpcjanssen/simpletask/AddLinkBackground.kt
app/src/main/java/nl/mpcjanssen/simpletask/AppWidgetService.kt
app/src/main/java/nl/mpcjanssen/simpletask/CalendarSync.kt
app/src/main/java/nl/mpcjanssen/simpletask/MarkTaskDone.kt
app/src/main/java/nl/mpcjanssen/simpletask/HelpScreen.kt
app/src/main/java/nl/mpcjanssen/simpletask/Preferences.kt
app/src/main/java/nl/mpcjanssen/simpletask/QueryStore.kt
app/src/main/java/nl/mpcjanssen/simpletask/Constants.kt
app/src/main/java/nl/mpcjanssen/simpletask/task/Task.kt
app/src/main/java/nl/mpcjanssen/simpletask/task/TodoList.kt
app/src/main/java/nl/mpcjanssen/simpletask/task/TaskAdapter.kt
app/src/main/java/nl/mpcjanssen/simpletask/task/DragTasksCallback.kt
app/src/main/java/nl/mpcjanssen/simpletask/util/ActionQueues.kt
app/src/main/java/nl/mpcjanssen/simpletask/util/Util.kt
app/src/main/java/nl/mpcjanssen/simpletask/AppEvents.kt (new)
app/src/main/java/nl/mpcjanssen/simpletask/TasksRepository.kt (new)
app/src/main/java/nl/mpcjanssen/simpletask/MainViewModel.kt (new)
app/src/main/java/nl/mpcjanssen/simpletask/FilterViewModel.kt (new)
app/src/main/java/nl/mpcjanssen/simpletask/usecase/ArchiveOps.kt (new)
app/src/main/java/nl/mpcjanssen/simpletask/usecase/ReminderCalculation.kt (new)
app/src/main/java/nl/mpcjanssen/simpletask/util/StableIds.kt (new)
app/src/main/java/nl/mpcjanssen/simpletask/adapters/FilterTriStateAdapter.kt (new)
app/src/main/java/nl/mpcjanssen/simpletask/adapters/SavedFilterAdapter.kt (new)
app/src/cloudless/java/nl/mpcjanssen/simpletask/remote/FileStore.kt
app/src/cloudless/java/nl/mpcjanssen/simpletask/remote/LoginScreen.kt
app/src/main/res/layout/main.xml
app/src/main/res/layout/list_item.xml
app/src/main/res/layout/saved_filter_item.xml (new)
app/src/main/res/menu/task_context_actionbar.xml
app/src/main/res/values/strings.xml
app/src/main/res/values/styles.xml
app/src/main/res/drawable/bg_filter_chip.xml (new)
app/src/main/res/drawable/ic_drag_handle.xml (new)
app/src/main/res/drawable/ic_more_vert.xml (new)
app/src/test/java/nl/mpcjanssen/simpletask/Phase1RegressionTest.kt (new)
app/src/test/java/nl/mpcjanssen/simpletask/usecase/ArchiveOpsTest.kt (new)
app/src/test/java/nl/mpcjanssen/simpletask/usecase/ReminderCalculationTest.kt (new)
app/src/test/java/nl/mpcjanssen/simpletask/util/StableIdsTest.kt (new)
```

## 第三阶段进度（架构与功能）

### 3.1 事件总线与依赖引入（已完成）

- `gradle/libs.versions.toml` / `app/build.gradle.kts`
  - 新增 lifecycle-viewmodel-ktx、lifecycle-runtime-ktx、viewpager2、kotlinx-coroutines-android 依赖。
  - 移除 `androidx.localbroadcastmanager` 依赖。
- 新增 `AppEvents.kt`
  - 使用 `MutableSharedFlow<AppEvent>` / `SharedFlow` 作为应用内事件总线。
  - 事件包含 TaskListChanged、SelectionChanged、SyncStart/Done、UpdateStateIndicator、ThemeChanged、DatebarSizeChanged、MainFontSizeChanged、AuthFailed、FileSync、UpdateWidgets。
- `util/Util.kt`
  - 将原 `broadcastXxx(LocalBroadcastManager)` 改为无参函数，内部 `AppEvents.emit(...)`。
- `TodoApplication.kt`、`AddTask.kt`、`Preferences.kt`、`Simpletask.kt`、`AlarmReceiver.kt`、`FileStore.kt`、`IFileStore.kt`、`TodoList.kt`、`FilterActivity.kt`、`ScriptConfigScreen.kt`
  - 去除 LocalBroadcastManager 发送/接收代码，改为 AppEvents 的 Flow 收集。
- 验证：`gradle :app:testColorDebugUnitTest --offline` 编译及单元测试通过。
- 注意：`Simpletask` 和 `TodoApplication` 目前直接用 `lifecycleScope` / `appScope` 收集事件，下一步引入 MainViewModel/Repository/StateFlow。

### 3.2 TasksRepository + MainViewModel + StateFlow（已完成）

- 新增 `TasksRepository.kt`
  - 封装任务列表写操作：reload、选择切换、全选、清除选择、完成/归档、完成撤销、取消完成、删除/恢复、优先级、延期、显示已完成开关、编辑任务。
  - Activity/ViewModel 通过 Repository 调用任务修改，不再直接操作 TodoList 写方法。
- 新增 `MainViewModel.kt`
  - `MainUiState` 包含 taskListVersion、selectionVersion、syncInProgress、changesPending、isOnline、fontVersion、themeVersion、datebarVersion、authFailedVersion。
  - 使用 `viewModelScope` 收集 `AppEvents.events`，通过 `MutableStateFlow.update` 归并事件。
  - 对外暴露 `StateFlow<MainUiState>` 和任务操作代理方法。
- `Simpletask.kt`
  - 使用 `ViewModelProvider` 获取 `MainViewModel`。
  - 用 `viewModel.uiState.collect` 替代直接事件收集，按版本号驱动列表刷新、选择刷新、同步进度、字体/主题重建、认证失败处理。
  - 任务完成、取消完成、优先级、延期、删除/撤销、恢复、显示已完成、全选、选择切换、编辑任务等改为调用 ViewModel/Repository。
- 验证：`gradle :app:testColorDebugUnitTest --rerun-tasks --offline` 编译及单元测试通过。

### 3.3 FilterActivity 迁移 ViewPager2 + FragmentStateAdapter + 共享 FilterViewModel（已完成）

- 新增 `FilterViewModel.kt`
  - 保存共享的 Query、初始 contexts/projects/priorities/sorts/tabTypes。
  - 提供 contexts/projects/priorities/other/sorts/script 更新方法。
  - 支持 `replaceQuery` 供加载已保存过滤器后重建编辑器。
- `res/layout/filter.xml`
  - `ViewPager` 迁移为 `androidx.viewpager2.widget.ViewPager2`。
- `FilterActivity.kt`
  - 使用 `ViewModelProvider` 获取共享 FilterViewModel。
  - 使用 `FragmentStateAdapter` 按 tab 动态创建 Fragment。
  - 使用 `TabLayoutMediator` 绑定 TabLayout 与 ViewPager2。
  - 使用 `ViewPager2.OnPageChangeCallback` 记录当前页，并在 onDestroy 反注册/分离。
  - 加载已保存筛选器时更新 FilterViewModel.query，并通过 `rebuildPager()` 重建 FragmentStateAdapter，避免 recreate 恢复旧 Fragment 状态。
- `FilterListFragment.kt`
  - 监听列表选择和反转 CheckBox，同步到 FilterViewModel。
  - 在 onSaveInstanceState/onDestroyView 同步状态。
- `FilterOtherFragment.java`
  - 监听所有 CheckBox，同步隐藏/阈值选项到 FilterViewModel。
  - onDestroyView 同步状态。
- `FilterSortFragment.kt`
  - 拖拽、删除、反向点击和销毁时同步排序到 FilterViewModel。
- `FilterScriptFragment.kt`
  - 在保存状态/销毁视图时同步脚本配置到 FilterViewModel。
- `FilterViewModel.replaceQuery()`
  - 同步更新 sort 列表，确保加载保存过滤器后排序页显示正确。
- 验证：`gradle :app:testColorDebugUnitTest --rerun-tasks --offline` 编译及单元测试通过。

### 3.4 任务列表 DiffUtil + 稳定 ID（已完成）

- `task/TaskAdapter.kt`
  - `init` 中启用 `setHasStableIds(true)`。
  - `getItemId()`：任务行用 `"task:" + task.id` 的哈希；表头行用 `"header:" + title` 的哈希；尾部空行用固定 `EMPTY_ITEM_ID`。
  - `setFilteredTasks()` 在后台线程计算新列表并用 `DiffUtil.calculateDiff` 求差量；主线程只做 `visibleLines` 替换与 `diffResult.dispatchUpdatesTo`，不再 `notifyDataSetChanged`。
  - 新增内部 `VisibleLineDiffCallback`：同类型判断用任务稳定 ID / 表头标题；内容相同判断用任务实例同一性或 `inFileFormat` + 选中态。
- `util/Util.kt` `addHeaderLines()`
  - 表头不再创建后修改 title；改为关闭分组时用最终 `title (count)` 重建实例，保证 DiffUtil 的表头项同一性可靠。
- `UtilTest`
  - 新增 `testAddHeaderLinesCountInTitle`，验证分组标题包含 `(数量)`。
- 验证：`gradle :app:testColorDebugUnitTest --rerun-tasks --offline` 通过。

### 3.5 统一用例与测试覆盖（已完成）

- 新增 `usecase/ArchiveOps.kt`
  - 纯函数：`archivedLines()` 生成归档行；`removeLines()` 多重集合语义移除 done.txt 行；`serialize()` 按 EOL 序列化。
  - 无 Android 依赖，可直接单元测试。
- 新增 `usecase/ReminderCalculation.kt`
  - 从 CalendarSync 提取提醒时间纯计算。
  - 保留上游公式：reminder = (event - reminderDays) + reminderTimeOfDay。
  - 修正 `numSecondsFrom` 方向：date4j 语义是 `a.numSecondsFrom(b) == b - a`，必须用 `reminderDate.numSecondsFrom(eventDate)` 才得到正值；并保留 `isInTheFuture` 与 `> 0` 双重保护。
  - 注意：第一阶段的“方向修复”实际改反了方向（导致不创建提醒），本项恢复原始正确方向并保留保护，已由测试固化。
- 新增 `util/StableIds.kt`
  - 统一从稳定任务 id 生成通知 id / PendingIntent requestCode 的入口。
- 重构调用方
  - `TodoList.archive()` / `undoComplete()` 改用 ArchiveOps，完成/归档/撤销共用同一实现。
  - `CalendarSync.Evt` 改用 ReminderCalculation。
  - `Simpletask.pinNotification()` 与 `MarkTaskDone` 改用 StableIds；`MarkTaskDone` 改经 TasksRepository 调用完成/归档。
- 新增测试
  - `ArchiveOpsTest`（6 例：文件格式、多重集合移除、顺序、空输入、序列化）。
  - `ReminderCalculationTest`（6 例：未来事件、date-only 事件、过去事件、提醒晚于事件、提醒等于事件起点、零天零时）。
  - `StableIdsTest`（3 例：确定性、与 String.hashCode 契约、不同 id 不同值）。
  - 首次运行发现并修正了 ReminderCalculation 方向错误与 ArchiveOps 测试预期错误。
- 验证：`gradle :app:testColorDebugUnitTest --rerun-tasks --offline` 通过（44+ 用例）。
- 说明：Widget 刷新与文件存储的 Android 侧路径已统一到 AppEvents/FileStore 抽象，其 I/O 部分无法在 JVM 单测覆盖，需真机验证。

### 3.6 版本自增规则完善（已完成）

- `app/build.gradle.kts` 版本逻辑重写：
  - 触发范围：任务名以 `assemble` / `install` / `bundle` 开头，或等于 `build`（精确匹配，不再用子串误判 test 等任务）。
  - 构建失败不递增：配置阶段只计算候选版本用于本次构建；`version.properties` 仅在产物任务 `doLast` 成功执行后回写（每次调用只写一次，原子标志防并发）。失败则文件不变，下次重试用同一版本。
  - color/mono 共用版本：`version.properties` 新增 `lastBuildMillis` 与 `lastBuildVariants`（`main|icon|type` 变体键，逗号分隔）。同一补间（默认 10 分钟窗口）内，若本次请求与上次成功的变体仅互换了 icon flavor（color↔mono）且无交集，则复用上一版本号，并合并变体记录；第三次或超窗后正常递增。
  - 聚合任务 `build` / 无变体名时按 `*|*|*` 处理，保守递增。
  - 非产物调用（test/lint/help 等）完全不读写版本文件。
- 验证（遵守不本地编译 APK 规则）：
  - `gradle :app:assembleCloudlessColorDebug --dry-run --offline`：配置阶段正常，`version.properties` 保持 `2.0.6` 不变（dry-run 不执行 doLast，不写文件）。
  - `gradle :app:testColorDebugUnitTest --offline`：通过，版本文件不变。
  - 真实 assemble 的递增、批次复用、失败不递增行为需在允许构建的环境验证。

## 下一步建议

1. 真机/模拟器手动回归：
   - 任务点击编辑、长按选择、手柄拖拽排序（DiffUtil 刷新后滚动/动画）
   - 快速筛选三态与 Filter Chips 删除
   - 保存过滤器更多菜单、删除确认、✓ 当前标记；Filter 页加载已保存筛选后重建分页
   - 完成/归档撤销；日历提醒是否重新生成
   - 通知权限申请与固定通知完成
   - 预测返回行为
2. 补充 `FilterActivity` 对排除条件（contextsExclude/projectsExclude）的编辑 UI。
3. 统一全页面 edge-to-edge insets 和主题色。
4. 在允许构建的环境验证版本规则：连续 `assembleCloudlessColorRelease` + `assembleCloudlessMonoRelease` 共用版本；单独重复构建递增；失败重试不递增。
