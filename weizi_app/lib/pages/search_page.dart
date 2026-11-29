import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../api/movie_api.dart';
import '../models/movie.dart';
import '../theme/app_theme.dart';
import '../widgets/movie_card.dart';
import '../widgets/empty_view.dart';
import 'detail_page.dart';

/// 搜索页：关键词搜索 + 本地搜索历史（存 SharedPreferences）
class SearchPage extends StatefulWidget {
  const SearchPage({super.key});

  @override
  State<SearchPage> createState() => _SearchPageState();
}

class _SearchPageState extends State<SearchPage> {
  static const String _historyKey = 'search_history';
  static const int _historyMax = 10;

  final TextEditingController _ctrl = TextEditingController();
  final FocusNode _focus = FocusNode();

  List<Movie> _results = [];
  List<String> _history = [];
  bool _loading = false;
  bool _searched = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadHistory();
  }

  @override
  void dispose() {
    _ctrl.dispose();
    _focus.dispose();
    super.dispose();
  }

  Future<void> _loadHistory() async {
    final prefs = await SharedPreferences.getInstance();
    final list = prefs.getStringList(_historyKey) ?? [];
    if (!mounted) return;
    setState(() => _history = list);
  }

  Future<void> _saveHistory(String kw) async {
    final v = kw.trim();
    if (v.isEmpty) return;
    final next = [v, ..._history.where((e) => e != v)].take(_historyMax).toList();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setStringList(_historyKey, next);
    if (!mounted) return;
    setState(() => _history = next);
  }

  Future<void> _removeHistory(String kw) async {
    final next = _history.where((e) => e != kw).toList();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setStringList(_historyKey, next);
    if (!mounted) return;
    setState(() => _history = next);
  }

  Future<void> _clearHistory() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_historyKey);
    if (!mounted) return;
    setState(() => _history = []);
  }

  Future<void> _search(String keyword) async {
    // 防重复提交：连按两次回车会并发两个请求，
    // 后返回的（可能是旧关键词的结果）会覆盖先返回的，导致结果错乱。
    if (_loading) return;

    final kw = keyword.trim();
    _focus.unfocus();

    setState(() {
      _loading = true;
      _error = null;
      _searched = true;
    });

    final res = await MovieApi.search(kw);
    if (!mounted) return;

    setState(() {
      _loading = false;
      if (res.isSuccess) {
        _results = res.data ?? [];
        // 只记录有结果的搜索，避免把打错的词留在历史里
        if (_results.isNotEmpty) _saveHistory(kw);
      } else {
        _error = res.msg;
        _results = [];
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppTheme.bg,
      appBar: AppBar(
        backgroundColor: AppTheme.bg,
        titleSpacing: 0,
        title: Padding(
          padding: const EdgeInsets.only(right: 12),
          child: TextField(
            controller: _ctrl,
            focusNode: _focus,
            style: const TextStyle(color: AppTheme.textPrimary, fontSize: 15),
            textInputAction: TextInputAction.search,
            onSubmitted: _search,
            decoration: InputDecoration(
              hintText: '搜索影片 / 演员',
              hintStyle: const TextStyle(color: AppTheme.textSecondary, fontSize: 15),
              filled: true,
              fillColor: AppTheme.surface,
              contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(20),
                borderSide: BorderSide.none,
              ),
              prefixIcon: const Icon(Icons.search, color: AppTheme.textSecondary, size: 20),
              suffixIcon: _ctrl.text.isEmpty
                  ? null
                  : IconButton(
                      icon: const Icon(Icons.clear, color: AppTheme.textSecondary, size: 18),
                      onPressed: () {
                        _ctrl.clear();
                        setState(() {
                          _results = [];
                          _searched = false;
                        });
                      },
                    ),
            ),
            onChanged: (_) => setState(() {}),
          ),
        ),
      ),
      body: _buildBody(),
    );
  }

  Widget _buildBody() {
    if (_loading) {
      return const Center(child: CircularProgressIndicator(color: AppTheme.brand));
    }

    if (_error != null) {
      return EmptyView(
        icon: Icons.wifi_off_outlined,
        message: _error!,
        actionLabel: '重试',
        onAction: () => _search(_ctrl.text),
      );
    }

    // 没搜索时展示历史
    if (!_searched && _results.isEmpty) {
      return _buildHistory();
    }

    if (_results.isEmpty) {
      return EmptyView(
        icon: Icons.search_off_outlined,
        message: _ctrl.text.trim().isEmpty
            ? '输入关键词开始搜索'
            : '没有找到与“${_ctrl.text.trim()}”相关的影片',
      );
    }

    return GridView.builder(
      padding: const EdgeInsets.all(12),
      gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
        crossAxisCount: 3,
        childAspectRatio: 0.56,
        crossAxisSpacing: 10,
        mainAxisSpacing: 14,
      ),
      itemCount: _results.length,
      itemBuilder: (context, i) {
        final m = _results[i];
        return MovieCard(
          title: m.movieName,
          poster: m.mainPoster,
          isVip: m.isVip,
          rating: m.ratingScore > 0 ? m.ratingScore : null,
          onTap: () {
            Navigator.of(context).push(
              MaterialPageRoute(builder: (_) => DetailPage(movieMd5: m.movieMd5)),
            );
          },
        );
      },
    );
  }

  Widget _buildHistory() {
    if (_history.isEmpty) {
      return const EmptyView(
        icon: Icons.history_outlined,
        message: '还没有搜索记录\n搜过的影片会保存在这里，方便下次快速找到',
      );
    }
    return ListView(
      padding: const EdgeInsets.all(12),
      children: [
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            const Text('最近搜索',
                style: TextStyle(color: AppTheme.textSecondary, fontSize: 13)),
            TextButton(
              onPressed: _clearHistory,
              child: const Text('清空',
                  style: TextStyle(color: AppTheme.textSecondary, fontSize: 13)),
            ),
          ],
        ),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: _history.map((h) {
            return GestureDetector(
              onTap: () {
                _ctrl.text = h;
                _search(h);
              },
              child: Chip(
                label: Text(h, style: const TextStyle(color: AppTheme.textPrimary, fontSize: 13)),
                backgroundColor: AppTheme.surface,
                deleteIconColor: AppTheme.textSecondary,
                deleteIcon: const Icon(Icons.close, size: 16),
                onDeleted: () => _removeHistory(h),
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
              ),
            );
          }).toList(),
        ),
      ],
    );
  }
}
