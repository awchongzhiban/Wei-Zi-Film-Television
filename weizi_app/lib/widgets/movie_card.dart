import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import '../theme/app_theme.dart';

/// 影片海报卡片。
///
/// 海报为空时显示占位（不能显示裂图），VIP 片右上角标角标。
/// 防抖工具：避免连点导致重复打开页面。
///
/// 为什么要它：列表卡片直接 GestureDetector + Navigator.push，
/// 手指抖一下或网络卡顿时用户会连点两下，结果 push 出两个相同的详情页，
/// 要按两次返回才能退回去，还会重复请求详情接口。
/// 这里记录上次点击时间，短时间内（默认 600ms）的重复点击直接忽略。
class _TapThrottler {
  static final Map<Object, int> _lastTapAt = {};

  static bool shouldIgnore(Object key, {int cooldownMs = 600}) {
    final now = DateTime.now().millisecondsSinceEpoch;
    final last = _lastTapAt[key];
    if (last != null && now - last < cooldownMs) {
      return true;
    }
    _lastTapAt[key] = now;
    return false;
  }
}

class MovieCard extends StatelessWidget {
  final String title;
  final String? poster;
  final bool isVip;
  final double? rating;
  final int? progressPercent; // 有值则显示底部进度条（续播用）
  final VoidCallback onTap;
  final double aspectRatio;

  const MovieCard({
    super.key,
    required this.title,
    this.poster,
    this.isVip = false,
    this.rating,
    this.progressPercent,
    required this.onTap,
    this.aspectRatio = 2 / 3,
  });

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      // 用影片标题+海报作为防抖 key（同一张卡片短时间内只响应一次）
      onTap: () {
        if (_TapThrottler.shouldIgnore('$title|${poster ?? ''}')) return;
        onTap();
      },
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: ClipRRect(
              borderRadius: BorderRadius.circular(8),
              child: Stack(
                fit: StackFit.expand,
                children: [
                  _buildPoster(),
                  if (isVip)
                    const Positioned(
                      top: 6,
                      left: 6,
                      child: _VipBadge(),
                    ),
                  if (rating != null && rating! > 0)
                    Positioned(
                      top: 6,
                      right: 6,
                      child: _RatingBadge(score: rating!),
                    ),
                  if (progressPercent != null && progressPercent! > 0)
                    Positioned(
                      left: 0,
                      right: 0,
                      bottom: 0,
                      child: _ProgressBar(percent: progressPercent!),
                    ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 6),
          Text(
            title,
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            style: const TextStyle(
              color: AppTheme.textPrimary,
              fontSize: 13,
              height: 1.3,
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildPoster() {
    if (poster == null || poster!.isEmpty) {
      return Container(
        color: AppTheme.surface,
        alignment: Alignment.center,
        child: const Icon(Icons.movie_outlined, color: AppTheme.textSecondary, size: 36),
      );
    }
    return CachedNetworkImage(
      imageUrl: poster!,
      fit: BoxFit.cover,
      placeholder: (_, __) => Container(
        color: AppTheme.surface,
        alignment: Alignment.center,
        child: const SizedBox(
          width: 20,
          height: 20,
          child: CircularProgressIndicator(strokeWidth: 2),
        ),
      ),
      // 海报加载失败（如换了服务器、地址失效）时给占位而不是红叉
      errorWidget: (_, __, ___) => Container(
        color: AppTheme.surface,
        alignment: Alignment.center,
        child: const Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(Icons.broken_image_outlined, color: AppTheme.textSecondary, size: 28),
            SizedBox(height: 4),
            Text('暂无海报',
                style: TextStyle(color: AppTheme.textSecondary, fontSize: 11)),
          ],
        ),
      ),
    );
  }
}

class _VipBadge extends StatelessWidget {
  const _VipBadge();

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 2),
      decoration: BoxDecoration(
        gradient: AppTheme.vipGradient,
        borderRadius: BorderRadius.circular(4),
      ),
      child: const Text(
        'VIP',
        style: TextStyle(color: Colors.white, fontSize: 10, fontWeight: FontWeight.w700),
      ),
    );
  }
}

class _RatingBadge extends StatelessWidget {
  final double score;
  const _RatingBadge({required this.score});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 2),
      decoration: BoxDecoration(
        // withOpacity 自 Flutter 3.27 起被弃用，改用 withValues(alpha:)
        color: Colors.black.withValues(alpha: 0.65),
        borderRadius: BorderRadius.circular(4),
      ),
      child: Text(
        score.toStringAsFixed(1),
        style: const TextStyle(color: Colors.white, fontSize: 10, fontWeight: FontWeight.w600),
      ),
    );
  }
}

class _ProgressBar extends StatelessWidget {
  final int percent;
  const _ProgressBar({required this.percent});

  @override
  Widget build(BuildContext context) {
    return Container(
      height: 4,
      color: Colors.white.withValues(alpha: 0.25),
      alignment: Alignment.centerLeft,
      child: FractionallySizedBox(
        widthFactor: (percent.clamp(0, 100)) / 100,
        child: Container(color: AppTheme.brand),
      ),
    );
  }
}
