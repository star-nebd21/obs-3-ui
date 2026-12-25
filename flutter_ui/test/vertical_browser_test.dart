// SPDX-License-Identifier: GPL-2.0-or-later
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:obs_flutter_ui/main.dart';
import 'package:obs_flutter_ui/services/obs_bridge.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('org.obsandroid.port/studio');
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  final bounds = <Map>[];
  final actions = <Map>[];

  setUp(() {
    bounds.clear();
    actions.clear();
    messenger.setMockMethodCallHandler(channel, (call) async {
      switch (call.method) {
        case 'getBrowserDocks':
          return '[{"title":"Login","url":"https://example.org","uuid":"1dock"}]';
        case 'browserDockBounds':
          bounds.add(call.arguments as Map);
        case 'getMultistream':
          return jsonEncode({
            'vertical': {
              'res': 1,
              'bitrate': 12000,
              'scene': 'Portrait',
              'sceneChoices': ['Portrait'],
              'key': 'test-key',
            },
          });
        case 'multistreamAction':
          actions.add(jsonDecode(call.arguments['json'] as String) as Map);
          return '{"ok":true}';
      }
      return null;
    });
  });
  tearDown(() => messenger.setMockMethodCallHandler(channel, null));

  test('Qt placement survives Flutter edits and old dock IDs migrate', () {
    for (final id in ['1234dock', 'abcdeffedcba']) {
      final dock = ObsBrowserDock.fromJson({'uuid': id});
      expect(dock.qtPlaced, !id.endsWith('dock'));
      final imported = ObsBrowserDock.fromJson({
        ...dock.toJson(),
        'qtPlaced': true,
      });
      expect(imported.toJson()['qtPlaced'], isTrue);
      expect(imported.nativeId, dock.nativeId);
    }
  });

  Future<void> openTab(WidgetTester tester, Size size, String tab) async {
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetViewInsets);
    await tester.pumpWidget(const ObsMobileStudioApp());
    await tester.pump();
    await tester.ensureVisible(find.text(tab));
    await tester.pump();
    await tester.tap(find.text(tab));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 450));
    await tester.pump();
  }

  for (final size in [const Size(390, 840), const Size(840, 390)]) {
    testWidgets('IME keeps native browser visible at $size', (tester) async {
      await openTab(tester, size, 'Panels');
      expect(bounds.last['visible'], isTrue);
      final initial = bounds.last;
      bounds.clear();
      final keyboard = (size.height * 0.58).roundToDouble();
      for (final inset in [keyboard / 2, keyboard]) {
        tester.view.viewInsets = FakeViewPadding(bottom: inset);
        await tester.pump();
        await tester.pump();
      }
      expect(bounds, isNotEmpty);
      expect(bounds.every((rect) => rect['visible'] == true), isTrue);
      expect(bounds.last['id'], initial['id']);
      expect(
        bounds.last['y'] + bounds.last['h'],
        lessThanOrEqualTo(size.height - keyboard + 1),
      );
      tester.view.resetViewInsets();
      await tester.pump();
      await tester.pump();
      expect(bounds.last, initial);
      await tester.pumpWidget(const SizedBox.shrink());
    });
  }

  testWidgets('Vertical saves existing output without going live', (
    tester,
  ) async {
    await openTab(tester, const Size(390, 840), 'Vertical');
    expect(find.text('1080 × 1920  ·  12000 kbps'), findsOneWidget);
    expect(find.text('Scene · Portrait'), findsOneWidget);
    await tester.tap(find.text('Streaming'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 350));
    expect(
      tester.widget<TextField>(find.byType(TextField).last).obscureText,
      isTrue,
    );
    await tester.tap(find.text('720x1280'));
    await tester.pump();
    await tester.tap(find.text('Save'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 700));
    expect(actions.single['action'], 'save_vertical');
    expect(actions.single['res'], 0);
    expect(actions.single['bitrate'], 12000);
    expect(actions.single['key'], 'test-key');
    expect(actions.single.containsKey('scene'), isFalse);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
