import 'dart:convert';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:obs_flutter_ui/main.dart';
import 'package:obs_flutter_ui/services/obs_bridge.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('OBS Mobile Studio renders shell', (WidgetTester tester) async {
    await tester.pumpWidget(const ObsMobileStudioApp());
    expect(find.text('OBS Studio'), findsOneWidget);
  });

  test('lightweight polls retain sources and detect a remote scene change', () async {
    const channel = MethodChannel('org.obsandroid.port/studio');
    final messenger = TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    final calls = <bool>[];
    var scene = 'Input';
    var elapsed = 4;
    messenger.setMockMethodCallHandler(channel, (call) async {
      expect(call.method, 'getState');
      final full = call.arguments['includeSceneDetails'] as bool;
      calls.add(full);
      return jsonEncode({
        'activeScene': scene,
        'streaming': true,
        'streamSec': elapsed,
        'extraActiveCount': 1,
        if (full) ...{
          'scenes': ['Input', 'Program'],
          'sources': [
            {'id': scene == 'Input' ? 1 : 2, 'name': scene},
          ],
        },
      });
    });
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));

    final bridge = ObsBridge();
    final initial = await bridge.getState();
    elapsed = 5;
    final live = await bridge.getState(includeSceneDetails: false, previous: initial);
    expect(live.sources, same(initial.sources));
    expect(live.editorState, initial.editorState);
    expect(live.streamSec, 5);
    expect(live.extraActiveCount, 1);

    scene = 'Program';
    final moved = await bridge.getState(includeSceneDetails: false, previous: live);
    expect(moved.activeScene, 'Program');
    expect(moved.sources.single.id, 2);
    expect(moved.editorState, isNot(live.editorState));
    expect(calls, [true, false, false, true]);
  });
}
