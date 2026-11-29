import 'dart:convert';
import 'dart:io';

import 'package:path_provider/path_provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../models/media_track.dart';

/// 自定义（本地导入）字幕的存储管理。
///
/// ── 为什么导入时要把字幕文件【复制】到 App 私有目录 ──
///
/// 如果直接记住用户选中的原始路径（例如
/// `/storage/emulated/0/Download/xx.srt`），在 Android 上会踩两个坑：
///
/// 1. **作用域存储（Scoped Storage）**：Android 10 起，App 不能凭一个路径
///    就去读外部存储的文件（会被 `Permission denied` 拒绝），
///    文件选择器临时授予的读权限在 App 重启后失效。
/// 2. **用户会删文件**：原文件一旦被删或移动，这条字幕就彻底失效了。
///
/// 复制到 App 私有目录后，路径稳定、权限无忧，重启依然可用。
///
/// ── 但仍然保留「失效检测」作为安全网 ──
///
/// 副本也可能因为「清理软件删缓存 / 卸载重装 / 手动清除数据」而丢失，
/// 因此每次读取前都会检查文件是否真实存在；
/// 不存在就把它从记录里移除，并告诉调用方（由调用方弹提示），
/// 避免界面上出现一个「选了但没反应」的幽灵条目。
class CustomSubtitleStore {
  CustomSubtitleStore._();

  static const String _prefsKey = 'custom_subtitles_v1';
  static const String _subDir = 'subtitles';

  /// 导入一个本地字幕文件。
  ///
  /// [sourcePath] 用户选择的原始文件路径
  /// [movieMd5]   关联的影片
  /// [displayName] 展示名（一般用原始文件名）
  ///
  /// 成功返回 CustomSubtitle，失败返回 null（调用方应提示用户）。
  static Future<CustomSubtitle?> importSubtitle({
    required String sourcePath,
    required String movieMd5,
    required String displayName,
  }) async {
    try {
      final src = File(sourcePath);
      if (!await src.exists()) {
        return null;
      }

      final dir = await _subtitleDir();

      // 文件名加上 md5 前缀，避免不同影片的同名字幕互相覆盖
      final safeName = _safeFileName(displayName);
      final target = File('${dir.path}/${movieMd5}_$safeName');

      // 同名已存在则先删掉，保证拿到的是最新导入的内容
      if (await target.exists()) {
        await target.delete();
      }

      // Dart 的 File 提供的是 copy()，没有 copyTo()
      await src.copy(target.path);

      final item = CustomSubtitle(
        savedPath: target.path,
        displayName: displayName,
        movieMd5: movieMd5,
        importedAt: DateTime.now(),
      );

      await _addRecord(item);
      return item;
    } catch (e) {
      return null;
    }
  }

  /// 列出某部影片的自定义字幕。
  ///
  /// [onPruned] 当有失效记录被自动清理时回调（传入被清理的展示名列表），
  ///            供调用方弹提示告知用户。
  static Future<List<CustomSubtitle>> listFor(
    String movieMd5, {
    void Function(List<String> removedNames)? onPruned,
  }) async {
    final all = await _loadRecords();
    final kept = <CustomSubtitle>[];
    final removed = <String>[];

    for (final item in all) {
      if (item.movieMd5 != movieMd5) {
        kept.add(item);
        continue;
      }
      // 关键：检查副本文件是否还在
      if (await File(item.savedPath).exists()) {
        kept.add(item);
      } else {
        removed.add(item.displayName);
      }
    }

    if (removed.isNotEmpty) {
      await _saveRecords(kept);
      onPruned?.call(removed);
    }

    return kept.where((e) => e.movieMd5 == movieMd5).toList();
  }

  /// 删除一条自定义字幕（同时删除文件与记录）
  static Future<void> remove(CustomSubtitle item) async {
    try {
      final f = File(item.savedPath);
      if (await f.exists()) {
        await f.delete();
      }
    } catch (_) {
      // 文件删不掉也继续清记录，避免留下幽灵条目
    }
    final all = await _loadRecords();
    all.removeWhere((e) => e.savedPath == item.savedPath);
    await _saveRecords(all);
  }

  /// 清空某部影片的所有自定义字幕
  static Future<void> clearFor(String movieMd5) async {
    final all = await _loadRecords();
    for (final e in all.where((e) => e.movieMd5 == movieMd5)) {
      try {
        final f = File(e.savedPath);
        if (await f.exists()) await f.delete();
      } catch (_) {}
    }
    all.removeWhere((e) => e.movieMd5 == movieMd5);
    await _saveRecords(all);
  }

  // ---------------------------------------------------------------- 内部实现

  static Future<Directory> _subtitleDir() async {
    final base = await getApplicationDocumentsDirectory();
    final dir = Directory('${base.path}/$_subDir');
    if (!await dir.exists()) {
      await dir.create(recursive: true);
    }
    return dir;
  }

  /// 把文件名里的非法字符替换掉，避免写文件失败
  static String _safeFileName(String name) {
    return name.replaceAll(RegExp(r'[^A-Za-z0-9._\-一-龥]'), '_');
  }

  static Future<List<CustomSubtitle>> _loadRecords() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final raw = prefs.getString(_prefsKey);
      if (raw == null || raw.isEmpty) return [];

      final list = jsonDecode(raw);
      if (list is! List) return [];

      return list
          .map((e) => CustomSubtitle.fromJson(e as Map<String, dynamic>))
          .whereType<CustomSubtitle>()
          .toList();
    } catch (_) {
      return [];
    }
  }

  static Future<void> _saveRecords(List<CustomSubtitle> items) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final raw = jsonEncode(items.map((e) => e.toJson()).toList());
      await prefs.setString(_prefsKey, raw);
    } catch (_) {
      // 存不下就算了，不影响播放
    }
  }

  static Future<void> _addRecord(CustomSubtitle item) async {
    final all = await _loadRecords();
    // 同路径去重
    all.removeWhere((e) => e.savedPath == item.savedPath);
    all.add(item);
    await _saveRecords(all);
  }
}
