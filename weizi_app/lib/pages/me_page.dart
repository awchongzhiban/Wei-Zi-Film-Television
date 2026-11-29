import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../api/auth_api.dart';
import '../providers/auth_provider.dart';
import '../providers/server_provider.dart';
import '../theme/app_theme.dart';
import 'login_page.dart';
import 'settings_page.dart';
import 'favorites_page.dart';
import 'history_page.dart';

/// 「我的」：登录信息 + 收藏/历史入口 + 服务器设置 + 退出
class MePage extends StatefulWidget {
  const MePage({super.key});

  @override
  State<MePage> createState() => _MePageState();
}

class _MePageState extends State<MePage> {
  /// 头像是否加载失败（失败时回退显示首字母）
  bool _avatarFailed = false;

  @override
  void initState() {
    super.initState();
    // 每次进入重置，换过服务器地址后头像可能又能加载了
    _avatarFailed = false;
    // 每次进入刷新一下，保证头像/昵称是最新的
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) context.read<AuthProvider>().refresh();
    });
  }

  Future<void> _logout() async {
    final confirm = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        backgroundColor: AppTheme.surface,
        title: const Text('退出登录',
            style: TextStyle(color: AppTheme.textPrimary)),
        content: const Text('确定要退出登录吗？',
            style: TextStyle(color: AppTheme.textSecondary)),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('取消', style: TextStyle(color: AppTheme.textSecondary)),
          ),
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('退出', style: TextStyle(color: Colors.redAccent)),
          ),
        ],
      ),
    );

    if (confirm != true || !mounted) return;
    await context.read<AuthProvider>().logout();
    if (!mounted) return;
    // 退出后回登录页（清掉路由栈，避免能返回到需要登录的页面）
    Navigator.of(context).pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const LoginPage()),
      (route) => false,
    );
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    final server = context.watch<ServerProvider>();
    final user = auth.user;
    final loggedIn = auth.isLoggedIn;
    final avatarUrl = user?.avatar ?? '';

    return Scaffold(
      backgroundColor: AppTheme.bg,
      appBar: AppBar(
        backgroundColor: AppTheme.bg,
        title: const Text('我的'),
      ),
      body: ListView(
        children: [
          // 用户信息
          Container(
            padding: const EdgeInsets.all(20),
            child: Row(
              children: [
                CircleAvatar(
                  radius: 32,
                  backgroundColor: AppTheme.surface,
                  // 用 CachedNetworkImageProvider + 手动处理加载失败：
                  // 直接用 NetworkImage 的话，头像 404 或换服务器后地址失效时
                  // 会显示一片空白（连占位字母都没了），很奇怪。
                  backgroundImage: (avatarUrl.isNotEmpty && !_avatarFailed)
                      ? CachedNetworkImageProvider(
                          avatarUrl,
                          errorListener: (_) {
                            // 加载失败时回退到首字母占位
                            if (mounted) {
                              setState(() => _avatarFailed = true);
                            }
                          },
                        )
                      : null,
                  child: (avatarUrl.isEmpty || _avatarFailed)
                      ? Text(
                          ((user?.nickname ?? '').isNotEmpty
                                  ? user!.nickname[0]
                                  : 'U')
                              .toUpperCase(),
                          style: const TextStyle(
                              fontSize: 24, color: AppTheme.brand))
                      : null,
                ),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        loggedIn ? (user?.nickname ?? '') : '未登录',
                        style: const TextStyle(
                            color: AppTheme.textPrimary,
                            fontSize: 17,
                            fontWeight: FontWeight.w600),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        loggedIn
                            ? (user?.isVip == true ? '会员用户' : '普通用户')
                            : '登录后可收藏影片、记录观看进度',
                        style: const TextStyle(
                            color: AppTheme.textSecondary, fontSize: 12),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),

          if (!loggedIn)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 20),
              child: ElevatedButton(
                onPressed: () {
                  Navigator.of(context).push(
                    MaterialPageRoute(builder: (_) => const LoginPage()),
                  );
                },
                style: ElevatedButton.styleFrom(
                  backgroundColor: AppTheme.brand,
                  foregroundColor: Colors.white,
                ),
                child: const Text('立即登录'),
              ),
            ),

          const SizedBox(height: 12),
          const Divider(color: Colors.white12),

          _MenuItem(
            icon: Icons.favorite_border,
            title: '我的收藏',
            onTap: () {
              if (!loggedIn) {
                _goLogin(context);
                return;
              }
              Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => const FavoritesPage()),
              );
            },
          ),
          _MenuItem(
            icon: Icons.history,
            title: '观看历史',
            onTap: () {
              if (!loggedIn) {
                _goLogin(context);
                return;
              }
              Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => const HistoryPage()),
              );
            },
          ),

          const Divider(color: Colors.white12),

          _MenuItem(
            icon: Icons.badge_outlined,
            title: '修改昵称',
            subtitle: loggedIn ? (user?.nickname ?? '') : null,
            onTap: () {
              if (!loggedIn) {
                _goLogin(context);
                return;
              }
              _showEditNickname(context);
            },
          ),
          _MenuItem(
            icon: Icons.lock_outline,
            title: '修改密码',
            onTap: () {
              if (!loggedIn) {
                _goLogin(context);
                return;
              }
              _showChangePassword(context);
            },
          ),
          _MenuItem(
            icon: Icons.dns_outlined,
            title: '服务器设置',
            subtitle: server.loaded ? server.baseUrl : null,
            onTap: () {
              Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => const SettingsPage()),
              );
            },
          ),

          if (loggedIn) ...[
            const Divider(color: Colors.white12),
            _MenuItem(
              icon: Icons.logout,
              title: '退出登录',
              color: Colors.redAccent,
              onTap: _logout,
            ),
          ],

          const SizedBox(height: 24),
        ],
      ),
    );
  }

  void _goLogin(BuildContext context) {
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('请先登录')),
    );
    Navigator.of(context).push(
      MaterialPageRoute(builder: (_) => const LoginPage()),
    );
  }

  /// 修改昵称
  Future<void> _showEditNickname(BuildContext context) async {
    final ctrl = TextEditingController(
      text: context.read<AuthProvider>().user?.nickname ?? '',
    );
    final formKey = GlobalKey<FormState>();
    var saving = false;

    final result = await showDialog<String>(
      context: context,
      builder: (ctx) {
        return StatefulBuilder(
          builder: (ctx, setLocal) {
            return AlertDialog(
              backgroundColor: AppTheme.surface,
              title: const Text('修改昵称',
                  style: TextStyle(color: AppTheme.textPrimary)),
              content: Form(
                key: formKey,
                child: TextFormField(
                  controller: ctrl,
                  autofocus: true,
                  maxLength: 20,
                  style: const TextStyle(color: AppTheme.textPrimary),
                  decoration: const InputDecoration(
                    hintText: '输入新昵称',
                    hintStyle: TextStyle(color: AppTheme.textSecondary),
                    counterStyle:
                        TextStyle(color: AppTheme.textSecondary, fontSize: 11),
                  ),
                  validator: (v) {
                    final s = v?.trim() ?? '';
                    if (s.isEmpty) return '昵称不能为空';
                    if (s.length > 20) return '昵称不能超过 20 个字';
                    return null;
                  },
                ),
              ),
              actions: [
                TextButton(
                  onPressed: () => Navigator.of(ctx).pop(),
                  child: const Text('取消',
                      style: TextStyle(color: AppTheme.textSecondary)),
                ),
                TextButton(
                  onPressed: saving
                      ? null
                      : () async {
                          if (!(formKey.currentState?.validate() ?? false)) {
                            return;
                          }
                          setLocal(() => saving = true);
                          final res = await AuthApi.updateNickname(
                              ctrl.text.trim());
                          if (!ctx.mounted) return;
                          setLocal(() => saving = false);
                          if (res.isSuccess) {
                            Navigator.of(ctx).pop(ctrl.text.trim());
                          } else {
                            ScaffoldMessenger.of(ctx).showSnackBar(
                              SnackBar(
                                content: Text(
                                    res.msg.isNotEmpty ? res.msg : '保存失败'),
                                backgroundColor: Colors.redAccent,
                              ),
                            );
                          }
                        },
                  child: saving
                      ? const SizedBox(
                          width: 16,
                          height: 16,
                          child: CircularProgressIndicator(
                              strokeWidth: 2, color: AppTheme.brand),
                        )
                      : const Text('保存',
                          style: TextStyle(color: AppTheme.brand)),
                ),
              ],
            );
          },
        );
      },
    );

    if (result != null && context.mounted) {
      await context.read<AuthProvider>().refresh();
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('昵称已更新')),
        );
      }
    }
  }

  /// 修改密码
  Future<void> _showChangePassword(BuildContext context) async {
    final oldCtrl = TextEditingController();
    final newCtrl = TextEditingController();
    final confirmCtrl = TextEditingController();
    final formKey = GlobalKey<FormState>();
    var saving = false;

    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) {
        return StatefulBuilder(
          builder: (ctx, setLocal) {
            return AlertDialog(
              backgroundColor: AppTheme.surface,
              title: const Text('修改密码',
                  style: TextStyle(color: AppTheme.textPrimary)),
              content: Form(
                key: formKey,
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    TextFormField(
                      controller: oldCtrl,
                      obscureText: true,
                      maxLength: 20,
                      style: const TextStyle(color: AppTheme.textPrimary),
                      decoration: const InputDecoration(
                        labelText: '原密码',
                        labelStyle: TextStyle(color: AppTheme.textSecondary),
                        counterStyle: TextStyle(
                            color: AppTheme.textSecondary, fontSize: 11),
                      ),
                      validator: (v) =>
                          (v == null || v.isEmpty) ? '请输入原密码' : null,
                    ),
                    TextFormField(
                      controller: newCtrl,
                      obscureText: true,
                      maxLength: 20,
                      style: const TextStyle(color: AppTheme.textPrimary),
                      decoration: const InputDecoration(
                        labelText: '新密码',
                        labelStyle: TextStyle(color: AppTheme.textSecondary),
                        counterStyle: TextStyle(
                            color: AppTheme.textSecondary, fontSize: 11),
                      ),
                      validator: (v) {
                        final s = v ?? '';
                        if (s.isEmpty) return '请输入新密码';
                        if (s.length < 6) return '新密码至少 6 位';
                        return null;
                      },
                    ),
                    TextFormField(
                      controller: confirmCtrl,
                      obscureText: true,
                      maxLength: 20,
                      style: const TextStyle(color: AppTheme.textPrimary),
                      decoration: const InputDecoration(
                        labelText: '确认新密码',
                        labelStyle: TextStyle(color: AppTheme.textSecondary),
                        counterStyle: TextStyle(
                            color: AppTheme.textSecondary, fontSize: 11),
                      ),
                      validator: (v) {
                        if ((v ?? '') != newCtrl.text) {
                          return '两次输入的新密码不一致';
                        }
                        return null;
                      },
                    ),
                  ],
                ),
              ),
              actions: [
                TextButton(
                  onPressed: () => Navigator.of(ctx).pop(),
                  child: const Text('取消',
                      style: TextStyle(color: AppTheme.textSecondary)),
                ),
                TextButton(
                  onPressed: saving
                      ? null
                      : () async {
                          if (!(formKey.currentState?.validate() ?? false)) {
                            return;
                          }
                          setLocal(() => saving = true);
                          final res = await AuthApi.changePassword(
                            oldPassword: oldCtrl.text,
                            newPassword: newCtrl.text,
                            confirmPassword: confirmCtrl.text,
                          );
                          if (!ctx.mounted) return;
                          setLocal(() => saving = false);
                          if (res.isSuccess) {
                            Navigator.of(ctx).pop(true);
                          } else {
                            ScaffoldMessenger.of(ctx).showSnackBar(
                              SnackBar(
                                content: Text(
                                    res.msg.isNotEmpty ? res.msg : '修改失败'),
                                backgroundColor: Colors.redAccent,
                              ),
                            );
                          }
                        },
                  child: saving
                      ? const SizedBox(
                          width: 16,
                          height: 16,
                          child: CircularProgressIndicator(
                              strokeWidth: 2, color: AppTheme.brand),
                        )
                      : const Text('确定',
                          style: TextStyle(color: AppTheme.brand)),
                ),
              ],
            );
          },
        );
      },
    );

    if (ok == true && context.mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('密码已修改，请重新登录')),
      );
      // 后端已使原 token 失效，必须清本地登录态，
      // 否则后续每个请求都会 401。
      await context.read<AuthProvider>().logout();
      if (context.mounted) {
        Navigator.of(context).pushAndRemoveUntil(
          MaterialPageRoute(builder: (_) => const LoginPage()),
          (route) => false,
        );
      }
    }
  }
}

class _MenuItem extends StatelessWidget {
  final IconData icon;
  final String title;
  final String? subtitle;
  final VoidCallback onTap;
  final Color? color;

  const _MenuItem({
    required this.icon,
    required this.title,
    this.subtitle,
    required this.onTap,
    this.color,
  });

  @override
  Widget build(BuildContext context) {
    return ListTile(
      leading: Icon(icon, color: color ?? AppTheme.textPrimary, size: 22),
      title: Text(title,
          style: TextStyle(color: color ?? AppTheme.textPrimary, fontSize: 15)),
      subtitle: subtitle != null
          ? Text(subtitle!,
              style: const TextStyle(color: AppTheme.textSecondary, fontSize: 11))
          : null,
      trailing: const Icon(Icons.chevron_right,
          color: AppTheme.textSecondary, size: 18),
      onTap: onTap,
    );
  }
}
