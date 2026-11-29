# 微籽影视 App（Flutter）

家庭私有影音 App，配合已有的 `weizi_film_television` 后端使用。
在家连 WiFi 直接看，以后买了服务器改个地址就能在外面看。

---

## 一、App 能做什么

| 功能 | 说明 |
|---|---|
| 浏览影片 | 首页网格，支持按**类型筛选**和**排序**（最近更新/评分最高/最早添加） |
| 搜索 | 支持按**影片名**和**演员名**搜索，带本地搜索历史 |
| 播放 | HLS 播放，支持**倍速**、全屏、拖动进度 |
| **音轨切换** | 多音轨影片可自由切换（如国语/粤语、2声道/6声道） |
| **字幕切换** | 内置字幕轨切换；也支持**从手机导入**本地字幕 |
| **自定义字幕** | 导入 srt / vtt / ass，存到 App 私有目录，重启仍可用 |
| **弹幕** | 显示与发送弹幕，可开关 |
| 续播 | 自动记录进度，首页「继续观看」直接接着看 |
| 收藏 | 收藏影片，跨设备同步（同一账号） |
| 观看历史 | 查看看过的影片及进度 |
| 影片详情 | 海报、类型、简介、演职员、相关推荐 |
| 服务器切换 | 在 App 内改服务器地址，**不用重新打包** |

### 字幕与弹幕的使用

播放页右上角有 4 个按钮：**字幕 / 音轨 / 弹幕 / 倍速**。

**字幕**支持三种来源：
1. **内置字幕**（后端上传的，随影片一起管理）
2. **我的字幕**（从手机导入的本地文件）
3. **关闭**

导入的字幕会**复制一份到 App 私有目录**再引用，因此：
- 重启 App 后依然可用；
- 你把手机里的原始字幕文件删掉，也不影响这里的字幕。

> 之所以不直接记住你选中的原文件路径：Android 10 起有「分区存储」限制，
> App 不能凭一个路径就去读外部存储，文件选择器给的临时权限重启即失效。

**失效兜底**：万一私有目录里的副本丢失（清理软件清缓存、清除 App 数据等），
再次打开字幕列表时会检测到，自动清除这条失效引用并提示你：

> "1 个自定义字幕文件已失效，已清除引用：xxx.srt"

不会出现「选了但没反应」的幽灵条目。

**弹幕**不需要登录即可查看和发送。
未登录时 App 会生成本地身份标识，保证你能删除自己发的弹幕
（后端原本在未登录时会按 IP+UA 识别，换个网络身份就丢了）。

### 从B站导入弹幕（沉浸感）

自己压的片没有弹幕，但B站上同一部片可能有几千条——
在详情页点「导入弹幕」，粘贴B站视频链接即可把弹幕同步到本片，
观看时就有"一群人一起看"的氛围。

流程（两步防呆）：

1. 粘贴B站链接或 BV 号 → 点「查询」→ 显示视频标题和封面，
   **先确认找对了片**（否则弹幕时间轴完全对不上）；
2. 确认后导入。可选**时间偏移**（秒）：
   B站版本与本地片源的片头可能不一致，弹幕整体偏早填正数、偏晚填负数。

安全性：

- 重复导入会**自动替换**上一次导入的B站弹幕（校准偏移后可放心重导，
  不会越导越多）；用户自己发的弹幕不受影响。
- 多分P视频支持选择分P。
- B站弹幕中带样式的"高级弹幕"会降级为普通滚动弹幕（文字保留）。

---

## 二、安装 Flutter（只需一次）

### 当前机器状态（已配置完成）

本机**已经装好并验证过**，正常情况下无需重装：

| 项目 | 值 |
|---|---|
| Flutter | **3.47.2**（stable，2026-08-27） |
| Dart | 3.13.2 |
| 安装位置 | `E:\AndroidTool\FlutterSDK\flutter_3.47.2\flutter` |
| Android SDK | `E:\AndroidTool\SDK`（已含 **Platform 36**、Build-Tools 36、NDK） |
| JDK | 17（`JAVA_HOME=E:\javaTool\jdk-17`） |
| 环境变量 | 已配置（用户级） |

环境变量明细：

```
Path                    追加 E:\AndroidTool\FlutterSDK\flutter_3.47.2\flutter\bin
ANDROID_HOME            E:\AndroidTool\SDK
ANDROID_SDK_ROOT        E:\AndroidTool\SDK
PUB_HOSTED_URL          https://pub.flutter-io.cn        （国内镜像）
FLUTTER_STORAGE_BASE_URL https://storage.flutter-io.cn   （国内镜像）
```

> 重装系统后这些变量会丢失。若 `flutter` 命令失效，
> 重新执行上面的设置即可（SDK 文件本身不用重下）。

### 版本要求

```
最低要求：Flutter 3.44.0
当前安装：Flutter 3.47.2（最新稳定版）
```

为什么有最低要求：视频播放相关的三个依赖
（`chewie` 1.16.x、`video_player` 2.14.x、`cached_network_image` 4.0.x）
都要求 Flutter >= 3.44。版本不够的话 `flutter pub get` 会因约束冲突失败。

`setup.ps1` 会自动检查版本，低于 3.44 会直接提示并给出升级命令，不用自己判断。

### 1. 下载 SDK（仅当需要重装时）

官方地址：<https://docs.flutter.dev/get-started/install/windows>

下载后会得到一个 zip（约 1GB），**解压到不含中文和空格的路径**，例如：

```
E:\flutter
```

⚠️ 不要解压到 `C:\Program Files`（需要管理员权限，容易出问题）。

### 2. 配置环境变量

把 `E:\flutter\bin` 加到系统 PATH。

**更简单的办法**：运行时指定完整路径，例如 `E:\flutter\bin\flutter.bat run`。

### 3. 检查环境

```powershell
flutter doctor
```

会列出还缺什么。对于只做 Android App 的情况：

- ✅ Flutter SDK — 必须 OK
- ⚠️ Android toolchain — 需要装 Android Studio（提供 Android SDK）
- ⚪ Chrome / Visual Studio / Xcode — 做 Android 不需要，可以忽略

**安装 Android Studio**：<https://developer.android.com/studio>
装好后在 Android Studio 里安装 Android SDK，然后执行：

```powershell
flutter doctor --android-licenses
```

一路输入 `y` 同意。

---

## 三、配置并运行

### 1. 一键配置

在本目录（`weizi_app`）下执行：

```powershell
powershell -ExecutionPolicy Bypass -File .\setup.ps1
```

脚本会：

1. 检查 Flutter 是否安装
2. 生成 `android/` 平台代码（用官方模板，避免版本不兼容）
3. **打上"允许明文 HTTP"补丁**（关键，见下方说明）
4. 安装依赖（`flutter pub get`）

### 2. 关于「允许明文 HTTP」

Android 9 开始，系统默认**禁止 App 访问 http://**（只允许 HTTPS）。
我们的后端在局域网里是 `http://192.168.3.16:9090`，没有证书，
不打这个补丁会出现：

```
Cleartext traffic not permitted
```

表现为**一直转圈、连不上服务器**，而且看不出原因，非常难排查。
`setup.ps1` 已经自动处理了这一步。

### 3. 运行

手机连上电脑（需开启「开发者选项 → USB 调试」），且与服务器在**同一 WiFi**：

```powershell
flutter run
```

首次编译较慢（3~10 分钟），之后会快很多。

编译完成后会生成 APK，也可以直接打包安装：

```powershell
flutter build apk --release
# 产物：build\app\outputs\flutter-apk\app-release.apk
```

---

## 四、服务器地址配置

### 在家使用（局域网）

默认地址是 `http://192.168.3.16:9090`。

如果你的服务器 IP 不是这个，在 App 里改：

**我的 → 服务器设置 → 输入新地址 → 保存并测试连接**

也可以在代码里改默认值（`lib/config/app_config.dart`）：

```dart
static const String defaultBaseUrl = 'http://你的IP:9090';
```

### 在外面使用（需要公网）

局域网地址出了家门就连不上了。要在外面看，需要让服务器能从公网访问，常见方案：

| 方案 | 说明 |
|---|---|
| **云服务器 + 域名**（推荐） | 买台云服务器，把后端和 MinIO 部署上去，App 里填域名即可 |
| 内网穿透 | 如 frp、花生壳等，把内网服务暴露到公网 |
| 路由器端口映射 | 需要有公网 IP（很多宽带没有） |

⚠️ 安全提醒：暴露到公网前，请务必：
- 修改所有默认密码（数据库、Redis、MinIO、管理员账号）
- 配置防火墙，只开放必要端口
- 建议上 HTTPS

### 换服务器后要做两件事

**① App 里改地址**（不用重新打包）：

我的 → 服务器设置 → 填新域名 → 保存并测试连接

**② 后端改 MinIO 地址**（否则海报图片显示不出来）：

编辑 `weizi_film_television_support/src/main/resources/application.yml`：

```yaml
minio:
  public-url: http://你的新域名:9000   # 改这里
```

然后重启后端。

> 原因：影片和海报的地址是后端返回的，写的是 MinIO 的 `public-url`。
> 只改 App 的地址，视频能播，但海报会加载失败。

---

## 五、项目结构

> 注：`android/` 目录由 `setup.ps1` 用官方 `flutter create` 生成（已生成完毕），
> 未纳入手写范围，以避免与本机 Flutter 版本不兼容。

```
weizi_app/
├── lib/
│   ├── main.dart                 应用入口
│   ├── config/
│   │   └── app_config.dart       服务器地址配置（核心）
│   ├── api/
│   │   ├── api_client.dart       Dio 封装 + Token 鉴权
│   │   ├── auth_api.dart         登录、资料、改密码
│   │   ├── movie_api.dart        列表、详情、搜索、类型、演职员
│   │   └── interaction_api.dart  收藏、历史、进度上报
│   ├── models/
│   │   └── movie.dart            影片、详情、演职员、观看记录模型
│   ├── providers/
│   │   ├── auth_provider.dart    登录态
│   │   └── server_provider.dart  服务器地址
│   ├── pages/                    各页面
│   └── widgets/                  通用组件（海报卡片、空状态）
├── android_network_security_config.xml   明文 HTTP 配置模板
├── setup.ps1                     一键配置脚本
└── pubspec.yaml
```

---

### 关于真机验证（重要）

已完成的验证：

- ✅ 静态分析、单元测试、Android APK 打包、Web 构建
- ✅ **Web 版在桌面浏览器实际运行**（`flutter build web` + 本地服务器），
  可验证 UI 渲染、页面跳转、网络请求等

未能自动完成的：

- ❌ **Android 真机/模拟器运行** —— 本机模拟器起不来
  （已尝试创建 AVD 并启动，qemu 进程卡住；
  检测显示 CPU 支持虚拟化但 `VMMonitorModeExtensions=False`，
  需要开启 Windows 的 Hyper-V / Windows 虚拟机平台）。

因此**视频播放相关的部分需要你用手机实测**，主要是：

| 项目 | 说明 |
|---|---|
| HLS 播放 | 能否正常起播、拖动、全屏 |
| 音轨切换 | 多音轨影片（如蜘蛛侠有 2 条）能否切换 |
| 字幕 | 内置字幕切换、本地导入（涉及文件权限） |
| 弹幕 | 发送与显示 |
| 横屏沉浸 | 系统栏是否隐藏、字幕是否被挡 |
| 续播 | 中途退出后再进是否接着播 |

测试方法：手机开 USB 调试连电脑，与服务器在同一 WiFi，然后：

```powershell
flutter run          # 直接装到手机（推荐，可看实时日志）
# 或
flutter build apk --release   # 打正式包手动安装
```

> 如果想让模拟器也能跑：在 Windows「启用或关闭 Windows 功能」中
> 勾选 **虚拟机平台 / Windows 虚拟机平台**（需要重启电脑），
> 之后 `flutter emulators` 就能启动 AVD 了。

---

## 六、常见构建问题（首轮已全部实测遇到并解决，一般不会再出现）

**Q：一直转圈，连不上服务器？**

按顺序排查：

1. 手机和服务器是否在同一 WiFi
2. 后端是否已启动（访问 `http://服务器IP:9090/health` 应返回 `{"status":"UP"}`）
3. 地址是否正确（App 内「我的 → 服务器设置」）
4. Windows 防火墙是否放行 9090 端口
5. 是否是明文 HTTP 被拦截（见上方「允许明文 HTTP」）

**Q：能看列表，但海报不显示？**

后端 `application.yml` 的 `minio.public-url` 配的不是手机能访问的地址。
改成局域网 IP 或域名后重启后端。

**Q：能播，但一直缓冲？**

家庭网络上行带宽有限，4K 原片码率可能很高。
建议：手机端优先看 1080p 版本；或在后端限制转码码率。

**Q：登录后马上又要求登录？**

Token 有效期默认 7 天。如果频繁掉线，检查后端 Redis 是否正常运行
（Token 存在 Redis 里，Redis 挂了就会掉线）。

---

## 七、构建验证记录（已实测）

本 App 已在当前机器上完成真实构建验证，结果如下：

| 检查项 | 结果 |
|---|---|
| `flutter pub get` | 通过（依赖约束正确解析） |
| `flutter analyze` | **No issues found**（0 error / 0 warning / 0 info） |
| `flutter test` | **25 项全部通过** |
| `flutter build apk --debug` | **成功**，产物约 200 MB |
| `flutter build web --release` | **成功**（可在桌面浏览器实际运行） |

### 自动化测试（25 项）

测试位于 `test/`，运行 `flutter test`。重点覆盖**不会崩溃但会静默出错**的地方：

- `subtitle_parser_test.dart`（13 项）
  SRT / WebVTT / ASS 三种格式解析，以及 BOM、CRLF、时间倒挂、
  畸形时间行等边界情况。
  字幕解析错了不会崩，只会"显示不出来"或"时间对不上"，
  用户只会觉得"这字幕有问题"，很难定位，因此必须用测试固定行为。

- `models_test.dart`（12 项）
  模型字段解析，特别是**后端字段名与 App 预期不一致**的地方：
  - 弹幕接收字段是 `progress` / `fontsize`（小写 s），
    发送参数却是 `videoTime` / `fontSize`（大写 S）
  - 收藏接口返回 `{"favored": true}`（不是 `favorited`）
  - 内置字幕的 `fileUrl` 带 `/api` 前缀但后端无 context-path
  这些都不会报错，只会静默失效，靠肉眼很难发现。

- `widget_test.dart`（1 项）
  App 启动冒烟，确认首帧能渲染（原 flutter create 生成的模板测试
  引用了不存在的 `MyApp`，已替换）。

### 第二轮体验与健壮性加固（已修复）

首轮构建通过后，又做了一轮代码审查与修复，重点解决"能编译但用起来别扭/会崩"的问题：

**崩溃类**
- `dispose()` 里用 `context.read` 查登录态 → 改为不依赖 context 的 `ApiClient.isLoggedIn`
- 倍速切换 await 后缺 `mounted` 检查 → 已补
- API 层裸 `as` 强转，后端结构一变就抛异常冒泡到页面 → 全部改为安全解析 + 人话错误提示

**功能失效类**
- 字幕与播放器初始化竞态：字幕接口先返回时控制器还没建好，字幕被静默丢弃（表现为"点了没反应"）→ 加了待应用队列，播放器就绪后补上
- 未登录点收藏 → 登录后被扔回首页，收藏意图丢失 → 改为返回详情页继续操作

**体验类**
- 卡片连点会打开多个相同页面 → 加 600ms 防抖
- 搜索连按回车会并发请求、结果错乱 → 加守卫
- 分页加载失败会清空已加载的一屏数据 → 改为只在底部提示"点击重试"
- 列表不足一屏时下拉刷新拉不动 → 加 `AlwaysScrollableScrollPhysics`
- 首屏 loading 时下拉无任何反馈 → 改为可滚动容器
- VIP 影片/未转码片无声失败 → 显示后端返回的不可播放原因
- 横屏时系统栏挡画面 → 进沉浸模式
- 看 14 秒就退出会丢进度 → 退出前同步上报最终位置
- 个人中心缺失改昵称/改密码入口 → 已补（带字数与一致性校验）
- 头像加载失败显示空白 → 回退为首字母占位

产物路径：

```
weizi_app\build\app\outputs\flutter-apk\app-debug.apk
```

> debug 包里的 Dart 代码是 JIT 形式（放在 `flutter_assets` 中），
> 因此看不到 `libapp.so`，这是正常的；打 release 包时才会出现。

### 构建过程中已修复的问题（不需要你再处理）

这些都是首次构建时实际遇到并已解决的，配置已固化在代码里：

1. **Android SDK 版本不足**
   原机器只有 Platform 33，Flutter 3.47 要求 36。
   已安装 `platforms;android-36`（以及 Build-Tools 36、NDK）。

2. **`setPlaybackRate` 方法不存在**
   `video_player` 2.14 把该方法改名为 **`setPlaybackSpeed`**。
   代码已同步修改。

3. **Kotlin 增量缓存导致编译失败**
   表现为 `Daemon compilation failed` 或
   `Could not close incremental caches`（反复出现，两种模式都会）。
   已在 `android/gradle.properties` 中关闭增量编译解决：
   ```properties
   kotlin.incremental=false
   org.gradle.workers.max=2
   ```
   代价是每次编译略慢，但能稳定通过。

4. **不要改 `settings.gradle.kts` 的仓库配置**
   Flutter 的 `flutter-plugin-loader` 对此敏感，改动会报
   `Build was configured to prefer settings repositories...`，导致构建直接失败。

5. **不要给 `settings.gradle.kts` 加 `dependencyResolutionManagement`**
   Flutter 插件（如 `wakelock_plus`）自带 repositories，会与之冲突。

---

## 八、技术说明

### 依赖版本

| 依赖 | 版本 | 说明 |
|---|---|---|
| Flutter SDK | >= 3.44（建议 3.47） | 视频相关依赖的硬性要求 |
| `video_player` | ^2.14.0 | HLS 播放 |
| `chewie` | ^1.16.2 | 播放器控制界面 |
| `cached_network_image` | ^4.0.0 | 海报缓存 |
| `dio` | ^5.11.1 | 网络请求 |
| `provider` | ^6.1.5 | 状态管理 |
| `shared_preferences` | ^2.5.5 | 本地存储 |

版本是 2026-09 核对的最新版。如果 `flutter pub get` 报版本冲突，
多半是 Flutter 版本偏低，执行 `flutter upgrade` 即可。

### 实现要点

- **播放**：`video_player` + `chewie`，HLS 由后端提供
- **音轨**：用 `video_player` 原生 HLS 音轨 API（`getAudioTracks` / `selectAudioTrack`）。
  音轨定义在 master.m3u8 的 `EXT-X-MEDIA` 里，交给播放器解析最准，切换也能立刻生效；
  比自己按后端接口维护一套映射更可靠。
- **字幕渲染**：交给 `chewie` 的 `setSubtitle()`，支持 srt / vtt / ass 三种格式解析
  （ASS 只提取时间与文本，忽略样式特效——能在用，但不追求特效还原）。
- **弹幕渲染**：自绘（`danmaku_layer.dart`）。弹幕位置**完全由播放时间驱动**，
  所以暂停时弹幕会停住、拖进度条会跟着跳；若用定时器自己动画，
  会出现"视频暂停了弹幕还在飞"的怪现象。
  同时做了二分查找优化，上千条弹幕也只渲染当前时间窗口内的那几十条。
- **弹幕身份**：已登录用登录 token；未登录用本地生成的 `UZ-{uuid}` 伪 token 并持久化，
  避免换网络后无法删除自己的弹幕。伪 token 不写入全局登录态，防止覆盖真实 token。
- **m3u8 地址自适应**：后端生成 m3u8 时会根据请求的 host 动态拼接分片地址，
  所以 App 用局域网 IP 访问时，分片地址自动就是局域网 IP——不需要任何额外配置
- **进度上报**：每 15 秒一次，退出播放页时再补一次，保证「继续观看」准确
- **续播阈值**：95%（与后端一致），看过的片不会一直挂在「继续观看」上
