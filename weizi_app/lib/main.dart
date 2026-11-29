import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'providers/auth_provider.dart';
import 'providers/server_provider.dart';
import 'api/api_client.dart';
import 'theme/app_theme.dart';
import 'pages/splash_page.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  // 提前初始化本地存储与 token，避免首帧闪烁
  await SharedPreferences.getInstance();
  await ApiClient.loadToken();

  runApp(const WeiziApp());
}

class WeiziApp extends StatelessWidget {
  const WeiziApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MultiProvider(
      providers: [
        ChangeNotifierProvider(create: (_) => AuthProvider()),
        ChangeNotifierProvider(create: (_) => ServerProvider()),
      ],
      child: MaterialApp(
        title: '微籽影视',
        debugShowCheckedModeBanner: false,
        theme: AppTheme.dark(),
        home: const SplashPage(),
      ),
    );
  }
}
