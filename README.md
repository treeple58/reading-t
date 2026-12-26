# 阅读-T

**专注于书架、封面浏览和图书详情体验的 Legado 定制版。**

[![最新版本](https://img.shields.io/github/v/release/treeple58/reading-t?style=flat-square)](https://github.com/treeple58/reading-t/releases/latest)
[![许可证](https://img.shields.io/github/license/treeple58/reading-t?style=flat-square)](LICENSE)
[![Android 5.0+](https://img.shields.io/badge/Android-5.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/treeple58/reading-t/releases/latest)

**[下载最新 APK](https://github.com/treeple58/reading-t/releases/latest/download/Reading-T-release.apk)** · **[全部版本](https://github.com/treeple58/reading-t/releases)** · **[完整功能清单](Feature-Differences.md)**

## 界面预览

| 书脊书架 | NovelFlow 封面流 |
| :---: | :---: |
| ![书脊书架](docs/screenshots/bookshelf.jpg) | ![NovelFlow 封面流](docs/screenshots/novelflow.jpg) |

| 图书详情页（竖屏） | 图书详情页（横屏双栏） |
| :---: | :---: |
| ![图书详情页（竖屏）](docs/screenshots/book-detail.jpg) | ![图书详情页（横屏双栏）](docs/screenshots/book-detail-landscape.jpg) |

## 功能

### 书脊书架

- 书架以实体书脊、木板和书堆的形式呈现，支持分组标签、书挡和分组书堆。
- 顶部提供“继续阅读”卡片，包含封面、书名、作者、当前章节、进度和继续阅读按钮。
- 书脊宽度、高度、倾斜角度和颜色根据书名生成，并带有未读圆点、选中高亮、侧边高光和阴影。
- 可在 `T管理 → 书脊 → 细版书脊` 切换宽/细两种书脊。
- 支持夜间、日间和墨水屏主题配色。

### NovelFlow 封面流

- 开启路径：`T管理 → 显示 → NovelFlow封面流`。
- 横屏自动进入封面流，竖屏自动恢复普通界面；封面流内隐藏底部导航栏。
- 左上角为“发现 / 订阅 / 我的”，中间为当前分组（默认“全部书籍”），右上角为搜索和更多菜单。
- 封面横向排列，中间封面放大，两侧缩小；中间封面下方显示渐隐镜像倒影。
- 点击中间封面直接进入阅读；点击两侧封面将其移到中间；点击“详情页”进入图书详情。
- 显示当前分组、阅读进度、书名和作者，并支持按分组筛选。
- 顶部入口可跳转到对应主页面；回到书架页或切换方向后恢复自动进入封面流。

### 自定义书脊和封面

- 从图书详情菜单或书架多选的单本书菜单进入。
- 封面支持 5:7 裁切，书脊支持 1:3.5 裁切；支持实时预览和恢复默认。
- 书脊宽度支持 50%～150% 缩放。
- 提供“复制书脊生成提示词”，方便根据封面生成配套书脊。
- 支持“改为简洁封面”：按当前默认书脊配色、书名和作者生成横排书名简洁封面。
- 自定义封面和书脊在换源后保留，删除书籍时自动清理对应文件。

### 图书详情页

- 竖屏为单栏布局；横屏为左右等宽两页。
- 横屏左页：大封面、书名、作者、来源、换源、设置分组、阅读进度，以及底部的阅读和删除书籍。
- 横屏右页：目录，保留卷/章数量、当前章节标记和加载/空/错误/重试状态。
- 目录排序改为纯文字显示；横屏右页目录不显示顶部分隔线。
- 封面点击可查看大图并支持保存到相册，长按可更换封面来源。

### 主题

- 全新安装默认显示白天主题。
- 默认日间配色：主色调 `#795548`、强调色 `#340D0C`、背景色 `#F5F5F5`、底部操作栏 `#EEEEEE`。
- 默认夜间配色：主色调 `#13191B`、强调色 `#FBECE8`、背景色 `#212121`、底部操作栏 `#303030`。
- 已有用户保存的主题设置优先于新默认值；可在“我的 → 主题设置”中调整。

### 分组与批量管理

- 分组编辑弹窗直接列出组内书籍，支持添加、移除和从书架选择书籍。
- 分组选择支持单选，也支持只显示启用中的分组。
- 书脊书架支持多选：批量改分组、批量删除，以及单本进入自定义书脊和封面。

### 主界面与图片保存

- 发现、订阅页的搜索入口收进标题栏菜单，搜索框自适应可用宽度。
- 底部导航栏和系统导航栏颜色统一跟随主题色。
- 图片查看器支持将图片保存到相册的 `Pictures/阅读` 目录。
- 设置中新增 `T管理`，集中放置 `NovelFlow封面流` 和 `细版书脊` 开关。

## 下载与安装

从 [Releases](https://github.com/treeple58/reading-t/releases) 下载最新版：

- 包名：`io.legado.app.release`
- Android 5.0+
- 首次安装默认显示白天主题
- 后续更新请使用同一签名版本覆盖安装，以保留本地数据

如果设备上已经安装了其他签名的同包名版本，需要先备份数据再处理安装冲突。阅读-T 不提供书源或正文内容，书源、订阅源等内容需要自行导入。

## 构建

环境要求：JDK 17、Android SDK。

```bash
git clone https://github.com/treeple58/reading-t.git
cd reading-t
./gradlew :app:assembleAppDebug
```

Release 签名可在本机 Gradle 配置中设置以下属性，然后执行 `:app:assembleAppRelease`：

```properties
RELEASE_STORE_FILE=
RELEASE_STORE_PASSWORD=
RELEASE_KEY_ALIAS=
RELEASE_KEY_PASSWORD=
```

不要把 keystore 或签名密码提交到仓库。

## 来源与许可

阅读-T 基于 [Legado / 开源阅读](https://github.com/gedoor/legado) 修改，是第三方非官方版本；基础阅读能力沿用上游。本项目遵循 **GNU GPL v3**，许可证见 [LICENSE](LICENSE)。第三方组件 uCrop 的 Apache-2.0 声明见 [app/src/main/assets/LICENSE.md](app/src/main/assets/LICENSE.md)。

原项目作者及贡献者不为此改版提供支持。问题反馈请使用 [Issues](https://github.com/treeple58/reading-t/issues)。
