// SPDX-License-Identifier: GPL-2.0-or-later
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:obs_flutter_ui/widgets/mobile_plugins.dart';

void main() {
  const studio = MethodChannel('org.obsandroid.port/studio');
  for (final size in [const Size(740, 360), const Size(360, 740)]) {
    testWidgets('Director validates and applies once $size', (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = size;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final messenger =
          TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
      var applies = 0;
      messenger.setMockMethodCallHandler(studio, (call) async {
        if (call.method == 'mobilePluginState') {
          return {'mode': 'timer', 'devices': [], 'sceneA': 'A', 'sceneB': 'A'};
        }
        expect(call.method, 'mobilePluginApply');
        expect(call.arguments['config']['sceneB'], 'B');
        applies++;
        return {};
      });
      addTearDown(() => messenger.setMockMethodCallHandler(studio, null));
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Builder(
              builder: (context) => TextButton(
                onPressed: () => showMobilePlugins(context, ['A', 'B'], []),
                child: const Text('Open'),
              ),
            ),
          ),
        ),
      );
      await tester.tap(find.text('Open'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Apply to this session'));
      await tester.pumpAndSettle();
      expect(applies, 0);
      expect(find.text('Choose two different scenes.'), findsOneWidget);
      final b = find.byKey(const ValueKey('sceneB'));
      await tester.ensureVisible(b);
      await tester.pumpAndSettle();
      await tester.tap(b);
      await tester.pumpAndSettle();
      await tester.tap(find.text('B').last);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Apply to this session'));
      await tester.pumpAndSettle();
      expect(applies, 1);
      expect(tester.takeException(), isNull);
    });
  }
}
