import 'package:flutter/material.dart';

import '../api/interaction_api.dart';
import '../models/movie.dart';
import '../theme/app_theme.dart';
import '../widgets/movie_card.dart';
import '../widgets/empty_view.dart';
import 'detail_page.dart';

/// 我的收藏
class FavoritesPage extends StatefulWidget {
  const FavoritesPage({super.key});

  @override
  State<FavoritesPage> createState() => _FavoritesPageState();
}

class _FavoritesPageState extends State<FavoritesPage> {
  final List<Movie> _list = [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    final res = await InteractionApi.favorites();
    if (!mounted) return;
    setState(() {
      _loading = false;
      if (res.isSuccess) {
        _list
          ..clear()
          ..addAll(res.data ?? []);
      } else {
        _error = res.msg;
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.bg,
      appBar: AppBar(backgroundColor: AppTheme.bg, title: const Text('我的收藏')),
      body: _loading
          ? const Center(child: CircularProgressIndicator(color: AppTheme.brand))
          : _error != null
              ? EmptyView(
                  icon: Icons.wifi_off_outlined,
                  message: _error!,
                  actionLabel: '重试',
                  onAction: _load,
                )
              : _list.isEmpty
                  ? const EmptyView(
                      icon: Icons.favorite_border,
                      message: '还没有收藏影片',
                    )
                  : RefreshIndicator(
                      color: AppTheme.brand,
                      onRefresh: _load,
                      child: GridView.builder(
                        // 关键：列表不足一屏时 GridView 默认不可滚动，
                        // 会导致 RefreshIndicator 拉不动（表现为"下拉没反应"）。
                        // 加 AlwaysScrollableScrollPhysics 让它始终可滚。
                        physics: const AlwaysScrollableScrollPhysics(),
                        padding: const EdgeInsets.all(12),
                        gridDelegate:
                            const SliverGridDelegateWithFixedCrossAxisCount(
                          crossAxisCount: 3,
                          childAspectRatio: 0.56,
                          crossAxisSpacing: 10,
                          mainAxisSpacing: 14,
                        ),
                        itemCount: _list.length,
                        itemBuilder: (context, i) {
                          final m = _list[i];
                          return MovieCard(
                            title: m.movieName,
                            poster: m.mainPoster,
                            isVip: m.isVip,
                            rating: m.ratingScore > 0 ? m.ratingScore : null,
                            onTap: () async {
                              await Navigator.of(context).push(
                                MaterialPageRoute(
                                    builder: (_) =>
                                        DetailPage(movieMd5: m.movieMd5)),
                              );
                              if (mounted) _load(); // 返回后刷新（可能取消了收藏）
                            },
                          );
                        },
                      ),
                    ),
    );
  }
}
