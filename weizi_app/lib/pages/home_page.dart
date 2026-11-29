import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../api/movie_api.dart';
import '../api/interaction_api.dart';
import '../models/movie.dart';
import '../providers/auth_provider.dart';
import '../theme/app_theme.dart';
import '../widgets/movie_card.dart';
import '../widgets/empty_view.dart';
import 'detail_page.dart';

/// 首页：继续观看 + 类型筛选/排序 + 影片网格（分页加载）
class HomePage extends StatefulWidget {
  const HomePage({super.key});

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  final List<Movie> _movies = [];
  final List<Genre> _genres = [];
  final List<WatchItem> _continueList = [];

  bool _loading = true;
  bool _loadingMore = false;
  bool _hasMore = true;
  String? _error;

  /// "加载更多"时的错误（与首屏错误分开，避免清空已加载列表）
  String? _loadMoreError;

  int _page = 1;
  int? _selectedGenreId;
  String _orderBy = 'latest';

  static const List<Map<String, String>> _orders = [
    {'value': 'latest', 'label': '最近更新'},
    {'value': 'rating', 'label': '评分最高'},
    {'value': 'oldest', 'label': '最早添加'},
  ];

  @override
  void initState() {
    super.initState();
    _loadGenres();
    _loadContinue();
    _loadMovies(reset: true);
  }

  Future<void> _loadGenres() async {
    final res = await MovieApi.genres();
    if (!mounted) return;
    if (res.isSuccess && res.data != null) {
      // 列表声明为 final，因此原地清空再填充，而不是整体重新赋值
      setState(() {
        _genres
          ..clear()
          ..addAll(res.data!);
      });
    }
  }

  /// 续播：只在登录后有意义；未登录时接口返回空列表，直接跳过即可
  Future<void> _loadContinue() async {
    if (!context.read<AuthProvider>().isLoggedIn) return;
    final res = await InteractionApi.continueWatching(limit: 12);
    if (!mounted) return;
    if (res.isSuccess && res.data != null) {
      setState(() {
        _continueList
          ..clear()
          ..addAll(res.data!);
      });
    }
  }

  Future<void> _loadMovies({bool reset = false}) async {
    if (reset) {
      setState(() {
        _loading = true;
        _error = null;
        _page = 1;
        _hasMore = true;
      });
      _movies.clear();
    }

    final res = await MovieApi.list(
      pageNum: _page,
      pageSize: 30,
      genreId: _selectedGenreId,
      orderBy: _orderBy,
    );

    if (!mounted) return;
    setState(() {
      _loading = false;
      _loadingMore = false;
    });

    if (!res.isSuccess) {
      setState(() {
        // 区分两种失败：
        // - 首次加载失败：显示整页错误 + 重试（列表本来就是空的）
        // - 加载更多失败：只记在 _loadMoreError，保留已加载的内容，
        //   否则用户滑到底失败一次，辛辛苦苦加载的一屏数据就没了。
        if (reset) {
          _error = res.msg;
        } else {
          _loadMoreError = res.msg;
          _page--; // 页码回退，便于重试
        }
      });
      return;
    }

    final list = res.data ?? [];
    setState(() {
      _movies.addAll(list);
      // 返回数量少于请求数量，说明没有更多了
      _hasMore = list.length >= 30;
    });
  }

  Future<void> _loadMore() async {
    if (_loadingMore || !_hasMore) return;
    setState(() {
      _loadingMore = true;
      _page++;
    });
    await _loadMovies();
  }

  void _onGenreChanged(int? genreId) {
    if (_selectedGenreId == genreId) return;
    setState(() => _selectedGenreId = genreId);
    _loadMovies(reset: true);
  }

  void _onOrderChanged(String order) {
    if (_orderBy == order) return;
    setState(() => _orderBy = order);
    _loadMovies(reset: true);
  }

  Future<void> _refresh() async {
    await _loadContinue();
    await _loadMovies(reset: true);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.bg,
      body: RefreshIndicator(
        color: AppTheme.brand,
        onRefresh: _refresh,
        child: _loading
            // 首屏加载时也要保持可滚动容器，否则用户下拉没有任何反馈，
            // 会以为 App 卡住了。这里保留一个可滚动且带 loading 的视图。
            ? ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                children: const [
                  SizedBox(
                    height: 240,
                    child: Center(
                      child:
                          CircularProgressIndicator(color: AppTheme.brand),
                    ),
                  ),
                ],
              )
            : CustomScrollView(
                slivers: [
                  // 续播区（有数据时才显示）
                  if (_continueList.isNotEmpty) ...[
                    const SliverToBoxAdapter(child: SizedBox(height: 12)),
                    const SliverToBoxAdapter(
                      child: _SectionTitle(title: '继续观看'),
                    ),
                    SliverToBoxAdapter(
                      child: SizedBox(
                        height: 168,
                        child: ListView.builder(
                          padding: const EdgeInsets.symmetric(horizontal: 12),
                          scrollDirection: Axis.horizontal,
                          itemCount: _continueList.length,
                          itemBuilder: (context, i) {
                            final item = _continueList[i];
                            return SizedBox(
                              width: 104,
                              child: Padding(
                                padding: const EdgeInsets.symmetric(horizontal: 4),
                                child: MovieCard(
                                  title: item.movieName,
                                  poster: item.mainPoster,
                                  isVip: item.isVip,
                                  progressPercent: item.percent,
                                  onTap: () => _openDetail(item.movieMd5),
                                ),
                              ),
                            );
                          },
                        ),
                      ),
                    ),
                    const SliverToBoxAdapter(child: SizedBox(height: 8)),
                  ],

                  // 筛选 + 排序
                  SliverToBoxAdapter(
                    child: _buildFilters(),
                  ),

                  // 影片网格
                  if (_error != null)
                    SliverFillRemaining(
                      child: EmptyView(
                        icon: Icons.wifi_off_outlined,
                        message: _error!,
                        actionLabel: '重试',
                        onAction: () => _loadMovies(reset: true),
                      ),
                    )
                  else if (_movies.isEmpty && !_loading)
                    const SliverFillRemaining(
                      child: EmptyView(
                        icon: Icons.movie_outlined,
                        message: '片库里还没有影片',
                      ),
                    )
                  else
                    SliverPadding(
                      padding: const EdgeInsets.fromLTRB(12, 4, 12, 12),
                      sliver: SliverGrid(
                        gridDelegate:
                            const SliverGridDelegateWithFixedCrossAxisCount(
                          crossAxisCount: 3,
                          childAspectRatio: 0.56,
                          crossAxisSpacing: 10,
                          mainAxisSpacing: 14,
                        ),
                        delegate: SliverChildBuilderDelegate(
                          (context, i) {
                            if (i >= _movies.length) {
                              // 觸底加载
                              if (_hasMore) _loadMore();
                              return const SizedBox.shrink();
                            }
                            final m = _movies[i];
                            return MovieCard(
                              title: m.movieName,
                              poster: m.mainPoster,
                              isVip: m.isVip,
                              rating: m.ratingScore > 0 ? m.ratingScore : null,
                              onTap: () => _openDetail(m.movieMd5, movieId: m.movieId),
                            );
                          },
                          childCount: _movies.length + (_hasMore ? 1 : 0),
                        ),
                      ),
                    ),

                  if (_loadMoreError != null)
                    SliverToBoxAdapter(
                      child: Padding(
                        padding: const EdgeInsets.symmetric(vertical: 16),
                        child: Center(
                          child: GestureDetector(
                            onTap: () {
                              setState(() => _loadMoreError = null);
                              _page++;
                              _loadMovies();
                            },
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                const Icon(Icons.refresh,
                                    size: 16, color: AppTheme.brand),
                                const SizedBox(width: 6),
                                Text(
                                  _loadMoreError!,
                                  style: const TextStyle(
                                      color: AppTheme.brand, fontSize: 13),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ),
                  if (_loadingMore)
                    const SliverToBoxAdapter(child: LoadingFooter(hasMore: true)),
                  if (!_hasMore && _movies.isNotEmpty && _loadMoreError == null)
                    const SliverToBoxAdapter(child: LoadingFooter(hasMore: false)),
                ],
              ),
      ),
    );
  }

  Widget _buildFilters() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const SizedBox(height: 8),
        // 类型
        SizedBox(
          height: 40,
          child: ListView(
            padding: const EdgeInsets.symmetric(horizontal: 12),
            scrollDirection: Axis.horizontal,
            children: [
              _Chip(
                label: '全部',
                selected: _selectedGenreId == null,
                onTap: () => _onGenreChanged(null),
              ),
              ..._genres.map((g) => _Chip(
                    label: g.genreName,
                    selected: _selectedGenreId == g.genreId,
                    onTap: () => _onGenreChanged(g.genreId),
                  )),
            ],
          ),
        ),
        const SizedBox(height: 4),
        // 排序
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12),
          child: Row(
            children: _orders
                .map((o) => Padding(
                      padding: const EdgeInsets.only(right: 8),
                      child: _Chip(
                        label: o['label']!,
                        selected: _orderBy == o['value'],
                        onTap: () => _onOrderChanged(o['value']!),
                      ),
                    ))
                .toList(),
          ),
        ),
        const SizedBox(height: 8),
      ],
    );
  }

  Future<void> _openDetail(String movieMd5, {int? movieId}) async {
    await Navigator.of(context).push(
      MaterialPageRoute(builder: (_) => DetailPage(movieMd5: movieMd5)),
    );
    // 从详情返回后刷新续播（可能刚看了一会）
    if (mounted) _loadContinue();
  }
}

class _SectionTitle extends StatelessWidget {
  final String title;
  const _SectionTitle({required this.title});

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      child: Text(
        title,
        style: const TextStyle(
          color: AppTheme.textPrimary,
          fontSize: 17,
          fontWeight: FontWeight.w600,
        ),
      ),
    );
  }
}

class _Chip extends StatelessWidget {
  final String label;
  final bool selected;
  final VoidCallback onTap;

  const _Chip({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(right: 8),
      child: GestureDetector(
        onTap: onTap,
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 7),
          decoration: BoxDecoration(
            color: selected ? AppTheme.brand : AppTheme.surface,
            borderRadius: BorderRadius.circular(18),
          ),
          child: Text(
            label,
            style: TextStyle(
              color: selected ? Colors.white : AppTheme.textSecondary,
              fontSize: 13,
              fontWeight: selected ? FontWeight.w600 : FontWeight.normal,
            ),
          ),
        ),
      ),
    );
  }
}
