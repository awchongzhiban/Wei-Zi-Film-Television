import 'package:flutter/material.dart';

import '../models/danmaku.dart';

/// 弹幕渲染层。
///
/// 设计要点：
/// 1. **位置完全由播放时间驱动** —— 弹幕的横坐标由
///    `(当前时间 - 弹幕时间点) / 显示时长` 算出，
///    因此暂停时弹幕会停住、拖动进度条时弹幕会跟着跳，行为符合预期。
///    （如果用定时器自己动画，就会出现"视频暂停了弹幕还在飞"的怪现象。）
/// 2. **只渲染窗口内的弹幕** —— 弹幕可能上千条，每帧全量遍历会卡。
///    这里先排序，再用二分查找定位到当前时间窗口的起点，
///    只遍历那几十条真正需要显示的。
/// 3. **轨道（lane）预分配** —— 避免弹幕互相重叠。
///    在弹幕列表变化时算一次并缓存，而不是每帧重算。
class DanmakuLayer extends StatefulWidget {
  final List<Danmaku> danmakuList;

  /// 当前播放位置
  final Duration position;

  /// 是否显示弹幕
  final bool enabled;

  /// 字号缩放（后端给的字号是 18/25/36，这里再乘一个系数适配手机）
  final double fontSizeScale;

  /// 不透明度
  final double opacity;

  /// 显示区域占高度的比例（避免弹幕铺满整个屏幕遮挡画面）
  final double displayAreaRatio;

  const DanmakuLayer({
    super.key,
    required this.danmakuList,
    required this.position,
    this.enabled = true,
    this.fontSizeScale = 1.0,
    this.opacity = 1.0,
    this.displayAreaRatio = 0.6,
  });

  @override
  State<DanmakuLayer> createState() => _DanmakuLayerState();
}

class _DanmakuLayerState extends State<DanmakuLayer> {
  /// 滚动弹幕穿过屏幕所需时间
  static const int _scrollDurationMs = 8000;

  /// 固定弹幕（顶部/底部）停留时间
  static const int _staticDurationMs = 4000;

  /// 同一轨道上两条弹幕的最小间隔，避免追尾
  static const int _minGapMs = 800;

  List<Danmaku> _sorted = const [];
  final Map<int, int> _laneOf = {};

  @override
  void initState() {
    super.initState();
    _prepare(widget.danmakuList);
  }

  @override
  void didUpdateWidget(DanmakuLayer oldWidget) {
    super.didUpdateWidget(oldWidget);
    // 列表引用变化时才重算轨道（避免每帧重建）
    if (!identical(oldWidget.danmakuList, widget.danmakuList)) {
      _prepare(widget.danmakuList);
    }
  }

  void _prepare(List<Danmaku> list) {
    final sorted = List<Danmaku>.from(list)
      ..sort((a, b) => a.progressMs.compareTo(b.progressMs));

    _laneOf.clear();
    // 轨道数固定 10 条，配合下面的间隔控制足够用
    const laneCount = 10;
    final laneNextFree = List<int>.filled(laneCount, 0);

    for (final d in sorted) {
      if (!d.isScroll) {
        // 固定弹幕单独处理（顶部/底部各一排，不需要分配轨道）
        _laneOf[d.id] = d.isTop ? 0 : 1;
        continue;
      }
      var placed = false;
      for (var i = 0; i < laneCount; i++) {
        if (d.progressMs >= laneNextFree[i]) {
          _laneOf[d.id] = i;
          laneNextFree[i] = d.progressMs + _minGapMs;
          placed = true;
          break;
        }
      }
      if (!placed) {
        // 所有轨道都忙：放到最早空闲的那条（会轻微重叠，但不会丢弹幕）
        var best = 0;
        for (var i = 1; i < laneCount; i++) {
          if (laneNextFree[i] < laneNextFree[best]) best = i;
        }
        _laneOf[d.id] = best;
        laneNextFree[best] = d.progressMs + _minGapMs;
      }
    }

    if (mounted) {
      setState(() => _sorted = sorted);
    } else {
      _sorted = sorted;
    }
  }

  @override
  Widget build(BuildContext context) {
    if (!widget.enabled || _sorted.isEmpty) {
      return const SizedBox.shrink();
    }

    return LayoutBuilder(
      builder: (context, constraints) {
        final w = constraints.maxWidth;
        final h = constraints.maxHeight;
        if (w <= 0 || h <= 0) return const SizedBox.shrink();

        final curMs = widget.position.inMilliseconds;
        final areaH = h * widget.displayAreaRatio;

        // 二分查找：定位第一条 progressMs >= (curMs - 最大时长) 的弹幕
        final startMs = curMs - _scrollDurationMs;
        var lo = 0;
        var hi = _sorted.length;
        while (lo < hi) {
          final mid = (lo + hi) >> 1;
          if (_sorted[mid].progressMs < startMs) {
            lo = mid + 1;
          } else {
            hi = mid;
          }
        }

        final children = <Widget>[];

        for (var i = lo; i < _sorted.length; i++) {
          final d = _sorted[i];
          final elapsed = curMs - d.progressMs;
          if (elapsed < 0) {
            // 后面的都没到时间，可以提前结束
            break;
          }

          final durMs = d.isScroll ? _scrollDurationMs : _staticDurationMs;
          if (elapsed > durMs) continue;

          final fontSize = d.fontSize * widget.fontSizeScale;
          // 估算文本宽度（中文按 1 个字宽算，够用且不必每帧测量）
          final textWidth = d.content.length * fontSize;

          if (d.isScroll) {
            // 从右侧屏幕外进入，移动到左侧屏幕外
            final t = elapsed / durMs;
            final x = w - t * (w + textWidth);
            // 完全移出屏幕就跳过渲染
            if (x + textWidth < 0) continue;

            final lane = _laneOf[d.id] ?? 0;
            final top = (lane % 10) * (areaH / 10);

            children.add(
              Positioned(
                left: x,
                top: top,
                child: _buildText(d, fontSize),
              ),
            );
          } else {
            // 顶部 / 底部固定弹幕（居中显示，不需要轨道）
            final top = d.isTop ? 4.0 : areaH - fontSize - 8;

            children.add(
              Positioned(
                left: 0,
                right: 0,
                top: top,
                child: Center(
                  child: _buildText(d, fontSize),
                ),
              ),
            );
          }
        }

        return IgnorePointer(
          child: Opacity(
            opacity: widget.opacity,
            child: Stack(children: children),
          ),
        );
      },
    );
  }

  Widget _buildText(Danmaku d, double fontSize) {
    return Text(
      d.content,
      style: TextStyle(
        color: d.flutterColor,
        fontSize: fontSize,
        fontWeight: FontWeight.w600,
        // 描边：让弹幕在亮画面上也看得清
        shadows: const [
          Shadow(
            offset: Offset(1, 1),
            blurRadius: 2,
            color: Colors.black,
          ),
        ],
      ),
      maxLines: 1,
      overflow: TextOverflow.visible,
    );
  }
}
