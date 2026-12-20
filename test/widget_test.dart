import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:quick_ball_video/main.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('quickball/control');

  testWidgets('menampilkan pengaturan kontrol', (tester) async {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'status') {
        return {'overlay': false, 'media': false, 'seconds': 5};
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: Home()));
    await tester.pumpAndSettle();
    expect(find.text('Aktifkan Quick Ball'), findsOneWidget);
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, null);
  });
}
