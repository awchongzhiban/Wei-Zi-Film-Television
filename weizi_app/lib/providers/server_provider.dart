import 'package:flutter/foundation.dart';
import '../api/api_client.dart';
import '../config/app_config.dart';

/// 服务器地址管理。
///
/// 用户在「我的 → 服务器设置」里改地址后，
/// 这里负责：保存 + 让 ApiClient 重建实例（否则旧的 baseUrl 会一直生效）。
class ServerProvider extends ChangeNotifier {
  String _baseUrl = AppConfig.defaultBaseUrl;
  bool _loaded = false;

  String get baseUrl => _baseUrl;
  bool get isDefault => _baseUrl == AppConfig.defaultBaseUrl;

  Future<void> load() async {
    _baseUrl = await AppConfig.getBaseUrl();
    _loaded = true;
    notifyListeners();
  }

  bool get loaded => _loaded;

  /// 更新服务器地址并立即生效
  Future<void> update(String url) async {
    await AppConfig.setBaseUrl(url);
    _baseUrl = await AppConfig.getBaseUrl();
    // 关键：必须让 Dio 重建，否则新地址不会生效
    ApiClient.invalidate();
    notifyListeners();
  }

  Future<void> reset() async {
    await AppConfig.resetBaseUrl();
    _baseUrl = AppConfig.defaultBaseUrl;
    ApiClient.invalidate();
    notifyListeners();
  }
}
