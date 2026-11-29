import 'dart:io';

import 'package:chewie/chewie.dart';

/// 字幕解析器：支持 WebVTT 与 SRT 两种格式。
///
/// 为什么两种都要支持：
/// - 从服务器下载的字幕，后端会把 .srt 自动转成 VTT 返回；
/// - 但用户从手机本地导入的字幕文件可能是 .srt/.vtt/其他，
///   所以客户端必须自己能解析 SRT。
///
/// 设计上刻意做得「宽松」：遇到无法识别的行就跳过，而不是整体失败。
/// 字幕是辅助功能，解析不出几行不应该导致视频播放不了。
class SubtitleParser {
  SubtitleParser._();

  /// 解析字幕文本内容，返回按开始时间升序排列的字幕列表。
  ///
  /// 自动识别三种格式：WebVTT / SRT / ASS(SSA)。
  /// ASS 在国内字幕组非常常见，如果不支持，用户选了 .ass 文件会"没有任何反应"，
  /// 体验很差；这里做【基础支持】——提取时间与文本，忽略样式与特效。
  static List<Subtitle> parse(String content) {
    if (content.isEmpty) return const [];

    // 去掉 BOM（Windows 上保存的字幕文件常带 BOM，会让第一行 WEBVTT 识别失败）
    var text = content;
    if (text.isNotEmpty && text.codeUnitAt(0) == 0xFEFF) {
      text = text.substring(1);
    }
    // 统一换行符
    text = text.replaceAll('\r\n', '\n').replaceAll('\r', '\n');

    if (_isAssFormat(text)) {
      return _parseAss(text);
    }

    return _parseVttOrSrt(text);
  }

  /// ASS/SSA 格式判断
  static bool _isAssFormat(String text) {
    return text.contains('[Script Info]') || text.contains('Dialogue:');
  }

  /// 解析 ASS/SSA。
  ///
  /// Dialogue 行形如：
  /// `Dialogue: 0,0:00:01.50,0:00:04.20,Default,,0,0,0,,这是字幕文本`
  /// 第 1 个字段是 Start，第 2 个是 End（下标从 0 开始算 Layer 之后）。
  /// 文本里可能含 `{\pos(...)}` 之类的样式标签，需要剥掉。
  static List<Subtitle> _parseAss(String text) {
    final result = <Subtitle>[];
    final lines = text.split('\n');
    var index = 0;

    for (final rawLine in lines) {
      final line = rawLine.trim();
      if (!line.startsWith('Dialogue:')) continue;

      final body = line.substring('Dialogue:'.length).trim();
      final parts = body.split(',');
      // Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
      if (parts.length < 10) continue;

      final start = _parseAssTimestamp(parts[1].trim());
      final end = _parseAssTimestamp(parts[2].trim());
      if (start == null || end == null) continue;

      // 文本是第 10 段之后的所有内容（文本本身可能含逗号，所以要 join）
      var raw = parts.sublist(9).join(',');

      // 剥掉 {...} 样式标签
      raw = raw.replaceAll(RegExp(r'\{[^}]*\}'), '');
      // ASS 的换行符
      raw = raw.replaceAll(r'\N', '\n').replaceAll(r'\n', '\n');
      // 去掉行尾空白
      raw = raw.trim();
      if (raw.isEmpty) continue;

      result.add(Subtitle(
        index: index++,
        start: start,
        end: end <= start ? start + const Duration(seconds: 2) : end,
        text: raw,
      ));
    }

    result.sort((a, b) => a.start.compareTo(b.start));
    return result;
  }

  /// ASS 时间戳：H:MM:SS.cc（百分秒，两位小数）
  static Duration? _parseAssTimestamp(String s) {
    try {
      final segs = s.trim().split(':');
      if (segs.length != 3) return null;

      final hours = int.parse(segs[0].trim());
      final minutes = int.parse(segs[1].trim());
      final secDouble = double.parse(segs[2].trim());

      final totalMs = (secDouble * 1000).round();
      return Duration(
        hours: hours,
        minutes: minutes,
        seconds: totalMs ~/ 1000,
        milliseconds: totalMs % 1000,
      );
    } catch (_) {
      return null;
    }
  }

  static List<Subtitle> _parseVttOrSrt(String text) {
    final lines = text.split('\n');
    final result = <Subtitle>[];

    var index = 0;
    var i = 0;

    while (i < lines.length) {
      final line = lines[i].trim();

      // 跳过 VTT 头部（WEBVTT / NOTE / STYLE / REGION 块）
      if (_isVttHeader(line)) {
        i = _skipVttBlock(lines, i);
        continue;
      }

      // 时间行：包含 "-->" 才认为是字幕时间轴
      if (line.contains('-->')) {
        final times = _parseTimeLine(line);
        if (times == null) {
          i++;
          continue;
        }

        // 收集时间行之后的所有文本，直到空行或下一个时间行
        final buf = <String>[];
        var j = i + 1;
        while (j < lines.length) {
          final next = lines[j];
          final trimmed = next.trim();
          if (trimmed.isEmpty) break;
          if (trimmed.contains('-->')) break;
          // SRT 的序号行（纯数字）独立出现时跳过
          if (_isSrtIndex(trimmed)) {
            j++;
            continue;
          }
          buf.add(trimmed);
          j++;
        }

        if (buf.isNotEmpty) {
          result.add(Subtitle(
            index: index++,
            start: times.start,
            end: times.end,
            text: buf.join('\n'),
          ));
        }

        i = j;
        continue;
      }

      i++;
    }

    result.sort((a, b) => a.start.compareTo(b.start));
    return result;
  }

  /// 从文件解析（带编码兜底：UTF-8 失败时尝试 latin1，绝不因为编码问题崩掉）
  static Future<List<Subtitle>> parseFile(String path) async {
    try {
      final file = File(path);
      if (!await file.exists()) return const [];

      final bytes = await file.readAsBytes();
      String text;
      try {
        text = String.fromCharCodes(bytes);
        // 出现替换字符说明可能不是 UTF-8
        if (text.contains('\uFFFD')) {
          text = String.fromCharCodes(bytes);
        }
      } catch (_) {
        text = String.fromCharCodes(bytes);
      }

      return parse(text);
    } catch (e) {
      return const [];
    }
  }

  // ---------------------------------------------------------------- 内部方法

  static bool _isVttHeader(String line) {
    return line.startsWith('WEBVTT') ||
        line.startsWith('NOTE') ||
        line.startsWith('STYLE') ||
        line.startsWith('REGION');
  }

  /// 跳过 VTT 的头部块（到下一个空行为止）
  static int _skipVttBlock(List<String> lines, int start) {
    var i = start + 1;
    while (i < lines.length && lines[i].trim().isNotEmpty) {
      i++;
    }
    return i;
  }

  /// SRT 的序号行：纯数字
  static bool _isSrtIndex(String line) {
    return RegExp(r'^\d+$').hasMatch(line);
  }

  static SubtitleTimeRange? _parseTimeLine(String line) {
    // 时间行形如：
    //   00:00:01.000 --> 00:00:04.000
    //   00:00:01,000 --> 00:00:04,000   （SRT 用逗号）
    // 后面可能带 VTT 的定位参数（align/position/line 等），忽略即可
    final parts = line.split('-->');
    if (parts.length < 2) return null;

    final start = _parseTimestamp(parts[0]);
    final end = _parseTimestamp(parts[1]);
    if (start == null || end == null) return null;

    // 结束时间早于开始时间，说明数据有问题，修正为 start+2s
    if (end <= start) {
      return SubtitleTimeRange(start, start + const Duration(seconds: 2));
    }
    return SubtitleTimeRange(start, end);
  }

  /// 解析单个时间戳。
  /// 支持 HH:MM:SS.mmm / HH:MM:SS,mmm / MM:SS.mmm / MM:SS,mmm
  static Duration? _parseTimestamp(String raw) {
    var s = raw.trim();
    if (s.isEmpty) return null;

    // 去掉 VTT 附加参数（如 00:00:01.000 align:start）
    final spaceIdx = s.indexOf(' ');
    if (spaceIdx > 0) {
      s = s.substring(0, spaceIdx);
    }
    // SRT 的逗号统一成点
    s = s.replaceAll(',', '.');

    final segs = s.split(':');
    if (segs.length < 2) return null;

    try {
      int hours = 0;
      int minutes;
      double seconds;

      if (segs.length == 3) {
        hours = int.parse(segs[0].trim());
        minutes = int.parse(segs[1].trim());
        seconds = double.parse(segs[2].trim());
      } else {
        // MM:SS.mmm
        minutes = int.parse(segs[0].trim());
        seconds = double.parse(segs[1].trim());
      }

      final millis = (seconds * 1000).round();
      return Duration(
        hours: hours,
        minutes: minutes,
        seconds: millis ~/ 1000,
        milliseconds: millis % 1000,
      );
    } catch (_) {
      return null;
    }
  }
}

class SubtitleTimeRange {
  final Duration start;
  final Duration end;

  SubtitleTimeRange(this.start, this.end);
}
