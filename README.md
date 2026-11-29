# NotePad 记事本应用

基于 Android 官方早期 NotePad 示例改造的记事本应用，作为 Android 期中实验提交。

工程保留了原示例的 `ContentProvider + SQLite` 数据架构，并在此基础上完成了笔记时间显示、关键字搜索，以及界面美化、笔记分类、导出与备份等扩展功能。

## 一、功能清单

### 1. 基本要求

| 功能 | 说明 |
| --- | --- |
| 笔记列表显示时间 | 每条笔记卡片右下角显示最后修改时间，格式为 `yyyy-MM-dd HH:mm`，列表按修改时间倒序排列 |
| 笔记搜索 | 点击标题栏“搜索”展开搜索框，输入关键字后同时匹配笔记标题和正文内容，实时刷新列表 |

### 2. 扩展功能（共 3 项）

| 扩展功能 | 说明 |
| --- | --- |
| 美化 UI | 笔记列表改为圆角卡片式布局，显示标题、正文摘要、分类标签和时间；编辑页采用便签纸横线背景；提供蓝、绿、紫三套主题色可切换并持久保存 |
| 笔记分类与筛选 | 笔记新增“分类”字段，编辑页通过下拉框选择工作 / 学习 / 生活 / 其他；列表可按分类筛选，副标题同步显示当前分类与笔记数量 |
| 导出 / 备份与恢复 | 支持将全部笔记导出为 `txt` 文件（通过系统文件选择器保存），支持将笔记备份为 JSON 文件到应用目录，并可从备份恢复（恢复前有覆盖确认） |

## 二、界面截图

### 1. 笔记列表

卡片式列表展示标题、正文摘要、分类标签和最后修改时间，标题栏副标题显示笔记总数。

![笔记列表](docs/screenshots/01_note_list.png)

### 2. 搜索笔记

输入关键字后，同时搜索标题与正文并实时过滤结果。

![搜索笔记](docs/screenshots/02_search.png)

### 3. 分类筛选

在菜单中选择分类后，列表只显示该分类下的笔记。

![分类筛选](docs/screenshots/03_category_filter.png)

### 4. 编辑笔记

编辑页顶部可选择分类，正文区域为便签纸横线样式，菜单中可保存或删除笔记。

![编辑笔记](docs/screenshots/04_editor.png)

分类下拉框：

![分类下拉框](docs/screenshots/05_category_spinner.png)

### 5. 主题切换

提供蓝色、绿色、紫色三套主题，切换后立即生效并保存设置。

![绿色主题](docs/screenshots/06_theme_green.png)

### 6. 备份与导出

备份成功后提示备份文件路径：

![备份成功](docs/screenshots/07_backup.png)

导出时通过系统文件选择器保存为 txt 文件：

![导出笔记](docs/screenshots/08_export.png)

从备份恢复前会提示将覆盖当前笔记：

![恢复确认](docs/screenshots/09_restore_dialog.png)

## 三、技术实现

### 1. 数据存储

- `NotePadProvider` 继承 `ContentProvider`，底层使用 `SQLiteOpenHelper` 管理 `notes` 表。
- 数据库版本升级到 3，新增 `category` 字段；升级时使用 `ALTER TABLE` 保留原有笔记数据。
- `NotePad` 中定义 `notes` 表的 URI、字段名和默认排序规则，对外暴露标准 CRUD 接口。

### 2. 列表时间显示

- `NotesList` 查询 `_id、title、note、modified、created、category` 字段。
- 自定义 `CursorAdapter` 绑定卡片布局，用 `SimpleDateFormat("yyyy-MM-dd HH:mm")` 格式化 `modified` 字段。

### 3. 搜索

- 菜单中的 `SearchView` 监听文字变化，将关键字保存为查询条件。
- 查询条件拼接为 `title LIKE ? OR note LIKE ?`，通过 `ContentResolver.query` 交给 `ContentProvider` 执行，实现标题与正文的联合搜索。

### 4. 分类

- 编辑页 `Spinner` 读取 `categories` 数组，保存时把分类写入 `ContentValues`。
- 列表筛选把分类作为附加查询条件 `category = ?`，与搜索条件通过 `AND` 组合。

### 5. 导出与备份

- 导出：使用 `ACTION_CREATE_DOCUMENT` 让用户选择保存位置，在 `onActivityResult` 中通过 `ContentResolver.openOutputStream` 写入 UTF-8 文本。
- 备份：将全部笔记组装为 `JSONArray`，写入应用私有目录 `files/notepad_backup.json`。
- 恢复：读取 JSON，先清空现有笔记再逐条插入，恢复完成后刷新列表。

### 6. 界面美化

- 卡片使用圆角 `shape` 背景与 `elevation` 阴影，列表背景为浅灰色。
- 三套主题通过 `Theme.Material.Light` 派生样式实现，主色、状态栏色和强调色不同。
- 主题索引保存在 `SharedPreferences`，列表页与编辑页启动时读取并应用。

## 四、项目结构

```
AndroidMidterm
├── app
│   └── src/main
│       ├── java/com/example/android/notepad
│       │   ├── NotePad.java              // 数据库契约：URI、字段、排序
│       │   ├── NotePadProvider.java      // ContentProvider 与 SQLite 实现
│       │   ├── NotesList.java            // 列表、搜索、分类、主题、导出备份
│       │   ├── NoteEditor.java           // 笔记编辑与分类选择
│       │   ├── TitleEditor.java          // 标题编辑对话框
│       │   └── NotesLiveFolder.java      // 桌面 LiveFolder 支持
│       ├── res
│       │   ├── layout                    // 列表、卡片、编辑页布局
│       │   ├── menu                      // 列表菜单与上下文菜单
│       │   ├── drawable                  // 卡片、标签、图标资源
│       │   └── values                    // 颜色、主题、字符串
│       └── AndroidManifest.xml
├── docs/screenshots                      // README 运行截图
├── build.gradle
└── settings.gradle
```

## 五、运行方式

### 环境要求

- JDK 17 及以上（本工程使用 JDK 21 验证）
- Gradle 8.13（工程自带 Gradle Wrapper）
- Android Gradle Plugin 8.12.2
- Android SDK Platform 36、Build-Tools 36.0.0

### 编译

```bash
# Windows
gradlew.bat assembleDebug
```

生成的安装包位于：

```
app/build/outputs/apk/debug/app-debug.apk
```

### 安装运行

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.example.android.notepad/.NotesList
```

已在 Android 14（API 34）模拟器上完成安装与功能验证：笔记增删改、时间显示、搜索、分类筛选、主题切换、备份恢复与导出功能均正常。

## 六、说明

- 工程仓库地址：<https://github.com/fjnu-cse/NotePad>
- 原示例使用较旧的 `compileSdk 23`，本工程已升级到 `compileSdk 36 / minSdk 24 / targetSdk 34`，并移除了无法在新版 SDK 中编译的旧测试代码。
- 由于本机访问 Google Maven 受限，`build.gradle` 中增加了阿里云镜像，Gradle 发行包使用腾讯云镜像；如网络环境正常，可自行换回官方地址。
