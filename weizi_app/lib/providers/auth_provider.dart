import 'package:flutter/foundation.dart';
import '../api/api_client.dart';
import '../api/auth_api.dart';

/// 登录态管理。
///
/// 只存必要的用户信息；token 由 ApiClient 单独保管（避免多份副本不同步）。
class AuthProvider extends ChangeNotifier {
  LoginUser? _user;
  bool _loading = false;
  String? _error;

  LoginUser? get user => _user;
  bool get isLoggedIn => ApiClient.isLoggedIn && _user != null;
  bool get isVip => _user?.isVip ?? false;
  bool get loading => _loading;
  String? get error => _error;

  /// 启动时恢复登录态：token 存在就尝试拉取用户信息，
  /// 拉不到（过期/服务端重启）就清空，避免界面卡在"已登录但没数据"
  Future<void> restore() async {
    await ApiClient.loadToken();
    if (!ApiClient.isLoggedIn) {
      _user = null;
      notifyListeners();
      return;
    }
    final res = await AuthApi.profile();
    if (res.isSuccess && res.data != null) {
      _user = res.data;
    } else {
      // token 失效：清掉，让用户重新登录
      await ApiClient.saveToken(null);
      _user = null;
    }
    notifyListeners();
  }

  Future<bool> login(String account, String password) async {
    _loading = true;
    _error = null;
    notifyListeners();

    final res = await AuthApi.login(account, password);
    _loading = false;
    if (res.isSuccess && res.data != null) {
      _user = res.data;
      notifyListeners();
      return true;
    }
    _error = res.msg.isNotEmpty ? res.msg : '登录失败';
    notifyListeners();
    return false;
  }

  Future<void> logout() async {
    await AuthApi.logout();
    _user = null;
    notifyListeners();
  }

  Future<void> refresh() async {
    if (!ApiClient.isLoggedIn) return;
    final res = await AuthApi.profile();
    if (res.isSuccess && res.data != null) {
      _user = res.data;
      notifyListeners();
    }
  }

  void updateLocal(LoginUser user) {
    _user = user;
    notifyListeners();
  }
}
