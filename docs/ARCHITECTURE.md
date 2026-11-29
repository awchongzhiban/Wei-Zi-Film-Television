# 微字影视（WeiZi Film & Television）架构与流程说明

> 适用版本：当前仓库主干。本文聚焦「上传 → 转码切片 → 播放」主链路，以及字幕/音轨的处理方式。

## 1. 工程结构

```
weizi_film_television/                 # Maven 多模块聚合工程（Java 17 / Spring Boot 3.1.5）
├── weizi_film_television_stater/      # 启动模块，主类 com.weizi.WeiZiApplication（9090）
├── weizi_film_television_sys_admin/   # 管理端后端：上传入口、影片/剧集管理、播控接口
├── weizi_film_television_auth/        # 鉴权（JWT / Weizi-Authorization）
├── weizi_film_television_common/      # 核心处理：上传合并、ffmpeg 转码、HLS 切片、元数据、MinIO
├── weizi_film_television_support/     # 通用支撑配置（数据源等）
├── weizi_film_television_adouban/     # 豆瓣元数据抓取
└── sqlfile / weizi_film_television.sql

weizi_film_television_admin_frontend/  # 后台前端（Vue3 + Element Plus + Vite），可播放
weizi_film_television_user_frontend/   # 前台前端（Vue3 + Element Plus + Vite），已接入 hls.js 播放器、登录/上传/会员门控
```

## 2. 依赖服务（位于 E:\conmmonWare，开机自启）

| 服务 | 地址 | 说明 |
|---|---|---|
| MariaDB | 127.0.0.1:3307 | 库 `weizi_film_television`，`root/root` |
| Redis | 127.0.0.1:6379 | 无密码，缓存/会话 |
| MinIO | :9000 (API) / :9001 (WebUI) | bucket：`weizi-media`(源文件 / HLS 切片 / 拖动预览缩略图) / `weizi-image`(海报 / 头像) |

启动脚本：`E:\conmmonWare\start-all.bat` / `stop-all.bat`；`run-backend.bat` 命令行跑后端（mvn exec:java）。

## 3. 上传流程（前端分片 + 后端合并，断点续传）

1. 管理端计算文件 MD5，向 `UploadController` 查询已上传分片。
2. 前端按分片把文件块上传到 MinIO `slice/{md5}/{index}`（`saveChunk`，支持续传）。
3. 末片到达时调用 `composeFile`：用 MinIO 服务端 `compose object` 把分片合并成整文件，存入 `formal-file` 桶（`{md5}{ext}`）。

> 这里的「前端切片」是**上传分片（断点续传）**，分片最终合并回原文件，与下面的「交付切片」是两件事。

## 4. 转码 / 切片流程（后端 ffmpeg，HLS ABR）

`TranscodeTaskManager` 维护串行任务队列；`downloadAndSliceFile` 触发：

1. 从 MinIO `weizi-media` 下载源文件到本地临时目录（`downloadSliceFile`），或直接使用 MinIO 预签名 URL 让 ffmpeg 直连读取（`ffmpeg.use-minio-input-url: true`）。
2. `sliceFileWithFFmpeg` 调用 ffmpeg 生成 HLS：
   - **自适应码率（ABR）**：多分辨率变体 2160/1080/720/360，4K 档可直拷（`-c:v copy`），其余 `libx264` 重编码。
   - **单一音轨（默认/常见情况）**：音轨随视频封装进 ts（`-map 0:a` + `aac`）。
   - **多音轨（本次新增）**：视频与音轨解耦——视频变体不含音轨，每条音轨单独生成 `audio0.m3u8 / audio0_*.ts`，通过 ffmpeg hls muxer 的 `agroup` 在主播放列表（`output.m3u8`）中以 `#EXT-X-MEDIA:TYPE=AUDIO` 关联，播放器可无缝切换。
   - **切片时长与关键帧**：`ffmpeg.movie-slice-duration` 控制切片时长（默认 6s），并强制更密集关键帧（默认每 2s），兼顾 HLS 切片与拖动 seek 流畅度。
   - **拖动预览缩略图（类腾讯视频）**：转码完成后按 `ffmpeg.thumbnail-interval`(默认 5s) 抽帧，生成雪碧图 `sprite_*.jpg` 与 `thumbnails.vtt`，随切片一并上传 `weizi-media` 桶；抽帧源会**重新签发**预签名 URL（主转码耗时长，初始 URL 可能过期）。
3. `uploadSlicesToMinio` 把 `*.m3u8`、`*.ts`、`sprite_*.jpg`、`thumbnails.vtt` 上传回 `weizi-media` 桶。
4. 播放时 `UserMediaPlaybackController` 提供 m3u8 / 缩略图 VTT / 雪碧图服务：试看阶段由后端**真实截断** m3u8（保留 `EXT-X-ENDLIST`）控制可观看时长。

### 关键代码位置
- `common/.../utils/fileOperationUtils/FileOperationUtils.java`
  - `sliceFileWithFFmpeg`：编排 HLS 命令（多音轨分支见 `createMultiAudioHlsBuilder`）。
  - `getAudioStreamLanguages`：ffprobe 探测每条音轨语言（决定默认音轨与 EXT-X-MEDIA 语言属性）。
  - `extractEmbeddedSubtitles`：抽取内嵌**文本字幕**轨为独立 VTT（srt/ass/ssa/vtt/mov_text，图片字幕暂不支持）。

## 5. 字幕与音轨（用户可切换）

### 字幕（已支持）
- 内嵌文本字幕被抽取为独立 VTT 文件存 MinIO，并在 `ContentMediaTrackPO` 登记为字幕轨。
- `MediaMetaController.getPlaybackOptions` 返回 `subtitleTracks`；后台播放器 `ReMediaTrackPlayer` 通过 `<track>` 元素挂载外部 VTT 实现字幕切换与位置调节。

### 音轨（本次新增「可切换」）
- 之前只输出单条首选音轨（`syncInternalTracksForMovie` 被主动关闭），播放器无音轨切换。
- 现在：源文件含多条音轨时，后端生成 **demuxed 音频 HLS + EXT-X-MEDIA**，前端 `hls.js` 解析出 `audioTracks`，播放器新增「音轨」下拉，切换通过 `hls.audioTrack` 实现（Safari 走原生 `video.audioTracks`）。

> 结论（回答你的疑问）：音轨/字幕「拆成独立文件、用户可切换」是完全合理且已成型的做法。技术上用 ffmpeg `-map 0:a:N` / `-map 0:s:N` 分别抽流；但音轨**不要**抽成一个大音频文件让前端自行拼接，而是走 HLS 的 `EXT-X-MEDIA` 媒体播放列表——这样切换不重载视频、带宽自适应、与现有管线统一。

## 6. 播放器
- 后台 `ReMediaTrackPlayer/index.vue`（hls.js）：清晰度 / 字幕 / **音轨** 切换、字幕位置微调。
- 前台 `weizi_film_television_user_frontend/src/components/ReMediaTrackPlayer/index.vue`（从后台播放器移植并简化）：直连后端
  `http://localhost:9090`，支持清晰度（ABR）/ 音轨（`hls.audioTrack`）/ 字幕（内置 EXT-X-MEDIA + 外部 VTT `<track>`）切换。
  - 播放地址：`/admin/movie/get/movie/{movieMd5}/m3u8`（与后台同一后端，CORS `*`）。
  - 字幕能力：调用新增的 `/user/media/playback/options?movieMd5=` 获取外挂 VTT 列表。
  - 音轨能力：由 HLS 主播放列表 `EXT-X-MEDIA:TYPE=AUDIO` 经 hls.js 自动解析。

## 7. 如何运行
1. 启动依赖：`E:\conmmonWare\start-all.bat`（MariaDB/Redis/MinIO 已开机自启）。
2. 后端：IDEA 打开工程 → 选 `WeiZiApplication` 配置 Run；或命令行 `E:\conmmonWare\run-backend.bat`。
   - Maven home：`E:\apache-maven-3.8.8`（含阿里镜像与 D 盘本地仓库）。
   - SDK 17：`E:\javaTool\jdk-17`。
3. 前端：`admin_frontend` / `user_frontend` 下 `npm install && npm run dev`。

## 8. 前台（用户端）页面与 F 盘存储点

### 8.1 路由与页面（user_frontend）
- `/channel/choice`（首页）：影片卡片点击进入详情。
- `/detail/:movieMd5`（详情）：海报/简介/会员标识，「立即播放」或「登录后观看」。
- `/play/:movieMd5`（播放）：嵌入 `ReMediaTrackPlayer`，含**通用 5 分钟试看墙**（试看结束后按影片类型登录 / VIP 门控）。
- `/login`（登录/注册）：本地模拟登录（详见 8.3）。
- `/user`（个人中心，需登录）：上传投稿 + 我的投稿清单。

### 8.2 免费观看 vs 登录后限制（会员登录墙）

采用「**先通用试看、后按类型门控**」模型，更贴合视频网站习惯：

- **通用免费试看（所有人，含未登录 / 含 VIP 影片）**：后端 `UserMediaPlaybackController` 真实截断 m3u8，仅返回前 `playback-preview-seconds`（默认 300s = 5 分钟）的切片（保留 `EXT-X-ENDLIST`，不可绕过），前端播放到 5 分钟处暂停并弹出对应墙。
- **试看结束后门控**：
  - **免费影片（`isVip=false`）**：需**登录**才能继续看全集。
  - **会员影片（`isVip=true`）**：需 **VIP** 才能继续看全集（当前无 VIP 用户 / 影片，逻辑已预置）。
- **拖动预览（类腾讯视频）**：播放器悬停进度条时，调用 `thumbnails/{md5}/vtt` + `sprite/{sheet}`，按光标时间从雪碧图取对应小图显示。
- **上传投稿**：个人中心要求登录（`router.beforeEach` 守卫 + 页面内判断）。
- 说明：m3u8/ts 接口本身为 `permitAll`，门控由「**后端真实截断** + 前端墙」共同实现（演示/模拟）；生产环境应在播放接口补充 JWT 校验，按用户角色限制 VIP 内容。试看 m3u8 响应带 `Cache-Control: no-store`，避免登录后命中旧缓存继续播放。
- **播放热路径 Redis 缓存**（命中率极高，每次拖动/播放都读）：
  - `movie:meta:{md5}`：影片元数据，TTL 10min，影片更新/删除时失效（覆盖每个 `.ts`/`.m3u8` 请求的 `selectByMovieMd5` DB 查询）。
  - `playback:master:raw:{md5}`：原始 master 列表（静态），TTL 2h，按请求改写 URI（URI 含 host/port，不缓存改写结果）。
  - `playback:pl:full:{md5}:{chunk}` / `playback:pl:preview:{md5}:{chunk}`：完整 / 试看 m3u8（静态），TTL 1h，跳过 MinIO 读取与试看截断计算。
  - `playback:thumbs:vtt:{md5}`：缩略图 VTT（静态），TTL 2h。
  - 缓存读取/写入均 try-catch 包裹，Redis 异常回退 MinIO/DB，不影响播放。`.ts` 切片与雪碧图二进制不进 Redis（继续走 MinIO + HTTP 缓存）。

### 8.3 登录模型（模拟）
- 项目当前仅有管理员（Admin）账户体系，无独立会员（User）实体。
- 前台采用**本地模拟登录**：`src/stores/user.ts` 用 Pinia + `pinia-plugin-persistedstate` 把登录态持久化到 `localStorage`，并以 `Weizi-User-Authorization` 头随请求携带，与后台 `/user/**` 接口契约对齐。
- 注册/登录仅为本地演示，账号信息存浏览器本地，不落库。后续可接 `UserController` + 用户表做真实鉴权。

### 8.4 F 盘作为「服务器存储点」（模拟用户上传）
- 需求：用老旧机械盘 F 盘模拟「用户上传后保存到的服务器」。
- 实现：新增 `UserUploadController`（`/user/upload/file` 保存、`/user/upload/list` 清单），
  文件落地到 `application.yml` 中的 `user-storage.root`（默认 `F:/weizi_server_storage`）下的 `inbox/{yyyyMMdd}/{uuid}_{文件名}`，
  并维护 `inbox/manifest.json` 清单，供前台「我的投稿」读取。
- 该路径在 `/user/**` 下继承 `permitAll`；登录限制由前台把控，后续可接入用户令牌校验。

## 9. 已知限制 / 后续
- 图片字幕（PGS/dvbsub 等）暂未抽取，仅支持文本字幕。
- 多音轨 HLS 仅对新转码内容生效；历史已切片（单音轨封装）内容需重新转码才会支持切换。
- 前台登录为本地模拟，未与后端用户体系打通；试看已由后端真实截断 m3u8 实现，但 VIP 全集权限校验仍建议生产环境补 JWT 强校验。
- F 盘上传未做真实转码流水线接入（仅落盘 + 清单），如需「用户投稿→转码→可播放」需再对接 `TranscodeTaskManager`。
