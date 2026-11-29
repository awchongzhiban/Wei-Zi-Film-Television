import 'package:flutter/material.dart';

/// 应用主题：深色为主（看影视的场景，与 Web 端保持一致）
class AppTheme {
  AppTheme._();

  static const Color brand = Color(0xFF0098FF);
  static const Color brandAlt = Color(0xFF43E700);
  static const Color bg = Color(0xFF101010);
  static const Color surface = Color(0xFF1C1C1C);
  static const Color textPrimary = Color(0xFFECECEC);
  static const Color textSecondary = Color(0xFF9E9E9E);

  /// VIP 角标渐变。
  /// 原先在 movie_card 与 detail_page 各硬编码一份同样的色值，
  /// 改动时要改两处、容易漏。统一收到这里。
  static const LinearGradient vipGradient = LinearGradient(
    colors: [Color(0xFFFF9800), Color(0xFFFF5722)],
  );

  static ThemeData dark() {
    // 不传 useMaterial3：自 Flutter 3.16 起该标志默认为 true（Material 3 已是默认），
    // 官方文档明确标注它是"临时标志、后续会移除"，因此这里不再显式传值，
    // 避免将来该参数被删除时编译报错。本项目的依赖已要求 Flutter >= 3.44，
    // 远高于 3.16，所以不传也一定是 Material 3。
    final base = ThemeData.dark();
    return base.copyWith(
      scaffoldBackgroundColor: bg,
      colorScheme: base.colorScheme.copyWith(
        primary: brand,
        secondary: brandAlt,
        surface: surface,
      ),
      appBarTheme: const AppBarTheme(
        backgroundColor: bg,
        elevation: 0,
        centerTitle: false,
        titleTextStyle: TextStyle(
          color: textPrimary,
          fontSize: 18,
          fontWeight: FontWeight.w600,
        ),
        iconTheme: IconThemeData(color: textPrimary),
      ),
      bottomNavigationBarTheme: const BottomNavigationBarThemeData(
        backgroundColor: surface,
        selectedItemColor: brand,
        unselectedItemColor: textSecondary,
        type: BottomNavigationBarType.fixed,
      ),
      // 注意：这里刻意不设置 cardTheme。
      // Flutter 3.27 前后 CardTheme 被改名为 CardThemeData，写死任一个都可能在
      // 另一版本上编译失败；本项目 Card 用得少，交给默认样式即可。
      dividerColor: Colors.white12,
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: surface,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(10),
          borderSide: BorderSide.none,
        ),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      ),
    );
  }
}
