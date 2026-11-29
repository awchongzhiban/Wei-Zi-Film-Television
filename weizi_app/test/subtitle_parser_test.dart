import 'package:flutter_test/flutter_test.dart';
import 'package:weizi_app/utils/subtitle_parser.dart';

/// 字幕解析器测试。
///
/// 这是 App 里最容易出错又最难靠肉眼发现的部分：
/// 字幕解析错了不会崩溃，只会"显示不出来"或"时间对不上"，
/// 用户只会觉得"这个字幕有问题"，很难定位。
/// 因此针对三种格式分别写用例，把解析行为固定下来。
void main() {
  group('SubtitleParser - SRT', () {
    test('parses basic SRT with comma milliseconds', () {
      const srt = '''
1
00:00:01,000 --> 00:00:04,000
第一行字幕

2
00:00:05,500 --> 00:00:08,000
第二行字幕
''';
      final subs = SubtitleParser.parse(srt);

      expect(subs.length, 2);
      expect(subs[0].text, '第一行字幕');
      expect(subs[0].start, const Duration(seconds: 1));
      expect(subs[0].end, const Duration(seconds: 4));
      expect(subs[1].start, const Duration(milliseconds: 5500));
    });

    test('handles multi-line subtitle text', () {
      const srt = '''
1
00:00:01,000 --> 00:00:04,000
第一行
第二行
''';
      final subs = SubtitleParser.parse(srt);
      expect(subs.length, 1);
      expect(subs[0].text, '第一行\n第二行');
    });

    test('sorts by start time regardless of file order', () {
      const srt = '''
2
00:00:10,000 --> 00:00:12,000
后出现的

1
00:00:01,000 --> 00:00:03,000
先出现的
''';
      final subs = SubtitleParser.parse(srt);
      expect(subs.length, 2);
      expect(subs[0].text, '先出现的');
      expect(subs[1].text, '后出现的');
    });
  });

  group('SubtitleParser - WebVTT', () {
    test('parses VTT with header and NOTE', () {
      const vtt = '''WEBVTT

NOTE this is a comment

1
00:00:01.000 --> 00:00:04.000
Hello VTT
''';
      final subs = SubtitleParser.parse(vtt);
      expect(subs.length, 1);
      expect(subs[0].text, 'Hello VTT');
      expect(subs[0].start, const Duration(seconds: 1));
    });

    test('ignores VTT cue settings after timestamp', () {
      const vtt = '''WEBVTT

00:00:02.000 --> 00:00:05.000 align:start position:10%
带定位参数的字幕
''';
      final subs = SubtitleParser.parse(vtt);
      expect(subs.length, 1);
      expect(subs[0].start, const Duration(seconds: 2));
      expect(subs[0].end, const Duration(seconds: 5));
    });
  });

  group('SubtitleParser - ASS/SSA', () {
    test('parses ASS dialogue lines and strips style tags', () {
      const ass = '''[Script Info]
ScriptType: v4.00+

[V4+ Styles]
Format: Name, Fontname, Fontsize

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
Dialogue: 0,0:00:01.50,0:00:04.20,Default,,0,0,0,,这是{\\i1}斜体{\\i0}字幕
''';
      final subs = SubtitleParser.parse(ass);
      expect(subs.length, 1);
      // 样式标签应被剥掉
      expect(subs[0].text, '这是斜体字幕');
      expect(subs[0].start, const Duration(milliseconds: 1500));
      expect(subs[0].end, const Duration(milliseconds: 4200));
    });

    test('converts ASS \\N to newline', () {
      const ass = '''[Script Info]

[Events]
Dialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,第一行\\N第二行
''';
      final subs = SubtitleParser.parse(ass);
      expect(subs.length, 1);
      expect(subs[0].text, '第一行\n第二行');
    });
  });

  group('SubtitleParser - edge cases', () {
    test('returns empty for empty content', () {
      expect(SubtitleParser.parse(''), isEmpty);
    });

    test('strips BOM so WEBVTT header is still recognized', () {
      // 带 BOM 的文件如果不处理，第一行会变成 "\uFEFFWEBVTT"，导致解析失败
      const withBom = '\uFEFFWEBVTT\n\n00:00:01.000 --> 00:00:02.000\nBOM 测试';
      final subs = SubtitleParser.parse(withBom);
      expect(subs.length, 1);
      expect(subs[0].text, 'BOM 测试');
    });

    test('handles CRLF line endings', () {
      const crlf =
          '1\r\n00:00:01,000 --> 00:00:02,000\r\nWindows 换行\r\n';
      final subs = SubtitleParser.parse(crlf);
      expect(subs.length, 1);
      expect(subs[0].text, 'Windows 换行');
    });

    test('skips malformed time lines instead of failing entirely', () {
      const bad = '''
这不是字幕
00:00:01,000 --> 00:00:02,000
正常字幕
''';
      final subs = SubtitleParser.parse(bad);
      // 应至少解析出正常的那条，而不是整体失败
      expect(subs.length, 1);
      expect(subs[0].text, '正常字幕');
    });

    test('fixes end time earlier than start time', () {
      const reversed = '1\n00:00:05,000 --> 00:00:01,000\n时间倒挂\n';
      final subs = SubtitleParser.parse(reversed);
      expect(subs.length, 1);
      // 结束时间不应早于开始时间（Duration 没有 isAfter，用比较运算符）
      expect(subs[0].end > subs[0].start, isTrue);
    });
  });
}
