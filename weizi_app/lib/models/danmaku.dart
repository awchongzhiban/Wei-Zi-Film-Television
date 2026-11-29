import 'package:flutter/material.dart';

/// 弹幕（对应后端 DanmakuVO）。
///
/// ⚠️ 后端字段名有两个坑，这里统一在模型层抹平，避免上层踩：
/// 1. 时间：接收字段叫 `progress`，发送参数叫 `videoTime`（都是毫秒）
/// 2. 字号：接收字段叫 `fontsize`（小写 s），发送参数叫 `fontSize`（大写 S）
class Danmaku {
  final int id;
  final String idStr;

  /// 出现在视频中的时间点（毫秒）
  final int progressMs;

  /// 1滚动 2底部 3顶部 4逆向
  final int mode;

  /// 字号：18 / 25 / 36
  final int fontSize;

  /// 颜色（十进制 RGB，如 16777215 为白色）
  final int color;

  final String? midHash;
  final String content;

  /// 创建时间（秒级 epoch）
  final int ctime;

  final int pool;
  final int weight;
  final int attr;
  final int likeCount;
  final bool liked;

  /// 是否是自己发的（用于显示"删除"）
  final bool self;

  Danmaku({
    required this.id,
    this.idStr = '',
    required this.progressMs,
    this.mode = 1,
    this.fontSize = 25,
    this.color = 0xFFFFFF,
    this.midHash,
    required this.content,
    this.ctime = 0,
    this.pool = 0,
    this.weight = 10,
    this.attr = 0,
    this.likeCount = 0,
    this.liked = false,
    this.self = false,
  });

  /// 弹幕颜色转成 Flutter 的 Color（后端给的是十进制 RGB）
  Color get flutterColor => Color(0xFF000000 | (color & 0xFFFFFF));

  /// 是否是滚动弹幕（只有滚动弹幕才需要从右往左飞）
  bool get isScroll => mode == 1 || mode == 4;

  /// 是否是顶部固定
  bool get isTop => mode == 3;

  /// 是否是底部固定
  bool get isBottom => mode == 2;

  static int _toInt(dynamic v, [int def = 0]) {
    if (v == null) return def;
    if (v is num) return v.toInt();
    return int.tryParse(v.toString()) ?? def;
  }

  factory Danmaku.fromJson(Map<String, dynamic> json) {
    // 时间：后端返回 progress（毫秒）
    final p = _toInt(json['progress']);

    return Danmaku(
      id: _toInt(json['id']),
      idStr: (json['idStr'] ?? json['id']?.toString() ?? '').toString(),
      progressMs: p,
      mode: _toInt(json['mode'], 1),
      // 注意：接收字段是 fontsize（全小写）
      fontSize: _toInt(json['fontsize'], 25),
      color: _toInt(json['color'], 0xFFFFFF),
      midHash: json['midHash']?.toString(),
      content: (json['content'] ?? '').toString(),
      ctime: _toInt(json['ctime']),
      pool: _toInt(json['pool']),
      weight: _toInt(json['weight'], 10),
      attr: _toInt(json['attr']),
      likeCount: _toInt(json['likeCount']),
      liked: json['liked'] == true,
      self: json['self'] == true,
    );
  }
}
