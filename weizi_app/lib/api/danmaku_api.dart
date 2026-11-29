import 'dart:math';

import 'package:shared_preferences/shared_preferences.dart';

import '../models/danmaku.dart';
import 'api_client.dart';

/// 弹幕接口。
///
/// 后端位于 `/user/danmaku/**`，**不要求登录**（SecurityConfig 已 permitAll）。
///
/// ── 关于身份标识（坑点）──
/// 后端靠请求头 `Weizi-User-Authorization` 计算 midHash 来区分"谁发的"：
/// - 已登录：直接用登录 token（ApiClient 会自动带上），同一账号多设备身份一致 ✅
/// - 未登录：请求头为空，后端退化为 `hash(IP + UA)`，
///   换个网络（WiFi→4G）身份就变了，用户将无法删除自己发的弹幕。
///
/// 因此未登录时，这里会生成一个**本地伪 token** `UZ-{uuid}-{timestamp}`
/// 并持久化保存，保证同一台设备身份稳定（后端会取 uuid 段做 hash）。
///
/// 注意：伪 token 【不会】写入 ApiClient 的全局 token，
/// 否则会把真实登录态覆盖掉。它通过单次请求的 extraHeaders 传递。
class DanmakuApi {
  DanmakuApi._();

  static const String _identityKey = 'danmaku_local_identity';
  static String? _cachedIdentity;

  static Future<SharedPreferences> _prefs() => SharedPreferences.getInstance();

  /// 获取本地伪 token（首次调用时生成并持久化）
  static Future<String> _localIdentity() async {
    final cached = _cachedIdentity;
    if (cached != null && cached.isNotEmpty) return cached;

    final prefs = await _prefs();
    final saved = prefs.getString(_identityKey);
    if (saved != null && saved.isNotEmpty) {
      _cachedIdentity = saved;
      return saved;
    }

    final uuid = _generateUuidLike();
    final identity = 'UZ-$uuid-${DateTime.now().millisecondsSinceEpoch}';
    await prefs.setString(_identityKey, identity);
    _cachedIdentity = identity;
    return identity;
  }

  /// 构造请求头：已登录就不额外传（用全局 token）；未登录则传本地伪 token
  static Future<Map<String, String>?> _identityHeaders() async {
    if (ApiClient.isLoggedIn) return null;
    final id = await _localIdentity();
    return {'Weizi-User-Authorization': id};
  }

  // ---------------------------------------------------------------- 列表

  /// 拉取弹幕列表。
  static Future<ApiResult<List<Danmaku>>> list({
    String? movieMd5,
    int? contentId,
    int? episodeId,
    int limit = 2000,
  }) async {
    final query = <String, dynamic>{'limit': limit};
    if (contentId != null) query['contentId'] = contentId;
    if (episodeId != null) query['episodeId'] = episodeId;
    if (movieMd5 != null && movieMd5.isNotEmpty) query['movieMd5'] = movieMd5;

    final headers = await _identityHeaders();
    final res = await ApiClient.getWith<dynamic>(
      '/user/danmaku/list',
      query: query,
      extraHeaders: headers,
    );

    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _safeParse(res.data, Danmaku.fromJson),
    );
  }

  /// 安全解析弹幕列表（后端结构异常时不让异常冒泡到页面）
  static List<T> _safeParse<T>(
    dynamic raw,
    T Function(Map<String, dynamic>) fromJson,
  ) {
    if (raw is! List) return const [];
    final result = <T>[];
    for (final item in raw) {
      if (item is Map<String, dynamic>) {
        try {
          result.add(fromJson(item));
        } catch (_) {
          // 单条有问题就跳过，不影响其它弹幕
        }
      }
    }
    return result;
  }

  // ---------------------------------------------------------------- 发送

  /// 发送弹幕。
  ///
  /// ⚠️ 参数名注意：时间字段是 `videoTime`（不是 progress），单位是毫秒；
  /// 字号是 `fontSize`（大写 S，与接收时的 `fontsize` 不同）。
  static Future<ApiResult<Danmaku?>> send({
    required String content,
    required int videoTimeMs,
    String? movieMd5,
    int? contentId,
    int? episodeId,
    int mode = 1,
    int fontSize = 25,
    int color = 0xFFFFFF,
    int pool = 0,
  }) async {
    final body = <String, dynamic>{
      'content': content,
      'videoTime': videoTimeMs,
      'mode': mode,
      'fontSize': fontSize,
      'color': color,
      'pool': pool,
    };
    if (contentId != null) body['contentId'] = contentId;
    if (episodeId != null) body['episodeId'] = episodeId;
    if (movieMd5 != null && movieMd5.isNotEmpty) body['movieMd5'] = movieMd5;

    final headers = await _identityHeaders();
    final res = await ApiClient.postWith<Map<String, dynamic>>(
      '/user/danmaku/send',
      data: body,
      extraHeaders: headers,
    );

    if (!res.isSuccess) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    final d = res.data;
    if (d == null) {
      return ApiResult(code: 200, msg: '', data: null);
    }
    return ApiResult(code: 200, msg: '', data: Danmaku.fromJson(d));
  }

  // ---------------------------------------------------------------- B站导入

  /// B站视频预览信息
  static Future<ApiResult<Map<String, dynamic>>> biliSearch(String bv) async {
    final res = await ApiClient.get<Map<String, dynamic>>(
      '/user/danmaku/bilibili/search',
      query: {'bv': bv},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(code: 200, msg: '', data: res.data!);
  }

  /// 从B站拉取弹幕并导入到指定影片。
  ///
  /// [offsetMs] 时间轴偏移（毫秒）：B站版本与本地片源片头不一致时校准用，
  /// 正数=弹幕延后，负数=提前。
  /// [replace] true 时先删除此前导入的B站弹幕再写入（校准偏移后重导）。
  static Future<ApiResult<int>> biliImport({
    required String bv,
    required String movieMd5,
    int? page,
    int offsetMs = 0,
    bool replace = true,
  }) async {
    final query = <String, dynamic>{
      'bv': bv,
      'movieMd5': movieMd5,
      'offsetMs': offsetMs,
      'replace': replace,
    };
    if (page != null && page > 1) query['page'] = page;

    final res = await ApiClient.postWith<dynamic>(
      '/user/danmaku/bilibili/import',
      query: query,
    );
    if (!res.isSuccess) {
      return ApiResult(code: res.code, msg: res.msg.isEmpty ? '导入失败' : res.msg);
    }
    final count = res.data is num
        ? (res.data as num).toInt()
        : int.tryParse(res.data?.toString() ?? '') ?? 0;
    return ApiResult(code: 200, msg: res.msg, data: count);
  }

  // ---------------------------------------------------------------- 互动

  /// 点赞 / 取消点赞（幂等切换）
  static Future<ApiResult<bool>> like(int danmakuId) async {
    final headers = await _identityHeaders();
    final res = await ApiClient.postWith<dynamic>(
      '/user/danmaku/like',
      query: {'danmakuId': danmakuId},
      extraHeaders: headers,
    );
    return ApiResult(code: res.code, msg: res.msg, data: res.data == true);
  }

  /// 删除自己的弹幕
  static Future<ApiResult<bool>> delete(int danmakuId) async {
    final headers = await _identityHeaders();
    final res = await ApiClient.postWith<dynamic>(
      '/user/danmaku/delete',
      query: {'danmakuId': danmakuId},
      extraHeaders: headers,
    );
    return ApiResult(code: res.code, msg: res.msg, data: res.isSuccess);
  }

  // ---------------------------------------------------------------- 工具

  /// 生成一个形似 UUID 的字符串（避免为此引入 uuid 依赖）
  static String _generateUuidLike() {
    final rnd = Random.secure();
    String hex(int len) {
      final buf = StringBuffer();
      for (var i = 0; i < len; i++) {
        buf.write(rnd.nextInt(16).toRadixString(16));
      }
      return buf.toString();
    }

    return '${hex(8)}-${hex(4)}-4${hex(3)}-a${hex(3)}-${hex(12)}';
  }
}
