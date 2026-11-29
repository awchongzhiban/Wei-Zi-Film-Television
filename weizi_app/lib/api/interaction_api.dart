import 'api_client.dart';
import '../models/movie.dart';

/// 互动相关：收藏、观看历史（含续播）、评分
class InteractionApi {
  /// 安全解析列表（同 MovieApi._safeParse：后端结构异常时不让异常冒泡到页面）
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
        } catch (_) {}
      }
    }
    return result;
  }

  /// 从分页响应里取出列表（兼容 data 直接是数组 / {list:[]} / {records:[]}）
  static List<T> _extractList<T>(
    dynamic data,
    T Function(Map<String, dynamic>) fromJson,
  ) {
    dynamic raw = data;
    if (data is Map) {
      raw = data['list'] ?? data['records'] ?? <dynamic>[];
    }
    return _safeParse(raw ?? <dynamic>[], fromJson);
  }

  // ---------------- 收藏 ----------------
  static Future<ApiResult<bool>> isFavorite(String movieMd5) async {
    final res = await ApiClient.get<dynamic>(
      '/user/interaction/favorite/check',
      query: {'movieMd5': movieMd5},
    );
    return ApiResult(code: res.code, msg: res.msg, data: _asBool(res.data));
  }

  /// 收藏 / 取消收藏。
  ///
  /// 注意：后端的 data 可能是布尔值，也可能是 { favorited: true } 这类对象，
  /// 这里两种都兼容，避免界面上"点了收藏但状态没变"。
  static Future<ApiResult<bool>> toggleFavorite(String movieMd5) async {
    final res = await ApiClient.post<dynamic>(
      '/user/interaction/favorite/toggle',
      query: {'movieMd5': movieMd5},
    );
    return ApiResult(code: res.code, msg: res.msg, data: _asBool(res.data));
  }

  /// 把后端的各种返回形态统一解析成布尔值
  static bool _asBool(dynamic v) {
    if (v == null) return false;
    if (v is bool) return v;
    if (v is num) return v != 0;
    if (v is String) {
      final s = v.toLowerCase().trim();
      return s == 'true' || s == '1' || s == 'yes';
    }
    if (v is Map) {
      // 实测后端 toggle 返回的是 {"favored": true}（注意是 favored 不是 favorited）。
      // 这里把可能的字段名都列上，避免因为一个字母之差导致收藏状态一直显示不对。
      for (final key in ['favored', 'favorited', 'isFavorite', 'favorite', 'data']) {
        if (v.containsKey(key)) return _asBool(v[key]);
      }
    }
    return false;
  }

  static Future<ApiResult<List<Movie>>> favorites({int pageNum = 1, int pageSize = 30}) async {
    final res = await ApiClient.get<dynamic>(
      '/user/interaction/favorite/list',
      query: {'pageNum': pageNum, 'pageSize': pageSize},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _extractList(res.data, Movie.fromJson),
    );
  }

  // ---------------- 观看历史 / 续播 ----------------
  /// 继续观看：最近观看但未看完的影片
  static Future<ApiResult<List<WatchItem>>> continueWatching({int limit = 12}) async {
    final res = await ApiClient.get<dynamic>(
      '/user/interaction/history/continue',
      query: {'limit': limit},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _safeParse(res.data, WatchItem.fromJson),
    );
  }

  /// 观看历史
  static Future<ApiResult<List<WatchItem>>> history({int pageNum = 1, int pageSize = 30}) async {
    final res = await ApiClient.get<dynamic>(
      '/user/interaction/history/list',
      query: {'pageNum': pageNum, 'pageSize': pageSize},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _extractList(res.data, WatchItem.fromJson),
    );
  }

  /// 查询某部片的观看进度（用于续播）
  static Future<ApiResult<WatchItem?>> progress(String movieMd5) async {
    final res = await ApiClient.get<Map<String, dynamic>>(
      '/user/interaction/history/progress',
      query: {'movieMd5': movieMd5},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    final d = res.data!;
    // 没有记录时后端可能返回空对象
    if ((d['movieMd5']?.toString() ?? '').isEmpty) {
      // 不能写 const：ApiResult 带泛型字段，其构造函数不是 const 构造函数
      return ApiResult(code: 200, msg: '', data: null);
    }
    return ApiResult(code: 200, msg: '', data: WatchItem.fromJson(d));
  }

  /// 上报观看进度
  static Future<ApiResult<bool>> reportProgress({
    required String movieMd5,
    required int progressSeconds,
    required int durationSeconds,
  }) async {
    final res = await ApiClient.post<dynamic>(
      '/user/interaction/history/report',
      query: {
        'movieMd5': movieMd5,
        'progressSeconds': progressSeconds,
        'durationSeconds': durationSeconds,
      },
    );
    return ApiResult(code: res.code, msg: res.msg, data: res.isSuccess);
  }
}
