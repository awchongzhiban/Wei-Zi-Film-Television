import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../api/movie_api.dart';
import '../config/app_config.dart';
import '../providers/server_provider.dart';
import '../theme/app_theme.dart';

/// 服务器设置页。
///
/// 这是「以后买服务器换域名」的关键入口：
/// 在这里改一次地址，App 立即连到新服务器，不需要重新打包安装。
class SettingsPage extends StatefulWidget {
  const SettingsPage({super.key});

  @override
  State<SettingsPage> createState() => _SettingsPageState();
}

class _SettingsPageState extends State<SettingsPage> {
  final TextEditingController _ctrl = TextEditingController();
  bool _testing = false;
  String? _testResult;

  @override
  void initState() {
    super.initState();
    final server = context.read<ServerProvider>();
    _ctrl.text = server.baseUrl;
  }

  @override
  void dispose() {
    _ctrl.dispose();
    super.dispose();
  }

  Future<void> _testConnection() async {
    setState(() {
      _testing = true;
      _testResult = null;
    });

    // 先保存，再测试（测试要用新地址）
    await context.read<ServerProvider>().update(_ctrl.text.trim());

    final res = await MovieApi.list(pageNum: 1, pageSize: 1);
    if (!mounted) return;

    setState(() {
      _testing = false;
      if (res.isSuccess) {
        _testResult = '✅ 连接成功';
      } else {
        _testResult = '❌ ${res.msg}';
      }
    });
  }

  Future<void> _reset() async {
    await context.read<ServerProvider>().reset();
    if (!mounted) return;
    setState(() {
      _ctrl.text = AppConfig.defaultBaseUrl;
      _testResult = null;
    });
    ScaffoldMessenger.of(context)
        .showSnackBar(const SnackBar(content: Text('已恢复默认地址')));
  }

  @override
  Widget build(BuildContext context) {
    final server = context.watch<ServerProvider>();

    return Scaffold(
      backgroundColor: AppTheme.bg,
      appBar: AppBar(
        backgroundColor: AppTheme.bg,
        title: const Text('服务器设置'),
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const Text(
            '后端地址',
            style: TextStyle(color: AppTheme.textPrimary, fontSize: 14),
          ),
          const SizedBox(height: 8),
          TextField(
            controller: _ctrl,
            style: const TextStyle(color: AppTheme.textPrimary),
            decoration: const InputDecoration(
              hintText: '例如 http://192.168.3.16:9090',
              hintStyle: TextStyle(color: AppTheme.textSecondary),
              helperText: '可省略 http://，结尾的斜杠会自动去掉',
              helperStyle: TextStyle(color: AppTheme.textSecondary, fontSize: 12),
            ),
          ),
          const SizedBox(height: 16),

          Row(
            children: [
              Expanded(
                child: ElevatedButton(
                  onPressed: _testing ? null : _testConnection,
                  style: ElevatedButton.styleFrom(
                    backgroundColor: AppTheme.brand,
                    foregroundColor: Colors.white,
                  ),
                  child: _testing
                      ? const SizedBox(
                          width: 18,
                          height: 18,
                          child: CircularProgressIndicator(
                              strokeWidth: 2, color: Colors.white),
                        )
                      : const Text('保存并测试连接'),
                ),
              ),
              const SizedBox(width: 10),
              OutlinedButton(
                onPressed: _reset,
                style: OutlinedButton.styleFrom(
                  side: const BorderSide(color: AppTheme.textSecondary),
                  foregroundColor: AppTheme.textSecondary,
                ),
                child: const Text('恢复默认'),
              ),
            ],
          ),

          if (_testResult != null) ...[
            const SizedBox(height: 16),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: AppTheme.surface,
                borderRadius: BorderRadius.circular(8),
              ),
              child: Text(
                _testResult!,
                style: const TextStyle(color: AppTheme.textPrimary, fontSize: 13),
              ),
            ),
          ],

          const SizedBox(height: 28),
          const Divider(color: Colors.white12),
          const SizedBox(height: 12),

          const Text(
            '在外使用说明',
            style: TextStyle(
                color: AppTheme.textPrimary,
                fontSize: 15,
                fontWeight: FontWeight.w600),
          ),
          const SizedBox(height: 10),
          const Text(
            '1. 在家中 WiFi 下：直接填局域网地址（如 http://192.168.3.16:9090），'
            '手机与服务器在同一网络即可。\n\n'
            '2. 想在外面（4G/别的 WiFi）观看：需要让服务器能从公网访问，'
            '常见做法是：\n'
            '   · 购买云服务器 + 域名，把后端和 MinIO 部署上去\n'
            '   · 或在路由器做端口映射 / 使用内网穿透（注意安全）\n\n'
            '3. 换服务器后：\n'
            '   · 在这里把地址改成新域名即可，App 不用重装\n'
            '   · 同时要修改后端 application.yml 里的 minio.public-url，'
            '否则海报图片仍指向旧地址会显示不出来。',
            style: TextStyle(
                color: AppTheme.textSecondary, fontSize: 13, height: 1.7),
          ),

          const SizedBox(height: 20),
          Text(
            '当前生效地址：${server.baseUrl}',
            style: const TextStyle(color: AppTheme.textSecondary, fontSize: 12),
          ),
        ],
      ),
    );
  }
}
