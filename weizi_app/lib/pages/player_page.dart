import 'dart:async';

import 'package:chewie/chewie.dart';
import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:video_player/video_player.dart';

import '../api/api_client.dart';
import '../api/danmaku_api.dart';
import '../api/interaction_api.dart';
import '../api/media_api.dart';
import '../config/app_config.dart';
import '../models/danmaku.dart';
import '../models/media_track.dart';
import '../services/custom_subtitle_store.dart';
import '../theme/app_theme.dart';
import '../utils/subtitle_parser.dart';
import '../widgets/danmaku_layer.dart';

/// 播放页。
///
/// 能力清单：
/// - HLS 播放、倍速、续播、进度上报
/// - **音轨切换**（用 video_player 原生 HLS 音轨 API，最可靠）
/// - **字幕切换**（内置字幕轨 + 本地导入的自定义字幕，支持 srt/vtt/ass）
/// - **弹幕**（拉取、显示、发送）
///
/// 关于自定义字幕：导入时会把文件【复制】到 App 私有目录再引用。
/// 这样路径稳定、重启可用，用户删掉原文件也不受影响。
/// 同时仍保留失效检测：副本若丢失（清理软件/清数据），
/// 会自动从列表移除并提示用户（见 _loadCustomSubtitles）。
class PlayerPage extends StatefulWidget {
  final String movieMd5;
  final String title;
  final bool isVip;

  const PlayerPage({
    super.key,
    required this.movieMd5,
    required this.title,
    this.isVip = false,
  });

  @override
  State<PlayerPage> createState() => _PlayerPageState();
}

class _PlayerPageState extends State<PlayerPage> {
  VideoPlayerController? _videoCtrl;
  ChewieController? _chewieCtrl;

  bool _loading = true;
  String? _error;

  /// 不可播放的原因（来自后端 playable=false 时的 reason）
  String? _notPlayableReason;
  bool _resumed = false;

  Timer? _progressTimer;
  int _lastReportedSeconds = 0;
  final List<double> _rates = const [0.5, 0.75, 1.0, 1.25, 1.5, 2.0];
  double _currentRate = 1.0;

  /// 与后端"继续观看"一致的看完阈值（95%）
  static const int _finishPercent = 95;

  // ---------------- 音轨 ----------------
  List<VideoAudioTrack> _audioTracks = const [];
  String? _selectedAudioId;
  bool _audioTrackSupported = false;

  // ---------------- 字幕 ----------------
  List<MediaTrack> _subtitleTracks = const [];
  List<CustomSubtitle> _customSubs = const [];

  /// 当前字幕选择：null=不显示；'builtin:<trackId>'=内置；'custom:<path>'=自定义
  String? _activeSubtitleKey;
  bool _subtitleLoading = false;

  /// 待应用的字幕（等播放器就绪后再用）。
  ///
  /// 为什么需要它：initState 里 `_initPlayer()` 与 `_loadSubtitleTracks()` 是并行启动的，
  /// 而字幕接口通常比视频初始化快得多，先返回时 `_chewieCtrl` 还是 null，
  /// 直接 apply 会被静默丢弃 —— 表现为"默认字幕不生效"或"点了字幕没反应"。
  List<Subtitle>? _pendingSubtitles;
  String? _pendingSubtitleKey;

  // ---------------- 弹幕 ----------------
  List<Danmaku> _danmakuList = const [];
  bool _danmakuEnabled = true;
  bool _showDanmakuInput = false;
  final TextEditingController _danmakuCtrl = TextEditingController();

  @override
  void initState() {
    super.initState();
    SystemChrome.setPreferredOrientations([
      DeviceOrientation.landscapeLeft,
      DeviceOrientation.landscapeRight,
      DeviceOrientation.portraitUp,
    ]);
    // 进入沉浸模式：隐藏状态栏与导航栏。
    // 横屏看片时系统栏会占据宝贵的画面空间，
    // 且在全面屏上会挡住字幕，体验明显更好。
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
    _initPlayer();
    _loadSubtitleTracks();
    _loadCustomSubtitles();
    _loadDanmaku();
  }

  // ================================================================ 播放器初始化

  Future<void> _initPlayer() async {
    final baseUrl = await AppConfig.getBaseUrl();
    final token = ApiClient.token;
    final url = '$baseUrl/user/media/playback/m3u8/${widget.movieMd5}';

    try {
      final ctrl = VideoPlayerController.networkUrl(
        Uri.parse(url),
        httpHeaders: token != null && token.isNotEmpty
            ? {'Weizi-User-Authorization': token}
            : const <String, String>{},
      );
      await ctrl.initialize();

      if (!mounted) {
        await ctrl.dispose();
        return;
      }

      _chewieCtrl = ChewieController(
        videoPlayerController: ctrl,
        autoPlay: true,
        looping: false,
        aspectRatio: ctrl.value.aspectRatio,
        allowFullScreen: true,
        allowMuting: true,
        showControls: true,
        materialProgressColors: ChewieProgressColors(
          playedColor: AppTheme.brand,
          handleColor: AppTheme.brand,
          backgroundColor: Colors.white24,
          bufferedColor: Colors.white38,
        ),
        errorBuilder: (context, errorMessage) => _buildError(errorMessage),
      );

      setState(() {
        _videoCtrl = ctrl;
        _loading = false;
      });

      await _resumePlayback();
      await _loadNativeAudioTracks();
      // 播放器终于就绪，把此前排队等待的字幕应用上去
      _flushPendingSubtitle();
      _startProgressTimer();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = '视频加载失败：\n$e';
      });
    }
  }

  // ================================================================ 音轨

  /// 读取播放器原生的 HLS 音轨。
  ///
  /// 用原生 API 而不是后端 playback/options 的 audioTracks，是因为：
  /// HLS 的音轨定义在 master.m3u8 的 EXT-X-MEDIA 里，由播放器解析最准确，
  /// 切换也能立刻生效；走后端接口还得自己维护一套映射，容易和播放状态不同步。
  Future<void> _loadNativeAudioTracks() async {
    final ctrl = _videoCtrl;
    if (ctrl == null || !ctrl.value.isInitialized) return;

    try {
      final supported = ctrl.isAudioTrackSupportAvailable();
      if (!supported) {
        if (mounted) setState(() => _audioTrackSupported = false);
        return;
      }

      final tracks = await ctrl.getAudioTracks();
      if (!mounted) return;

      final selected = tracks.where((t) => t.isSelected).toList();

      setState(() {
        _audioTracks = tracks;
        _audioTrackSupported = tracks.length > 1;
        _selectedAudioId = selected.isNotEmpty ? selected.first.id : null;
      });
    } catch (e) {
      // 取不到音轨不算致命错误，静默降级为"不支持"
      if (mounted) setState(() => _audioTrackSupported = false);
    }
  }

  Future<void> _switchAudioTrack(VideoAudioTrack track) async {
    final ctrl = _videoCtrl;
    if (ctrl == null) return;
    try {
      await ctrl.selectAudioTrack(track.id);
      if (!mounted) return;
      setState(() => _selectedAudioId = track.id);
      _toast('已切换到音轨：${_audioTrackLabel(track)}');
    } catch (e) {
      _toast('音轨切换失败：$e');
    }
  }

  String _audioTrackLabel(VideoAudioTrack t) {
    final label = t.label?.trim();
    if (label != null && label.isNotEmpty) return label;
    final lang = t.language?.trim();
    if (lang != null && lang.isNotEmpty) return lang;
    return '音轨 ${t.id}';
  }

  // ================================================================ 字幕

  Future<void> _loadSubtitleTracks() async {
    final res = await MediaApi.playbackOptions(widget.movieMd5);
    if (!mounted || !res.isSuccess) return;

    // 先校验可播放性：不可播放时给出后端的原因，
    // 而不是让用户对着一个永远不会出画面的播放器发呆。
    // （未登录看 VIP 片只有试看时长，也属于这一类提示。）
    final opts = res.data;
    if (opts != null && !opts.playable) {
      final reason = opts.reason.trim();
      setState(() {
        _notPlayableReason = reason.isNotEmpty
            ? reason
            : '该影片暂时无法播放（可能还在转码，或需要会员权限）';
      });
    } else if (opts != null && opts.isVipOnly && opts.trialSeconds > 0) {
      _toast('本片为会员内容，未登录可试看 ${opts.trialSeconds ~/ 60} 分钟');
    }

    final subs = (opts?.subtitleTracks ?? const [])
        .where((t) => t.isSubtitle)
        .toList();

    setState(() => _subtitleTracks = subs);

    // 有默认字幕就自动启用（省得用户每次手动开）
    final def = subs.where((t) => t.isDefault).toList();
    if (def.isNotEmpty) {
      await _applyBuiltinSubtitle(def.first);
    }
  }

  /// 载入用户导入的自定义字幕。
  ///
  /// 这里同时完成"失效检测"：列表里若存在文件已被删除的记录，
  /// CustomSubtitleStore 会自动清掉并通过 onPruned 回调告诉本页，
  /// 由本页弹提示，避免界面上留一个"点了没反应"的幽灵条目。
  Future<void> _loadCustomSubtitles() async {
    // 先收集被清理掉的字幕名，await 之后再统一处理。
    // 不能直接在 onPruned 回调里引用下面的 list —— 那时 list 还未赋值完成，
    // Dart 会报 "referenced before declaration"。
    final pruned = <String>[];
    final list = await CustomSubtitleStore.listFor(
      widget.movieMd5,
      onPruned: (removed) => pruned.addAll(removed),
    );
    if (!mounted) return;

    if (pruned.isNotEmpty) {
      _toast('${pruned.length} 个自定义字幕文件已失效，已清除引用：${pruned.join('、')}');

      // 清掉的正好是当前在用的，就把字幕关掉，避免"选了但没反应"
      final key = _activeSubtitleKey;
      if (key != null && key.startsWith('custom:')) {
        final path = key.substring('custom:'.length);
        final stillExists = list.any((e) => e.savedPath == path);
        if (!stillExists) _clearSubtitle();
      }
    }

    setState(() => _customSubs = list);
  }

  Future<void> _applyBuiltinSubtitle(MediaTrack track) async {
    setState(() => _subtitleLoading = true);
    try {
      final baseUrl = await AppConfig.getBaseUrl();
      final url = track.resolveDownloadUrl(baseUrl);
      final res = await MediaApi.downloadSubtitleText(url);
      if (!mounted) return;

      if (!res.isSuccess || res.data == null) {
        _toast('字幕加载失败：${res.msg}');
        return;
      }

      final subs = SubtitleParser.parse(res.data!);
      if (subs.isEmpty) {
        _toast('该字幕没有可显示的内容');
        return;
      }

      _applySubtitles(subs, 'builtin:${track.trackId ?? track.label}');
    } catch (e) {
      if (mounted) _toast('字幕加载失败：$e');
    } finally {
      if (mounted) setState(() => _subtitleLoading = false);
    }
  }

  Future<void> _applyCustomSubtitle(CustomSubtitle item) async {
    setState(() => _subtitleLoading = true);
    try {
      // 先确认文件还在（用户可能在别处删了 / 清理软件清过）
      final subs = await SubtitleParser.parseFile(item.savedPath);
      if (!mounted) return;

      if (subs.isEmpty) {
        // 文件没了或解析不出内容：按用户要求提示并清掉这条引用
        _toast('字幕文件已失效，已清除：${item.displayName}');
        await CustomSubtitleStore.remove(item);
        await _loadCustomSubtitles();
        return;
      }

      _applySubtitles(subs, 'custom:${item.savedPath}');
    } catch (e) {
      if (mounted) _toast('字幕加载失败：$e');
    } finally {
      if (mounted) setState(() => _subtitleLoading = false);
    }
  }

  void _applySubtitles(List<Subtitle> subs, String key) {
    final chewie = _chewieCtrl;

    // 播放器还没就绪：先存起来，等 _initPlayer 完成后再应用。
    // 不能简单 return —— 那样字幕会被静默丢弃，用户看到"点了没反应"。
    if (chewie == null) {
      _pendingSubtitles = subs;
      _pendingSubtitleKey = key;
      setState(() => _activeSubtitleKey = key);
      return;
    }

    chewie.setSubtitle(subs);
    // setSubtitle 只塞数据，还要打开显示开关才会渲染
    chewie.showSubtitles = true;
    setState(() => _activeSubtitleKey = key);
  }

  /// 播放器就绪后，补上此前排队等待的字幕
  void _flushPendingSubtitle() {
    final subs = _pendingSubtitles;
    final key = _pendingSubtitleKey;
    if (subs == null || key == null) return;

    _pendingSubtitles = null;
    _pendingSubtitleKey = null;
    _applySubtitles(subs, key);
  }

  void _clearSubtitle() {
    final chewie = _chewieCtrl;
    if (chewie != null) {
      chewie.setSubtitle(const []);
      chewie.showSubtitles = false;
    }
    setState(() => _activeSubtitleKey = null);
  }

  /// 从手机里选一个字幕文件导入
  Future<void> _importSubtitleFile() async {
    try {
      // file_picker 12.x：选单个文件用 pickFile（返回 PlatformFile?），
      // 不再用 pickFiles + allowMultiple（后者已废弃）。
      final picked = await FilePicker.pickFile(
        type: FileType.custom,
        allowedExtensions: ['srt', 'vtt', 'ass', 'ssa'],
      );

      if (picked == null) return; // 用户取消
      final path = picked.path;

      if (path == null || path.isEmpty) {
        _toast('无法读取所选文件，请换个方式选择');
        return;
      }

      final item = await CustomSubtitleStore.importSubtitle(
        sourcePath: path,
        movieMd5: widget.movieMd5,
        displayName: picked.name,
      );

      if (!mounted) return;
      if (item == null) {
        _toast('字幕导入失败，请检查文件是否可读');
        return;
      }

      await _loadCustomSubtitles();
      await _applyCustomSubtitle(item);
      _toast('已导入并启用字幕：${item.displayName}');
    } catch (e) {
      _toast('导入失败：$e');
    }
  }

  // ================================================================ 弹幕

  Future<void> _loadDanmaku() async {
    try {
      final res = await DanmakuApi.list(movieMd5: widget.movieMd5);
      if (!mounted) return;
      if (res.isSuccess && res.data != null) {
        setState(() => _danmakuList = res.data!);
      }
    } catch (_) {
      // 弹幕拉不到不影响播放，静默失败即可
    }
  }

  Future<void> _sendDanmaku() async {
    final text = _danmakuCtrl.text.trim();
    if (text.isEmpty) return;

    final ctrl = _videoCtrl;
    final posMs = (ctrl != null && ctrl.value.isInitialized)
        ? ctrl.value.position.inMilliseconds
        : 0;

    final res = await DanmakuApi.send(
      content: text,
      videoTimeMs: posMs,
      movieMd5: widget.movieMd5,
    );

    if (!mounted) return;

    if (res.isSuccess) {
      _danmakuCtrl.clear();
      final created = res.data;
      if (created != null) {
        // 立刻并入本地列表，让用户马上看到自己发的弹幕
        setState(() => _danmakuList = List<Danmaku>.from(_danmakuList)..add(created));
      }
      _toast('弹幕已发送');
    } else {
      _toast(res.msg.isNotEmpty ? res.msg : '发送失败');
    }
  }

  // ================================================================ 续播与进度

  Future<void> _resumePlayback() async {
    if (_resumed) return;
    if (!ApiClient.isLoggedIn) return;

    final res = await InteractionApi.progress(widget.movieMd5);
    if (!mounted || res.data == null) return;
    if (_videoCtrl == null || !_videoCtrl!.value.isInitialized) return;

    final item = res.data!;
    final dur = _videoCtrl!.value.duration;
    final target = Duration(seconds: item.progressSeconds);

    final isFinished = dur.inSeconds > 0 &&
        (item.progressSeconds * 100) ~/ dur.inSeconds >= _finishPercent;

    if (item.progressSeconds > 10 && !isFinished && target < dur) {
      await _videoCtrl!.seekTo(target);
      _lastReportedSeconds = item.progressSeconds;
    }
    _resumed = true;
  }

  void _startProgressTimer() {
    _progressTimer?.cancel();
    _progressTimer = Timer.periodic(
      const Duration(seconds: AppConfig.progressReportIntervalSeconds),
      (_) => _reportProgress(),
    );
  }

  Future<void> _reportProgress() async {
    final ctrl = _videoCtrl;
    if (ctrl == null || !ctrl.value.isInitialized) return;
    // 用 ApiClient.isLoggedIn 而不是 context.read<AuthProvider>()：
    // dispose() 里也会调用本方法，而此时 element 已 deactivated，
    // 再用 context 查祖先会触发断言（"Looking up a deactivated widget's ancestor"）。
    if (!ApiClient.isLoggedIn) return;

    final pos = ctrl.value.position.inSeconds;
    final dur = ctrl.value.duration.inSeconds;
    if (dur <= 0) return;
    if (pos == _lastReportedSeconds) return;

    _lastReportedSeconds = pos;
    await InteractionApi.reportProgress(
      movieMd5: widget.movieMd5,
      progressSeconds: pos,
      durationSeconds: dur,
    );
  }

  // ================================================================ 倍速

  void _showRateSheet() {
    final ctrl = _videoCtrl;
    if (ctrl == null) return;
    showModalBottomSheet(
      context: context,
      backgroundColor: AppTheme.surface,
      builder: (ctx) {
        return SafeArea(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: _rates.map((r) {
              return ListTile(
                title: Text(
                  r == 1.0 ? '正常' : '${r}x',
                  style: TextStyle(
                    color: r == _currentRate ? AppTheme.brand : AppTheme.textPrimary,
                  ),
                ),
                trailing: r == _currentRate
                    ? const Icon(Icons.check, color: AppTheme.brand)
                    : null,
                onTap: () async {
                  // video_player 2.14 起方法名为 setPlaybackSpeed（旧版叫 setPlaybackRate）
                  await ctrl.setPlaybackSpeed(r);
                  // await 之后必须检查 mounted：用户可能已经退出播放页
                  if (!mounted) return;
                  setState(() => _currentRate = r);
                  if (ctx.mounted) Navigator.of(ctx).pop();
                },
              );
            }).toList(),
          ),
        );
      },
    );
  }

  // ================================================================ 字幕/音轨菜单

  void _showSubtitleSheet() {
    showModalBottomSheet(
      context: context,
      backgroundColor: AppTheme.surface,
      builder: (ctx) {
        return SafeArea(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              ListTile(
                leading: const Icon(Icons.block, color: AppTheme.textSecondary),
                title: Text(
                  '关闭字幕',
                  style: TextStyle(
                    color: _activeSubtitleKey == null
                        ? AppTheme.brand
                        : AppTheme.textPrimary,
                  ),
                ),
                trailing: _activeSubtitleKey == null
                    ? const Icon(Icons.check, color: AppTheme.brand)
                    : null,
                onTap: () {
                  _clearSubtitle();
                  Navigator.of(ctx).pop();
                },
              ),
              const Divider(height: 1),
              if (_subtitleTracks.isNotEmpty) ...[
                const Padding(
                  padding: EdgeInsets.fromLTRB(16, 12, 16, 4),
                  child: Align(
                    alignment: Alignment.centerLeft,
                    child: Text('内置字幕',
                        style: TextStyle(
                            color: AppTheme.textSecondary, fontSize: 12)),
                  ),
                ),
                ..._subtitleTracks.map((t) {
                  final key = 'builtin:${t.trackId ?? t.label}';
                  final active = _activeSubtitleKey == key;
                  return ListTile(
                    leading: const Icon(Icons.subtitles_outlined,
                        color: AppTheme.textSecondary),
                    title: Text(t.label,
                        style: TextStyle(
                            color: active
                                ? AppTheme.brand
                                : AppTheme.textPrimary)),
                    trailing: active
                        ? const Icon(Icons.check, color: AppTheme.brand)
                        : null,
                    onTap: () async {
                      Navigator.of(ctx).pop();
                      await _applyBuiltinSubtitle(t);
                    },
                  );
                }),
              ],
              if (_customSubs.isNotEmpty) ...[
                const Padding(
                  padding: EdgeInsets.fromLTRB(16, 12, 16, 4),
                  child: Align(
                    alignment: Alignment.centerLeft,
                    child: Text('我的字幕',
                        style: TextStyle(
                            color: AppTheme.textSecondary, fontSize: 12)),
                  ),
                ),
                ..._customSubs.map((c) {
                  final key = 'custom:${c.savedPath}';
                  final active = _activeSubtitleKey == key;
                  return ListTile(
                    leading: const Icon(Icons.file_present_outlined,
                        color: AppTheme.textSecondary),
                    title: Text(c.displayName,
                        style: TextStyle(
                            color: active
                                ? AppTheme.brand
                                : AppTheme.textPrimary)),
                    trailing: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        if (active)
                          const Icon(Icons.check, color: AppTheme.brand),
                        IconButton(
                          icon: const Icon(Icons.delete_outline,
                              color: AppTheme.textSecondary, size: 20),
                          onPressed: () async {
                            await CustomSubtitleStore.remove(c);
                            if (active) _clearSubtitle();
                            if (ctx.mounted) Navigator.of(ctx).pop();
                            await _loadCustomSubtitles();
                          },
                        ),
                      ],
                    ),
                    onTap: () async {
                      Navigator.of(ctx).pop();
                      await _applyCustomSubtitle(c);
                    },
                  );
                }),
              ],
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.add, color: AppTheme.brand),
                title: const Text('从手机导入字幕',
                    style: TextStyle(color: AppTheme.brand)),
                subtitle: const Text('支持 srt / vtt / ass',
                    style:
                        TextStyle(color: AppTheme.textSecondary, fontSize: 11)),
                onTap: () {
                  Navigator.of(ctx).pop();
                  _importSubtitleFile();
                },
              ),
            ],
          ),
        );
      },
    );
  }

  void _showAudioSheet() {
    showModalBottomSheet(
      context: context,
      backgroundColor: AppTheme.surface,
      builder: (ctx) {
        return SafeArea(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (!_audioTrackSupported)
                const Padding(
                  padding: EdgeInsets.all(24),
                  child: Text(
                    '该影片没有可切换的音轨，或当前设备不支持音轨切换。',
                    style: TextStyle(color: AppTheme.textSecondary),
                    textAlign: TextAlign.center,
                  ),
                )
              else
                ..._audioTracks.map((t) {
                  final active = _selectedAudioId == t.id;
                  return ListTile(
                    leading: const Icon(Icons.audiotrack,
                        color: AppTheme.textSecondary),
                    title: Text(
                      _audioTrackLabel(t),
                      style: TextStyle(
                          color:
                              active ? AppTheme.brand : AppTheme.textPrimary),
                    ),
                    trailing: active
                        ? const Icon(Icons.check, color: AppTheme.brand)
                        : null,
                    onTap: () {
                      Navigator.of(ctx).pop();
                      _switchAudioTrack(t);
                    },
                  );
                }),
            ],
          ),
        );
      },
    );
  }

  // ================================================================ 构建

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.black,
      appBar: AppBar(
        backgroundColor: Colors.black,
        title: Text(widget.title,
            style: const TextStyle(fontSize: 15, color: Colors.white)),
        actions: [
          // 字幕
          IconButton(
            icon: Icon(
              _activeSubtitleKey == null
                  ? Icons.subtitles_outlined
                  : Icons.subtitles,
              color: _activeSubtitleKey == null ? Colors.white : AppTheme.brand,
            ),
            tooltip: '字幕',
            onPressed: _showSubtitleSheet,
          ),
          // 音轨
          IconButton(
            icon: Icon(
              Icons.audiotrack,
              color: _audioTrackSupported ? AppTheme.brand : Colors.white,
            ),
            tooltip: '音轨',
            onPressed: _showAudioSheet,
          ),
          // 弹幕开关
          IconButton(
            icon: Icon(
              _danmakuEnabled ? Icons.comment : Icons.comment_outlined,
              color: _danmakuEnabled ? AppTheme.brand : Colors.white,
            ),
            tooltip: '弹幕',
            onPressed: () {
              setState(() {
                _danmakuEnabled = !_danmakuEnabled;
                if (_danmakuEnabled) {
                  _showDanmakuInput = true;
                } else {
                  _showDanmakuInput = false;
                }
              });
            },
          ),
          // 倍速
          IconButton(
            icon: const Icon(Icons.speed, color: Colors.white),
            tooltip: '倍速',
            onPressed: _showRateSheet,
          ),
        ],
      ),
      body: SafeArea(
        child: Column(
          children: [
            Expanded(child: _buildBody()),
            if (_showDanmakuInput && _danmakuEnabled) _buildDanmakuInput(),
          ],
        ),
      ),
    );
  }

  Widget _buildBody() {
    if (_loading) {
      return const Center(
          child: CircularProgressIndicator(color: AppTheme.brand));
    }
    if (_error != null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.wifi_off_outlined,
                  color: Colors.white54, size: 48),
              const SizedBox(height: 16),
              Text(_error!,
                  textAlign: TextAlign.center,
                  style: const TextStyle(color: Colors.white70, height: 1.5)),
              const SizedBox(height: 20),
              OutlinedButton(
                onPressed: () {
                  setState(() {
                    _loading = true;
                    _error = null;
                  });
                  _initPlayer();
                },
                child: const Text('重试'),
              ),
            ],
          ),
        ),
      );
    }
    if (_chewieCtrl == null || _videoCtrl == null) {
      return const Center(child: CircularProgressIndicator(color: AppTheme.brand));
    }

    return Stack(
      children: [
        Center(child: Chewie(controller: _chewieCtrl!)),

        // 不可播放时用半透明遮罩覆盖，明确告诉用户原因。
        // 不阻断底层播放器——试看完仍可继续操作（如退出）。
        if (_notPlayableReason != null)
          Positioned.fill(
            child: Container(
              color: Colors.black.withValues(alpha: 0.72),
              alignment: Alignment.center,
              child: Padding(
                padding: const EdgeInsets.all(28),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(Icons.lock_outline,
                        color: Colors.white70, size: 44),
                    const SizedBox(height: 14),
                    Text(
                      _notPlayableReason!,
                      textAlign: TextAlign.center,
                      style: const TextStyle(
                          color: Colors.white, fontSize: 15, height: 1.6),
                    ),
                  ],
                ),
              ),
            ),
          ),

        // 弹幕层：用 AnimatedBuilder 监听播放进度，
        // 这样只有弹幕这一层随播放刷新，不会让整个页面重建
        if (_danmakuEnabled && _danmakuList.isNotEmpty)
          Positioned.fill(
            child: AnimatedBuilder(
              animation: _videoCtrl!,
              builder: (context, _) {
                return DanmakuLayer(
                  danmakuList: _danmakuList,
                  position: _videoCtrl!.value.position,
                  enabled: true,
                  fontSizeScale: 0.85,
                );
              },
            ),
          ),

        if (_subtitleLoading)
          const Positioned(
            top: 12,
            right: 12,
            child: SizedBox(
              width: 18,
              height: 18,
              child: CircularProgressIndicator(
                  strokeWidth: 2, color: AppTheme.brand),
            ),
          ),
      ],
    );
  }

  Widget _buildDanmakuInput() {
    return Container(
      color: AppTheme.surface,
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      child: Row(
        children: [
          Expanded(
            child: TextField(
              controller: _danmakuCtrl,
              style: const TextStyle(color: AppTheme.textPrimary, fontSize: 14),
              decoration: InputDecoration(
                hintText: '发个弹幕吧…',
                hintStyle:
                    const TextStyle(color: AppTheme.textSecondary, fontSize: 14),
                filled: true,
                fillColor: Colors.black45,
                contentPadding:
                    const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(18),
                  borderSide: BorderSide.none,
                ),
              ),
              maxLength: 50,
              buildCounter: (_,
                      {required currentLength,
                      required isFocused,
                      maxLength}) =>
                  null,
              onSubmitted: (_) => _sendDanmaku(),
            ),
          ),
          const SizedBox(width: 8),
          IconButton(
            icon: const Icon(Icons.send, color: AppTheme.brand),
            onPressed: _sendDanmaku,
          ),
        ],
      ),
    );
  }

  Widget _buildError(String message) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.error_outline, color: Colors.redAccent, size: 44),
            const SizedBox(height: 12),
            Text(message,
                textAlign: TextAlign.center,
                style: const TextStyle(color: Colors.white70)),
          ],
        ),
      ),
    );
  }

  void _toast(String msg) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(msg),
        duration: const Duration(seconds: 2),
        behavior: SnackBarBehavior.floating,
      ),
    );
  }

  @override
  void dispose() {
    // 退出前必须把最终进度同步发出去。
    //
    // 注意：这里是 fire-and-forget（不等 await），紧接着就要 dispose 控制器。
    // 因此必须【先】把位置取出来再上报，不能等异步方法内部去读——
    // 那时控制器可能已经释放，读到的就不是真实位置了。
    final ctrl = _videoCtrl;
    if (ctrl != null &&
        ctrl.value.isInitialized &&
        ApiClient.isLoggedIn) {
      final pos = ctrl.value.position.inSeconds;
      final dur = ctrl.value.duration.inSeconds;
      if (dur > 0 && pos != _lastReportedSeconds) {
        _lastReportedSeconds = pos;
        InteractionApi.reportProgress(
          movieMd5: widget.movieMd5,
          progressSeconds: pos,
          durationSeconds: dur,
        );
      }
    }

    _progressTimer?.cancel();
    _danmakuCtrl.dispose();
    _chewieCtrl?.dispose();
    _videoCtrl?.dispose();

    // 恢复竖屏，并退出沉浸模式（否则退出播放页后状态栏仍隐藏）
    SystemChrome.setPreferredOrientations([DeviceOrientation.portraitUp]);
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    super.dispose();
  }
}
