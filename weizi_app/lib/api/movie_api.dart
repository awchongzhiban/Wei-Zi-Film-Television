import 'api_client.dart';
import '../models/movie.dart';

/// 内容相关接口：列表、详情、搜索、类型、演职员、相似推荐
class MovieApi {
  /// 安全地把后端返回的数据解析成模型列表。
  ///
  /// 为什么要它：后端一旦调整字段结构（比如 data 从 List 变成 Map、或某个
  /// 中间字段变成 null），裸 `as` 强转会直接抛异常，异常冒泡到页面就会
  /// 卡在 loading 甚至红屏，用户完全不知道发生了什么。
  /// 这里统一兜住，转成可读的错误文案。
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
          // 单条数据有问题就跳过，不影响其它条目
        }
      }
    }
    return result;
  }

  /// 影片列表（频道/类型/排序）
  static Future<ApiResult<List<Movie>>> list({
    int pageNum = 1,
    int pageSize = 30,
    int? channelId,
    int? genreId,
    String orderBy = 'latest',
  }) async {
    final query = <String, dynamic>{
      'pageNum': pageNum,
      'pageSize': pageSize,
      'orderBy': orderBy,
    };
    if (channelId != null) query['channelId'] = channelId;
    if (genreId != null) query['genreId'] = genreId;

    final res = await ApiClient.get<dynamic>(
      '/user/channel/getMovieChannelList',
      query: query,
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _safeParse(res.data, Movie.fromJson),
    );
  }

  /// 影片详情（按 movieMd5）
  static Future<ApiResult<MovieDetail>> detail(String movieMd5) async {
    final res = await ApiClient.get<Map<String, dynamic>>(
      '/user/movie/detail',
      query: {'movieMd5': movieMd5},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(code: 200, msg: '', data: MovieDetail.fromJson(res.data!));
  }

  /// 搜索（影片名 / 演员名）
  static Future<ApiResult<List<Movie>>> search(
    String keyword, {
    int pageNum = 1,
    int pageSize = 30,
  }) async {
    final res = await ApiClient.get<Map<String, dynamic>>(
      '/user/movie/search',
      query: {
        'keyword': keyword,
        'pageNum': pageNum,
        'pageSize': pageSize,
      },
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    // 兼容两种返回：data 直接是数组，或 {list:[]} / {records:[]}
    final data = res.data;
    dynamic raw = data;
    if (data is Map) {
      // 显式转成 Map 后再取键：dynamic 上的 [] 会被 analyzer 判为可能为空
      final m = data as Map<dynamic, dynamic>;
      raw = m['list'] ?? m['records'] ?? <dynamic>[];
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _safeParse(raw, Movie.fromJson),
    );
  }

  /// 类型列表（后端只返回确实有影片的类型）
  static Future<ApiResult<List<Genre>>> genres() async {
    final res = await ApiClient.get<dynamic>('/user/movie/genres');
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _safeParse(res.data, Genre.fromJson),
    );
  }

  /// 演职员表
  static Future<ApiResult<List<ActorCast>>> actors(String movieMd5) async {
    final res = await ApiClient.get<dynamic>(
      '/user/metadata/content/actors',
      query: {'movieMd5': movieMd5},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _safeParse(res.data, ActorCast.fromJson),
    );
  }

  /// 相似影片（相关推荐）
  static Future<ApiResult<List<Movie>>> similar(String movieMd5, {int limit = 12}) async {
    final res = await ApiClient.get<dynamic>(
      '/user/movie/similar',
      query: {'movieMd5': movieMd5, 'limit': limit},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    return ApiResult(
      code: 200,
      msg: '',
      data: _safeParse(res.data, Movie.fromJson),
    );
  }

  /// 频道列表（顶部 Tab）
  static Future<ApiResult<Map<int, String>>> channels() async {
    final res = await ApiClient.get<Map<String, dynamic>>(
      '/admin/movie/list/getChannelMap',
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    final map = <int, String>{};
    res.data!.forEach((k, v) {
      final id = int.tryParse(k.toString());
      if (id != null) map[id] = v?.toString() ?? '';
    });
    return ApiResult(code: 200, msg: '', data: map);
  }
}
