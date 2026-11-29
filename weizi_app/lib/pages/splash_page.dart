import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../providers/auth_provider.dart';
import '../providers/server_provider.dart';
import '../theme/app_theme.dart';
import 'main_page.dart';
import 'login_page.dart';

/// 启动页：恢复登录态后决定去主页还是登录页。
///
/// 这里不做耗时操作（不预加载列表），避免启动黑屏；
/// 只做"恢复登录态"这一件必要的事。
class SplashPage extends StatefulWidget {
  const SplashPage({super.key});

  @override
  State<SplashPage> createState() => _SplashPageState();
}

class _SplashPageState extends State<SplashPage> {
  @override
  void initState() {
    super.initState();
    _bootstrap();
  }

  Future<void> _bootstrap() async {
    // 先加载服务器地址（影响所有请求），再恢复登录态
    await context.read<ServerProvider>().load();
    if (!mounted) return;
    await context.read<AuthProvider>().restore();
    if (!mounted) return;

    final loggedIn = context.read<AuthProvider>().isLoggedIn;
    Navigator.of(context).pushReplacement(
      MaterialPageRoute(builder: (_) => loggedIn ? const MainPage() : const LoginPage()),
    );
  }

  @override
  Widget build(BuildContext context) {
    return const Scaffold(
      backgroundColor: AppTheme.bg,
      body: Center(
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            Icon(Icons.play_circle_fill, size: 72, color: AppTheme.brand),
            SizedBox(height: 20),
            Text('微籽影视',
                style: TextStyle(
                    color: AppTheme.textPrimary,
                    fontSize: 22,
                    fontWeight: FontWeight.w600)),
            SizedBox(height: 28),
            SizedBox(
              width: 24,
              height: 24,
              child: CircularProgressIndicator(strokeWidth: 2, color: AppTheme.brand),
            ),
          ],
        ),
      ),
    );
  }
}
