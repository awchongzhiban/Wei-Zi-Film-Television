import 'package:flutter/material.dart';

import '../api/interaction_api.dart';
import '../models/movie.dart';
import '../theme/app_theme.dart';
import '../widgets/movie_card.dart';
import '../widgets/empty_view.dart';
import 'detail_page.dart';

/// 观看历史
class HistoryPage extends StatefulWidget {
  const HistoryPage({super.key});

  @override
  State<HistoryPage> createState() => _HistoryPageState();
}

class _HistoryPageState extends State<HistoryPage> {
  final List<WatchItem> _list = [];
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
    final res = await InteractionApi.history();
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
      appBar: AppBar(backgroundColor: AppTheme.bg, title: const Text('观看历史')),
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
                      icon: Icons.history_outlined,
                      message: '还没有观看记录',
                    )
                  : RefreshIndicator(
                      color: AppTheme.brand,
                      onRefresh: _load,
                      child: GridView.builder(
                        // 同收藏页：保证列表不足一屏时也能下拉刷新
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
                            progressPercent: m.percent,
                            onTap: () async {
                              await Navigator.of(context).push(
                                MaterialPageRoute(
                                    builder: (_) =>
                                        DetailPage(movieMd5: m.movieMd5)),
                              );
                              if (mounted) _load();
                            },
                          );
                        },
                      ),
                    ),
    );
  }
}
