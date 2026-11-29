import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../api/movie_api.dart';
import '../api/interaction_api.dart';
import '../api/danmaku_api.dart';
import '../models/movie.dart';
import '../providers/auth_provider.dart';
import '../theme/app_theme.dart';
import '../widgets/movie_card.dart';
import '../widgets/empty_view.dart';
import 'player_page.dart';
import 'login_page.dart';

/// 详情页：海报 / 类型 / 简介 / 演职员 / 相似推荐 / 收藏 / 播放
class DetailPage extends StatefulWidget {
  final String movieMd5;
  const DetailPage({super.key, required this.movieMd5});

  @override
  State<DetailPage> createState() => _DetailPageState();
}

class _DetailPageState extends State<DetailPage> {
  MovieDetail? _detail;
  List<ActorCast> _actors = [];
  List<Movie> _similar = [];
  bool _loading = true;
  bool _favorite = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadAll();
  }

  Future<void> _loadAll() async {
    setState(() {
      _loading = true;
      _error = null;
    });

    final detailRes = await MovieApi.detail(widget.movieMd5);
    if (!mounted) return;

    if (!detailRes.isSuccess || detailRes.data == null) {
      setState(() {
        _loading = false;
        _error = detailRes.msg.isNotEmpty ? detailRes.msg : '影片信息加载失败';
      });
      return;
    }

    setState(() {
      _detail = detailRes.data;
      _loading = false;
    });

    // 这几个是辅助信息，并行加载，失败不影响主体
    _loadActors();
    _loadSimilar();
    _loadFavorite();
  }

  Future<void> _loadActors() async {
    final res = await MovieApi.actors(widget.movieMd5);
    if (!mounted) return;
    if (res.isSuccess && res.data != null) {
      setState(() => _actors = res.data!);
    }
  }

  Future<void> _loadSimilar() async {
    final res = await MovieApi.similar(widget.movieMd5);
    if (!mounted) return;
    if (res.isSuccess && res.data != null) {
      setState(() => _similar = res.data!);
    }
  }

  Future<void> _loadFavorite() async {
    if (!context.read<AuthProvider>().isLoggedIn) return;
    final res = await InteractionApi.isFavorite(widget.movieMd5);
    if (!mounted) return;
    if (res.isSuccess) {
      setState(() => _favorite = res.data == true);
    }
  }

  Future<void> _toggleFavorite() async {
    if (!context.read<AuthProvider>().isLoggedIn) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('请先登录'), backgroundColor: Colors.redAccent),
      );
      // 关键：要 await 登录结果。
      // 登录成功后 LoginPage 默认会 pushReplacement 到 MainPage，
      // 那样会销毁当前详情页、用户直接掉回首页，收藏意图丢失。
      // 这里传 fromDetail=true，让登录页只 pop(true)，回到详情页继续操作。
      final ok = await Navigator.of(context).push<bool>(
        MaterialPageRoute(
          builder: (_) => const LoginPage(fromDetail: true),
        ),
      );
      if (ok == true && mounted) {
        // 登录成功后刷新收藏状态，再让用户点一次即可
        await _loadFavorite();
      }
      return;
    }
    final res = await InteractionApi.toggleFavorite(widget.movieMd5);
    if (!mounted) return;
    if (res.isSuccess) {
      setState(() => _favorite = res.data == true);
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(_favorite ? '已收藏' : '已取消收藏')),
      );
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(res.msg.isNotEmpty ? res.msg : '操作失败'),
            backgroundColor: Colors.redAccent),
      );
    }
  }

  void _play() {
    final d = _detail;
    if (d == null) return;
    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => PlayerPage(
          movieMd5: d.movieMd5,
          title: d.movieName,
          isVip: d.isVip,
        ),
      ),
    );
  }

  // ==================== B站弹幕导入 ====================

  /// 打开"从B站导入弹幕"的底部弹窗。
  ///
  /// 流程与 Web 端一致（两步防呆）：
  /// 1. 粘贴链接/BV号 → 查询 → 显示视频标题确认找对了片；
  /// 2. 导入（支持时间偏移校准、重复导入自动替换）。
  void _showBiliImportSheet() {
    final ctrl = TextEditingController();
    var searching = false;
    var importing = false;
    Map<String, dynamic>? videoInfo;
    var offsetSeconds = 0;
    String? errorMsg;

    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppTheme.surface,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(16)),
      ),
      builder: (ctx) {
        return StatefulBuilder(
          builder: (ctx, setSheet) {
            return Padding(
              padding: EdgeInsets.only(
                left: 20,
                right: 20,
                top: 20,
                // 键盘弹出时让输入框不被遮挡
                bottom: MediaQuery.of(ctx).viewInsets.bottom + 20,
              ),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text('从B站导入弹幕',
                      style: TextStyle(
                          color: AppTheme.textPrimary,
                          fontSize: 17,
                          fontWeight: FontWeight.w600)),
                  const SizedBox(height: 6),
                  const Text(
                    '在B站找到这部片，复制链接粘贴到这里，弹幕会同步到本片。',
                    style: TextStyle(
                        color: AppTheme.textSecondary, fontSize: 12, height: 1.5),
                  ),
                  const SizedBox(height: 14),

                  // 输入 + 查询
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          controller: ctrl,
                          style: const TextStyle(
                              color: AppTheme.textPrimary, fontSize: 14),
                          decoration: InputDecoration(
                            hintText: 'B站链接或 BV 号',
                            hintStyle: const TextStyle(
                                color: AppTheme.textSecondary, fontSize: 14),
                            filled: true,
                            fillColor: Colors.black26,
                            contentPadding: const EdgeInsets.symmetric(
                                horizontal: 12, vertical: 10),
                            border: OutlineInputBorder(
                              borderRadius: BorderRadius.circular(8),
                              borderSide: BorderSide.none,
                            ),
                          ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      ElevatedButton(
                        onPressed: (searching || ctrl.text.trim().isEmpty)
                            ? null
                            : () async {
                                setSheet(() {
                                  searching = true;
                                  errorMsg = null;
                                });
                                final res =
                                    await DanmakuApi.biliSearch(ctrl.text.trim());
                                setSheet(() {
                                  searching = false;
                                  if (res.isSuccess && res.data != null) {
                                    videoInfo = res.data;
                                  } else {
                                    videoInfo = null;
                                    errorMsg =
                                        res.msg.isNotEmpty ? res.msg : '未找到该视频';
                                  }
                                });
                              },
                        style: ElevatedButton.styleFrom(
                          backgroundColor: AppTheme.brand,
                          foregroundColor: Colors.white,
                        ),
                        child: searching
                            ? const SizedBox(
                                width: 16,
                                height: 16,
                                child: CircularProgressIndicator(
                                    strokeWidth: 2, color: Colors.white),
                              )
                            : const Text('查询'),
                      ),
                    ],
                  ),

                  // 查询结果：确认"找对了片"
                  if (videoInfo != null) ...[
                    const SizedBox(height: 14),
                    Container(
                      padding: const EdgeInsets.all(12),
                      decoration: BoxDecoration(
                        color: Colors.black26,
                        borderRadius: BorderRadius.circular(8),
                      ),
                      child: Row(
                        children: [
                          const Icon(Icons.verified,
                              color: AppTheme.brand, size: 20),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  (videoInfo!['title'] ?? '').toString(),
                                  maxLines: 2,
                                  overflow: TextOverflow.ellipsis,
                                  style: const TextStyle(
                                      color: AppTheme.textPrimary,
                                      fontSize: 14,
                                      fontWeight: FontWeight.w600),
                                ),
                                const SizedBox(height: 4),
                                Builder(builder: (_) {
                                  final pages =
                                      (videoInfo!['pages'] as List?) ?? const [];
                                  final extra = pages.length > 1
                                      ? ' · 多分P（默认第1P）'
                                      : '';
                                  return Text(
                                    '时长 ${_fmtDuration(videoInfo!['duration'])}$extra',
                                    style: const TextStyle(
                                        color: AppTheme.textSecondary,
                                        fontSize: 12),
                                  );
                                }),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 14),

                    // 时间偏移
                    Row(
                      children: [
                        const Text('时间偏移（秒）',
                            style: TextStyle(
                                color: AppTheme.textSecondary, fontSize: 13)),
                        const SizedBox(width: 12),
                        IconButton(
                          icon: const Icon(Icons.remove,
                              color: AppTheme.textPrimary, size: 18),
                          onPressed: () => setSheet(
                              () => offsetSeconds = (offsetSeconds - 1).clamp(-600, 600)),
                        ),
                        Text('$offsetSeconds',
                            style: const TextStyle(
                                color: AppTheme.textPrimary,
                                fontSize: 16,
                                fontWeight: FontWeight.w600)),
                        IconButton(
                          icon: const Icon(Icons.add,
                              color: AppTheme.textPrimary, size: 18),
                          onPressed: () => setSheet(
                              () => offsetSeconds = (offsetSeconds + 1).clamp(-600, 600)),
                        ),
                      ],
                    ),
                    const Text(
                      '弹幕偏早填正数，偏晚填负数（B站与本地版本片头可能不同）',
                      style: TextStyle(
                          color: AppTheme.textSecondary, fontSize: 11),
                    ),
                    const SizedBox(height: 16),

                    // 导入按钮
                    SizedBox(
                      width: double.infinity,
                      height: 44,
                      child: ElevatedButton(
                        onPressed: importing
                            ? null
                            : () async {
                                setSheet(() {
                                  importing = true;
                                  errorMsg = null;
                                });
                                final res = await DanmakuApi.biliImport(
                                  bv: ctrl.text.trim(),
                                  movieMd5: widget.movieMd5,
                                  offsetMs: offsetSeconds * 1000,
                                  replace: true,
                                );
                                // await 之后：弹窗可能已关闭、页面可能已退出，
                                // 必须各自检查 mounted 再用对应 context
                                if (!mounted) return;
                                if (res.isSuccess) {
                                  if (ctx.mounted) Navigator.of(ctx).pop();
                                  ScaffoldMessenger.of(context).showSnackBar(
                                    SnackBar(
                                        content: Text(res.msg.isNotEmpty
                                            ? res.msg
                                            : '导入成功')),
                                  );
                                  // 弹幕数会随下一次进入详情刷新
                                } else {
                                  setSheet(() {
                                    importing = false;
                                    errorMsg =
                                        res.msg.isNotEmpty ? res.msg : '导入失败';
                                  });
                                }
                              },
                        style: ElevatedButton.styleFrom(
                          backgroundColor: AppTheme.brand,
                          foregroundColor: Colors.white,
                        ),
                        child: importing
                            ? const SizedBox(
                                width: 18,
                                height: 18,
                                child: CircularProgressIndicator(
                                    strokeWidth: 2, color: Colors.white),
                              )
                            : const Text('导入到本片',
                                style: TextStyle(fontSize: 15)),
                      ),
                    ),
                  ],

                  // 错误提示
                  if (errorMsg != null) ...[
                    const SizedBox(height: 12),
                    Text(errorMsg!,
                        style:
                            const TextStyle(color: Colors.redAccent, fontSize: 13)),
                  ],
                ],
              ),
            );
          },
        );
      },
    );
  }

  String _fmtDuration(dynamic sec) {
    final s = (sec is num) ? sec.toInt() : 0;
    if (s <= 0) return '-';
    final h = s ~/ 3600;
    final m = (s % 3600) ~/ 60;
    if (h > 0) return '$h小时$m分';
    if (m > 0) return '$m分${s % 60}秒';
    return '$s秒';
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) {
      return Scaffold(
        backgroundColor: AppTheme.bg,
        appBar: AppBar(backgroundColor: AppTheme.bg),
        body: const Center(child: CircularProgressIndicator(color: AppTheme.brand)),
      );
    }

    if (_error != null || _detail == null) {
      return Scaffold(
        backgroundColor: AppTheme.bg,
        appBar: AppBar(backgroundColor: AppTheme.bg),
        body: EmptyView(
          icon: Icons.error_outline,
          message: _error ?? '影片不存在',
          actionLabel: '重试',
          onAction: _loadAll,
        ),
      );
    }

    final d = _detail!;

    return Scaffold(
      backgroundColor: AppTheme.bg,
      body: CustomScrollView(
        slivers: [
          SliverAppBar(
            backgroundColor: AppTheme.bg,
            expandedHeight: 260,
            pinned: true,
            flexibleSpace: FlexibleSpaceBar(
              background: Stack(
                fit: StackFit.expand,
                children: [
                  // 背景用海报模糊填充，视觉上更像主流视频 App
                  if (d.mainPoster != null && d.mainPoster!.isNotEmpty)
                    CachedNetworkImage(
                      imageUrl: d.mainPoster!,
                      fit: BoxFit.cover,
                      errorWidget: (_, __, ___) =>
                          Container(color: AppTheme.surface),
                    )
                  else
                    Container(color: AppTheme.surface),
                  // 渐变遮罩，保证标题可读
                  const DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [Colors.transparent, AppTheme.bg],
                        stops: [0.4, 1.0],
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),

          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  // 海报 + 标题
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      ClipRRect(
                        borderRadius: BorderRadius.circular(8),
                        child: SizedBox(
                          width: 100,
                          height: 142,
                          child: d.mainPoster != null && d.mainPoster!.isNotEmpty
                              ? CachedNetworkImage(
                                  imageUrl: d.mainPoster!,
                                  fit: BoxFit.cover,
                                  errorWidget: (_, __, ___) => Container(
                                    color: AppTheme.surface,
                                    child: const Icon(Icons.movie_outlined,
                                        color: AppTheme.textSecondary),
                                  ),
                                )
                              : Container(
                                  color: AppTheme.surface,
                                  child: const Icon(Icons.movie_outlined,
                                      color: AppTheme.textSecondary),
                                ),
                        ),
                      ),
                      const SizedBox(width: 14),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              d.movieName,
                              style: const TextStyle(
                                  color: AppTheme.textPrimary,
                                  fontSize: 18,
                                  fontWeight: FontWeight.w600,
                                  height: 1.3),
                            ),
                            const SizedBox(height: 8),
                            if (d.genreNames.isNotEmpty)
                              Wrap(
                                spacing: 6,
                                runSpacing: 6,
                                children: d.genreNames
                                    .map((g) => Container(
                                          padding: const EdgeInsets.symmetric(
                                              horizontal: 8, vertical: 3),
                                          decoration: BoxDecoration(
                                            color: AppTheme.surface,
                                            borderRadius: BorderRadius.circular(4),
                                          ),
                                          child: Text(g,
                                              style: const TextStyle(
                                                  color: AppTheme.textSecondary,
                                                  fontSize: 12)),
                                        ))
                                    .toList(),
                              ),
                            if (d.isVip) ...[
                              const SizedBox(height: 8),
                              Container(
                                padding: const EdgeInsets.symmetric(
                                    horizontal: 8, vertical: 3),
                                decoration: BoxDecoration(
                                  gradient: AppTheme.vipGradient,
                                  borderRadius: BorderRadius.circular(4),
                                ),
                                child: const Text('VIP',
                                    style: TextStyle(
                                        color: Colors.white,
                                        fontSize: 11,
                                        fontWeight: FontWeight.w700)),
                              ),
                            ],
                          ],
                        ),
                      ),
                    ],
                  ),

                  const SizedBox(height: 16),

                  // 播放 + 收藏 + 导入弹幕
                  Row(
                    children: [
                      Expanded(
                        child: SizedBox(
                          height: 44,
                          child: ElevatedButton.icon(
                            onPressed: _play,
                            icon: const Icon(Icons.play_arrow, size: 20),
                            label: const Text('立即播放',
                                style: TextStyle(fontSize: 15)),
                            style: ElevatedButton.styleFrom(
                              backgroundColor: AppTheme.brand,
                              foregroundColor: Colors.white,
                              shape: RoundedRectangleBorder(
                                  borderRadius: BorderRadius.circular(8)),
                            ),
                          ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      SizedBox(
                        height: 44,
                        width: 56,
                        child: OutlinedButton(
                          onPressed: _toggleFavorite,
                          style: OutlinedButton.styleFrom(
                            side: BorderSide(
                                color: _favorite ? AppTheme.brand : AppTheme.textSecondary),
                            shape: RoundedRectangleBorder(
                                borderRadius: BorderRadius.circular(8)),
                            padding: EdgeInsets.zero,
                          ),
                          child: Icon(
                            _favorite ? Icons.favorite : Icons.favorite_border,
                            color: _favorite ? AppTheme.brand : AppTheme.textSecondary,
                            size: 22,
                          ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      // 从B站导入弹幕：本地片没弹幕，导入同款片的B站弹幕更有氛围
                      SizedBox(
                        height: 44,
                        width: 56,
                        child: OutlinedButton(
                          onPressed: _showBiliImportSheet,
                          style: OutlinedButton.styleFrom(
                            side: const BorderSide(color: AppTheme.textSecondary),
                            shape: RoundedRectangleBorder(
                                borderRadius: BorderRadius.circular(8)),
                            padding: EdgeInsets.zero,
                          ),
                          child: const Icon(
                            Icons.chat_bubble_outline,
                            color: AppTheme.textPrimary,
                            size: 20,
                          ),
                        ),
                      ),
                    ],
                  ),

                  // 简介
                  if (d.description.isNotEmpty) ...[
                    const SizedBox(height: 20),
                    const Text('简介',
                        style: TextStyle(
                            color: AppTheme.textPrimary,
                            fontSize: 15,
                            fontWeight: FontWeight.w600)),
                    const SizedBox(height: 8),
                    Text(
                      d.description,
                      style: const TextStyle(
                          color: AppTheme.textSecondary,
                          fontSize: 13,
                          height: 1.6),
                    ),
                  ],

                  // 演职员
                  if (_actors.isNotEmpty) ...[
                    const SizedBox(height: 20),
                    const Text('演职员',
                        style: TextStyle(
                            color: AppTheme.textPrimary,
                            fontSize: 15,
                            fontWeight: FontWeight.w600)),
                    const SizedBox(height: 10),
                    SizedBox(
                      height: 92,
                      child: ListView.builder(
                        scrollDirection: Axis.horizontal,
                        itemCount: _actors.length,
                        itemBuilder: (context, i) {
                          final a = _actors[i];
                          return Container(
                            width: 68,
                            margin: const EdgeInsets.only(right: 12),
                            child: Column(
                              children: [
                                // 用 CachedNetworkImage 而不是 CachedNetworkImageProvider：
                                // 后者没有 errorWidget，头像地址失效时会显示空白圆圈。
                                ClipOval(
                                  child: SizedBox(
                                    width: 56,
                                    height: 56,
                                    child: (a.avatar != null &&
                                            a.avatar!.isNotEmpty)
                                        ? CachedNetworkImage(
                                            imageUrl: a.avatar!,
                                            fit: BoxFit.cover,
                                            placeholder: (_, __) => Container(
                                              color: AppTheme.surface,
                                              alignment: Alignment.center,
                                              child: const SizedBox(
                                                width: 16,
                                                height: 16,
                                                child:
                                                    CircularProgressIndicator(
                                                        strokeWidth: 2),
                                              ),
                                            ),
                                            errorWidget: (_, __, ___) =>
                                                Container(
                                              color: AppTheme.surface,
                                              alignment: Alignment.center,
                                              child: const Icon(Icons.person,
                                                  color:
                                                      AppTheme.textSecondary,
                                                  size: 26),
                                            ),
                                          )
                                        : Container(
                                            color: AppTheme.surface,
                                            alignment: Alignment.center,
                                            child: const Icon(Icons.person,
                                                color: AppTheme.textSecondary,
                                                size: 26),
                                          ),
                                  ),
                                ),
                                const SizedBox(height: 6),
                                Text(
                                  a.name,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: const TextStyle(
                                      color: AppTheme.textPrimary, fontSize: 11),
                                ),
                                if (a.roleName != null && a.roleName!.isNotEmpty)
                                  Text(
                                    a.roleName!,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: const TextStyle(
                                        color: AppTheme.textSecondary, fontSize: 10),
                                  ),
                              ],
                            ),
                          );
                        },
                      ),
                    ),
                  ],

                  // 相关推荐
                  if (_similar.isNotEmpty) ...[
                    const SizedBox(height: 20),
                    const Text('相关推荐',
                        style: TextStyle(
                            color: AppTheme.textPrimary,
                            fontSize: 15,
                            fontWeight: FontWeight.w600)),
                    const SizedBox(height: 10),
                    SizedBox(
                      height: 178,
                      child: ListView.builder(
                        scrollDirection: Axis.horizontal,
                        itemCount: _similar.length,
                        itemBuilder: (context, i) {
                          final m = _similar[i];
                          return SizedBox(
                            width: 104,
                            child: Padding(
                              padding: const EdgeInsets.only(right: 10),
                              child: MovieCard(
                                title: m.movieName,
                                poster: m.mainPoster,
                                isVip: m.isVip,
                                rating: m.ratingScore > 0 ? m.ratingScore : null,
                                onTap: () {
                                  // 用 push 而不是 pushReplacement：
                                  // 与其它入口（首页/搜索/收藏）保持一致，
                                  // 这样 A→B→C 后按返回能回到 B，符合预期。
                                  Navigator.of(context).push(
                                    MaterialPageRoute(
                                      builder: (_) => DetailPage(movieMd5: m.movieMd5),
                                    ),
                                  );
                                },
                              ),
                            ),
                          );
                        },
                      ),
                    ),
                  ],

                  const SizedBox(height: 32),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
