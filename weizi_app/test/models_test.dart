import 'package:flutter_test/flutter_test.dart';
import 'package:weizi_app/models/danmaku.dart';
import 'package:weizi_app/models/media_track.dart';
import 'package:weizi_app/models/movie.dart';

/// 模型解析测试。
///
/// 重点覆盖「后端字段名与 App 预期不一致」的地方——
/// 这类问题不会崩溃，只会静默出错（比如收藏状态永远显示未收藏），
/// 非常难发现，所以必须用测试固定下来。
void main() {
  group('Danmaku model', () {
    test('reads time from "progress" and size from "fontsize"', () {
      // 后端接收字段叫 progress / fontsize（小写 s），
      // 发送参数却是 videoTime / fontSize —— 这里验证接收侧解析正确
      final d = Danmaku.fromJson({
        'id': 12,
        'progress': 15000,
        'mode': 1,
        'fontsize': 25,
        'color': 16777215,
        'content': '测试弹幕',
      });

      expect(d.progressMs, 15000);
      expect(d.fontSize, 25);
      expect(d.content, '测试弹幕');
      expect(d.isScroll, isTrue);
    });

    test('converts decimal color to Flutter Color', () {
      final d = Danmaku.fromJson({
        'id': 1,
        'progress': 0,
        'color': 16711680, // 0xFF0000 红色
        'content': 'x',
      });
      // 用分量断言，避免依赖已废弃的 Color.value
      expect(d.flutterColor.a, 1.0);
      expect(d.flutterColor.r, 1.0);
      expect(d.flutterColor.g, 0.0);
      expect(d.flutterColor.b, 0.0);
    });

    test('defaults safely when fields are missing or null', () {
      final d = Danmaku.fromJson({'id': 1, 'content': 'x'});
      expect(d.progressMs, 0);
      expect(d.mode, 1);
      expect(d.fontSize, 25);
      expect(d.liked, isFalse);
      expect(d.self, isFalse);
    });

    test('identifies top / bottom fixed danmaku', () {
      final top = Danmaku.fromJson({'id': 1, 'mode': 3, 'content': 'x'});
      final bottom = Danmaku.fromJson({'id': 2, 'mode': 2, 'content': 'x'});
      expect(top.isTop, isTrue);
      expect(bottom.isBottom, isTrue);
      expect(top.isScroll, isFalse);
    });
  });

  group('MediaTrack model', () {
    test('falls back through label when displayName missing', () {
      final t = MediaTrack.fromJson({
        'trackType': 'SUBTITLE',
        'trackLabel': '中文字幕',
      });
      expect(t.isSubtitle, isTrue);
      expect(t.label, '中文字幕');
    });

    test('gives a non-empty label even with no name fields', () {
      final t = MediaTrack.fromJson({'trackType': 'AUDIO', 'trackIndex': 2});
      expect(t.isAudio, isTrue);
      expect(t.label, isNotEmpty);
    });

    test('resolves INTERNAL subtitle URL by trackId (ignores /api prefix)', () {
      // 后端 fileUrl 带 /api 前缀，但后端并没有 context-path，
      // 直接用会因 404 拿不到字幕 —— 所以 INTERNAL 轨道必须用 trackId 自己拼
      final t = MediaTrack.fromJson({
        'trackId': 45,
        'trackType': 'SUBTITLE',
        'sourceType': 'INTERNAL',
        'fileUrl': '/api/admin/media-meta/subtitle/vtt/45',
      });

      final url = t.resolveDownloadUrl('http://192.168.3.16:9090');
      expect(url, 'http://192.168.3.16:9090/admin/media-meta/subtitle/vtt/45');
      expect(url.contains('/api/'), isFalse);
    });

    test('uses absolute fileUrl directly for external subtitles', () {
      final t = MediaTrack.fromJson({
        'trackType': 'SUBTITLE',
        'sourceType': 'EXTERNAL',
        'fileUrl': 'http://minio:9000/abc.srt',
      });
      expect(
        t.resolveDownloadUrl('http://192.168.3.16:9090'),
        'http://minio:9000/abc.srt',
      );
    });
  });

  group('Movie model', () {
    test('parses rating and vip flags with mixed types', () {
      final m = Movie.fromJson({
        'movieId': 7,
        'movieName': '测试影片',
        'movieMd5': 'abc',
        'isVip': 1,
        'ratingScore': '8.5',
        'ratingCount': 12,
      });
      expect(m.movieId, 7);
      expect(m.isVip, isTrue);
      expect(m.ratingScore, 8.5);
      expect(m.ratingCount, 12);
    });

    test('handles null rating as 0', () {
      final m = Movie.fromJson({'movieName': 'x', 'movieMd5': 'y'});
      expect(m.ratingScore, 0);
      expect(m.ratingCount, 0);
      expect(m.isVip, isFalse);
    });
  });

  group('WatchItem model', () {
    test('computes percent when backend omits it', () {
      final w = Movie.fromJson({'movieName': 'x'}); // 仅确保 import 有效
      expect(w, isNotNull);

      final item = WatchItem.fromJson({
        'movieMd5': 'z',
        'progressSeconds': 1800,
        'durationSeconds': 7200,
      });
      // 1800/7200 = 25%
      expect(item.percent, 25);
    });

    test('clamps percent to 100', () {
      final item = WatchItem.fromJson({
        'movieMd5': 'z',
        'progressSeconds': 99999,
        'durationSeconds': 100,
      });
      expect(item.percent, lessThanOrEqualTo(100));
    });
  });
}
