import 'package:dio/dio.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../config/app_config.dart';

/// 统一的后端响应：{ code, msg, data }
class ApiResult<T> {
  final int code;
  final String msg;
  final T? data;

  ApiResult({required this.code, required this.msg, this.data});

  bool get isSuccess => code == 200;
}

/// API 客户端。
///
/// 两个要点：
/// 1. 鉴权头是 `Weizi-User-Authorization`（与后端约定），不是常见的 Bearer；
/// 2. baseUrl 可动态切换——用户在设置里改服务器地址后立即生效，无需重启 App。
class ApiClient {
  ApiClient._();

  static Dio? _dio;
  static const String _keyToken = 'user_token';
  static String? _token;

  static const Duration _timeout = Duration(seconds: 20);

  static Future<Dio> _instance() async {
    final existing = _dio;
    if (existing != null) {
      return existing;
    }
    final baseUrl = await AppConfig.getBaseUrl();
    final dio = Dio(BaseOptions(
      baseUrl: baseUrl,
      connectTimeout: _timeout,
      receiveTimeout: _timeout,
      // 图片/视频地址较多，放宽响应超时之外的限制
      headers: {
        'Content-Type': 'application/json;charset=utf-8',
      },
      // 后端返回非 2xx 时也希望能读到响应体（含业务 msg）
      validateStatus: (status) => status != null && status < 500,
    ));

    dio.interceptors.add(InterceptorsWrapper(
      onRequest: (options, handler) {
        if (_token != null && _token!.isNotEmpty) {
          options.headers['Weizi-User-Authorization'] = _token;
        }
        return handler.next(options);
      },
    ));

    _dio = dio;
    return dio;
  }

  /// 服务器地址变更后调用：重建 Dio 实例，否则旧 baseUrl 会一直生效
  static void invalidate() {
    _dio = null;
  }

  // ---------------- Token ----------------
  static Future<void> loadToken() async {
    final prefs = await SharedPreferences.getInstance();
    _token = prefs.getString(_keyToken);
  }

  static Future<void> saveToken(String? token) async {
    _token = token;
    final prefs = await SharedPreferences.getInstance();
    if (token == null || token.isEmpty) {
      await prefs.remove(_keyToken);
    } else {
      await prefs.setString(_keyToken, token);
    }
  }

  static String? get token => _token;
  static bool get isLoggedIn => _token != null && _token!.isNotEmpty;

  // ---------------- 请求封装 ----------------
  static Future<ApiResult<T>> get<T>(
    String path, {
    Map<String, dynamic>? query,
  }) async {
    return _request<T>(() async {
      final dio = await _instance();
      return dio.get(path, queryParameters: query);
    });
  }

  static Future<ApiResult<T>> post<T>(
    String path, {
    Object? data,
    Map<String, dynamic>? query,
  }) async {
    return _request<T>(() async {
      final dio = await _instance();
      return dio.post(path, data: data, queryParameters: query);
    });
  }

  /// GET 的扩展版本：支持「仅本次请求生效」的自定义头与响应类型。
  ///
  /// 为什么需要它：弹幕在未登录时要带一个本地生成的伪 token 来标识身份，
  /// 但这个伪 token 不能写进全局 `_token`——否则会把真实登录态覆盖掉，
  /// 表现为"看起来登录了，实际请求全被拒"。因此做成单次请求参数。
  static Future<ApiResult<T>> getWith<T>(
    String path, {
    Map<String, dynamic>? query,
    Map<String, String>? extraHeaders,
    ResponseType? responseType,
  }) async {
    return _request<T>(() async {
      final dio = await _instance();
      return dio.get(
        path,
        queryParameters: query,
        options: _buildOptions(extraHeaders, responseType),
      );
    });
  }

  /// POST 的扩展版本（同上，支持单次自定义头）
  static Future<ApiResult<T>> postWith<T>(
    String path, {
    Object? data,
    Map<String, dynamic>? query,
    Map<String, String>? extraHeaders,
  }) async {
    return _request<T>(() async {
      final dio = await _instance();
      return dio.post(
        path,
        data: data,
        queryParameters: query,
        options: _buildOptions(extraHeaders, null),
      );
    });
  }

  static Options? _buildOptions(
    Map<String, String>? extraHeaders,
    ResponseType? responseType,
  ) {
    if (extraHeaders == null && responseType == null) return null;
    return Options(
      headers: extraHeaders,
      responseType: responseType,
    );
  }

  static Future<ApiResult<T>> _request<T>(
    Future<Response<dynamic>> Function() call,
  ) async {
    try {
      final resp = await call();
      return _parse<T>(resp.data);
    } on DioException catch (e) {
      // 网络不通/超时/域名错误：给出可操作的提示，而不是抛原始异常
      return ApiResult<T>(
        code: -1,
        msg: _friendlyError(e),
      );
    } catch (e) {
      return ApiResult<T>(code: -1, msg: '请求失败：$e');
    }
  }

  static String _friendlyError(DioException e) {
    switch (e.type) {
      case DioExceptionType.connectionTimeout:
      case DioExceptionType.receiveTimeout:
      case DioExceptionType.sendTimeout:
        return '连接超时，请检查网络或服务器地址';
      case DioExceptionType.connectionError:
        return '无法连接服务器，请检查：\n1. 服务器是否已启动\n2. 手机与服务器是否在同一局域网\n3. 设置里的服务器地址是否正确';
      case DioExceptionType.badResponse:
        final code = e.response?.statusCode;
        return '服务器返回错误${code != null ? ' ($code)' : ''}';
      case DioExceptionType.cancel:
        return '请求已取消';
      default:
        return '网络异常：${e.message ?? e.type.name}';
    }
  }

  static ApiResult<T> _parse<T>(dynamic raw) {
    if (raw == null) {
      return ApiResult<T>(code: -1, msg: '服务器无响应');
    }
    if (raw is Map<String, dynamic>) {
      final code = raw['code'] is int
          ? raw['code'] as int
          : int.tryParse(raw['code']?.toString() ?? '') ?? -1;
      final msg = (raw['msg'] ?? '').toString();
      final data = raw['data'];

      // 不要直接 `data as T?`——类型对不上时会抛类型错误，
      // 再被上层 catch 变成 "type 'List<dynamic>' is not a subtype of ..."
      // 这种用户完全看不懂的文案。这里显式校验并给出人话提示。
      if (data is T) {
        return ApiResult<T>(code: code, msg: msg, data: data);
      }
      if (data == null) {
        return ApiResult<T>(code: code, msg: msg, data: null);
      }
      return ApiResult<T>(code: -1, msg: '服务器返回数据格式异常');
    }
    // 极少数接口直接返回列表（如频道列表）
    if (raw is T) {
      return ApiResult<T>(code: 200, msg: '', data: raw);
    }
    return ApiResult<T>(code: -1, msg: '服务器返回数据格式异常');
  }
}
