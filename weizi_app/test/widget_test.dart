// 启动冒烟测试。
//
// 说明：flutter create 生成的原始测试是针对「计数器示例」的，
// 引用了一个不存在的 MyApp 类，与本项目无关，已替换。
//
// 这里的目的是验证 App 能正常构建出首帧（不依赖网络）。
// 用 SharedPreferences.setMockInitialValues 提供本地存储，
// 避免测试去访问真实存储；只 pump 一帧，不等待异步网络请求，
// 因此不会因子组件的接口调用而失败。
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:weizi_app/main.dart';

void main() {
  testWidgets('App builds and shows splash screen', (WidgetTester tester) async {
    // 提供本地存储的 mock 初始值
    SharedPreferences.setMockInitialValues({});

    await tester.pumpWidget(const WeiziApp());

    // 只推进一帧，确认首帧能渲染出来（不做网络相关断言）
    await tester.pump();

    // 启动页应当出现应用名称
    expect(find.text('微籽影视'), findsOneWidget);
  });
}
