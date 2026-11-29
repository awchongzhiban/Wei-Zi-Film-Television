import 'api_client.dart';

/// 登录用户
class LoginUser {
  final int? userId;
  final String username;
  final String nickname;
  final String? avatar;
  final bool isVip;

  LoginUser({
    this.userId,
    required this.username,
    required this.nickname,
    this.avatar,
    this.isVip = false,
  });

  factory LoginUser.fromJson(Map<String, dynamic> json) {
    return LoginUser(
      userId: json['userId'] is int
          ? json['userId'] as int
          : int.tryParse(json['userId']?.toString() ?? ''),
      username: (json['username'] ?? '').toString(),
      nickname: (json['nickname'] ?? json['username'] ?? '').toString(),
      avatar: json['avatar']?.toString(),
      isVip: json['isVip'] == true || json['isVip'] == 1,
    );
  }
}

/// 认证相关接口
class AuthApi {
  /// 登录。注意后端字段是 `account` 而不是 `username`
  static Future<ApiResult<LoginUser>> login(String account, String password) async {
    final res = await ApiClient.post<Map<String, dynamic>>(
      '/user/auth/login',
      data: {'account': account, 'password': password},
    );
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg.isEmpty ? '登录失败' : res.msg);
    }
    final data = res.data!;
    final token = data['token']?.toString();
    await ApiClient.saveToken(token);

    final userRaw = data['user'];
    LoginUser? user;
    if (userRaw is Map<String, dynamic>) {
      user = LoginUser.fromJson(userRaw);
    }
    // 有些版本可能直接把用户信息平铺在 data 里
    user ??= LoginUser(
      userId: null,
      username: data['username']?.toString() ?? account,
      nickname: data['nickname']?.toString() ?? account,
      avatar: data['avatar']?.toString(),
      isVip: data['isVip'] == true,
    );
    return ApiResult(code: 200, msg: '', data: user);
  }

  /// 获取当前用户信息
  static Future<ApiResult<LoginUser>> profile() async {
    final res = await ApiClient.get<Map<String, dynamic>>('/user/auth/profile');
    if (!res.isSuccess || res.data == null) {
      return ApiResult(code: res.code, msg: res.msg);
    }
    // 后端可能返回 { code, data: {...} } 两层结构
    final data = res.data!;
    final inner = (data['data'] is Map<String, dynamic>)
        ? data['data'] as Map<String, dynamic>
        : data;
    return ApiResult(code: 200, msg: '', data: LoginUser.fromJson(inner));
  }

  /// 修改昵称
  static Future<ApiResult<bool>> updateNickname(String nickname) async {
    final res = await ApiClient.post<dynamic>(
      '/user/auth/profile',
      data: {'nickname': nickname},
    );
    return ApiResult(code: res.code, msg: res.msg, data: res.isSuccess);
  }

  /// 修改密码（成功后后端会让 token 失效，需要重新登录）
  static Future<ApiResult<bool>> changePassword({
    required String oldPassword,
    required String newPassword,
    required String confirmPassword,
  }) async {
    final res = await ApiClient.post<dynamic>(
      '/user/auth/password',
      data: {
        'oldPassword': oldPassword,
        'newPassword': newPassword,
        'confirmPassword': confirmPassword,
      },
    );
    return ApiResult(code: res.code, msg: res.msg, data: res.isSuccess);
  }

  /// 退出登录（清除本地 token）
  static Future<void> logout() async {
    await ApiClient.saveToken(null);
  }
}
