import 'package:shared_preferences/shared_preferences.dart';

/// 应用配置：重点是「服务器地址可配置」。
///
/// 设计原因：
/// 现在在家用局域网（例如 http://192.168.3.16:9090），
/// 以后买了服务器换域名，不希望为了改个地址就重新打包 App。
/// 所以地址存在本地，在「我的 → 服务器设置」里改一下即可生效。
///
/// 注意：除了后端地址，MinIO 的图片地址（海报）是后端返回的，
/// 由后端 application.yml 的 minio.public-url 决定。
/// 换服务器时要一并修改（见 README 的「换服务器」章节）。
class AppConfig {
  AppConfig._();

  /// 默认后端地址（局域网）。改成你自己的机器 IP。
  static const String defaultBaseUrl = 'http://192.168.3.16:9090';

  static const String _keyBaseUrl = 'server_base_url';

  /// 是否处于调试模式（影响日志输出）
  static const bool debug = true;

  /// 首页每页加载数量
  static const int pageSize = 30;

  /// 试看/播放相关
  /// 上报观看进度的间隔（秒）。太频繁会增加服务器压力，太长则关闭视频时可能丢失进度。
  static const int progressReportIntervalSeconds = 15;

  static String? _cachedBaseUrl;

  /// 读取当前后端地址（内存缓存 + 本地存储）
  static Future<String> getBaseUrl() async {
    if (_cachedBaseUrl != null && _cachedBaseUrl!.isNotEmpty) {
      return _cachedBaseUrl!;
    }
    final prefs = await SharedPreferences.getInstance();
    final saved = prefs.getString(_keyBaseUrl);
    _cachedBaseUrl = (saved != null && saved.trim().isNotEmpty)
        ? saved.trim()
        : defaultBaseUrl;
    return _cachedBaseUrl!;
  }

  /// 同步获取当前地址（未加载时返回默认值，供 UI 首帧使用）
  static String get baseUrlOrEmpty => _cachedBaseUrl ?? defaultBaseUrl;

  /// 保存后端地址。
  /// 会规范化结尾的斜杠，避免拼接出 `http://host//user/...` 这种双斜杠。
  static Future<void> setBaseUrl(String url) async {
    var v = url.trim();
    if (v.isEmpty) {
      v = defaultBaseUrl;
    }
    // 补全协议：用户可能只输入 192.168.3.16:9090
    if (!v.startsWith('http://') && !v.startsWith('https://')) {
      v = 'http://$v';
    }
    v = v.replaceAll(RegExp(r'/+$'), ''); // 去掉结尾斜杠
    _cachedBaseUrl = v;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_keyBaseUrl, v);
  }

  /// 重置为默认地址
  static Future<void> resetBaseUrl() async {
    _cachedBaseUrl = defaultBaseUrl;
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_keyBaseUrl);
  }

  /// 是否已自定义过服务器地址
  static Future<bool> isCustomized() async {
    final prefs = await SharedPreferences.getInstance();
    final saved = prefs.getString(_keyBaseUrl);
    return saved != null && saved.trim().isNotEmpty && saved.trim() != defaultBaseUrl;
  }
}
