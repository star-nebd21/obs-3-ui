// SPDX-License-Identifier: GPL-2.0-or-later
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:obs_flutter_ui/services/obs_bridge.dart';
import 'package:obs_flutter_ui/theme/obs_theme.dart';
import 'package:obs_flutter_ui/widgets/vertical_studio.dart';

class _StudioBridge extends ObsBridge {
  final calls = <Map<String, dynamic>>[];
  final previews = <String?>[];
  @override
  Future<ObsMultistreamState> getMultistream() async =>
      ObsMultistreamState.fromJson({
        'vertical': {
          'program': 'Game',
          'mainScenes': ['Game', 'Pause'],
          'independent': ['[V] Camera'],
          'sceneChoices': ['[V] Camera', 'Previous'],
          'fit': 4,
          'resolved': '[V] Camera',
          'links': {'Game': '[V] Camera', 'Pause': '__UNLINKED__'},
          'bitrate': 4800,
        },
      });

  @override
  Future<ObsActionResult> multistreamAction(
    Map<String, dynamic> payload,
  ) async {
    calls.add(payload);
    return const ObsActionResult(ok: true);
  }

  @override
  Future<int?> attachStudioPreview({
    int width = 960,
    int height = 540,
    String? verticalScene,
  }) async {
    previews.add(verticalScene);
    return 4;
  }

  @override
  Future<Map<String, dynamic>> sceneSourceAction(
    Map<String, dynamic> payload,
  ) async {
    calls.add(payload);
    return {
      'ok': true,
      'sources': [
        {
          'name': 'Color',
          'id': 1,
          'visible': true,
          'w': 720,
          'h': 1280,
          'srcW': 1920,
          'srcH': 1080,
        },
      ],
      'inputs': ['Color'],
    };
  }
}

void main() {
  late _StudioBridge bridge;
  setUp(() => bridge = _StudioBridge());
  Future<void> panel(WidgetTester tester, {bool editor = false}) async {
    tester.view.physicalSize = const Size(360, 780);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final palette = kObsThemes.first;
    await tester.pumpWidget(
      MaterialApp(
        theme: palette.toMaterialTheme(),
        home: editor
            ? VerticalEditor(
                bridge: bridge,
                palette: palette,
                scene: '[V] Camera',
              )
            : Scaffold(
                body: VerticalOutputPanel(
                  bridge: bridge,
                  palette: palette,
                  program: 'Game',
                  scenes: const ['Game', 'Pause'],
                  openEditor: (name) async => bridge.previews.add(name),
                ),
              ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('Copy Program does not activate or overwrite the output', (
    tester,
  ) async {
    await panel(tester);
    expect(find.text('Linked · Camera'), findsOneWidget);
    expect(find.text('Edit sources'), findsOneWidget);
    await tester.tap(find.text('Edit sources'));
    await tester.pumpAndSettle();
    expect(bridge.previews, ['[V] Camera']);
    await tester.tap(find.text('Copy Program'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'Presentation');
    await tester.tap(find.text('Create'));
    await tester.pumpAndSettle();
    expect(bridge.calls.single, {
      'action': 'layout_create',
      'program': true,
      'name': 'Presentation',
    });
  });
  testWidgets('Assign a specific layout to the second horizontal scene', (
    tester,
  ) async {
    await panel(tester);
    await tester.tap(find.text('Links'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Keep previous').hitTestable());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Camera').last);
    await tester.pumpAndSettle();
    expect(bridge.calls.single, {
      'action': 'layout_link',
      'main': 'Pause',
      'scene': '[V] Camera',
    });
  });
  testWidgets('Output framing only patches the chosen mode', (tester) async {
    await panel(tester);
    await tester.tap(find.text('Output'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Linked scenes').hitTestable());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Program + blurred background').last);
    await tester.pumpAndSettle();
    expect(bridge.calls.single, {'action': 'save_vertical', 'fit': 3});
  });
  testWidgets(
    'Editing a vertical item never targets the horizontal scene with the same item id',
    (tester) async {
      await panel(tester, editor: true);
      expect(bridge.previews, ['[V] Camera']);
      await tester.tap(find.byTooltip('Hide'));
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('Decrease'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Crop'));
      await tester.pumpAndSettle();
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(
        bridge.calls.map((c) => c['action']),
        containsAll(['set_source_visible', 'transform_delta', 'transform_set']),
      );
      for (final call in bridge.calls) {
        expect(call['verticalScene'], '[V] Camera');
        expect(call.containsKey('scene'), isFalse);
      }
    },
  );
}
