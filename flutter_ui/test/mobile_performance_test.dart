// SPDX-License-Identifier: GPL-2.0-or-later
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:obs_flutter_ui/services/obs_bridge.dart';
import 'package:obs_flutter_ui/theme/obs_theme.dart';
import 'package:obs_flutter_ui/widgets/mobile_performance.dart';

class FakeMobile extends ObsBridge {
  String selected = 'AUTO';
  final samples = <bool>[];
  @override
  Future<bool> oneHand([bool? enabled]) async => enabled ?? false;
  @override
  Future<Map<String, dynamic>> mobilePolicy([String? profile]) async {
    selected = profile ?? selected;
    return {
      'selected': selected,
      'effective': selected == 'AUTO' ? 'BALANCED' : selected,
      'soc': 'Samsung',
      'cores': 8,
      'ram': 11200,
      'thermal': 1,
      'guard': true,
      'preview': 12,
      'browser': 15,
      'forecast': .8,
    };
  }

  @override
  Future<List<Map<String, dynamic>>> sourceTimings(bool enabled) async {
    samples.add(enabled);
    return [
      {'name': 'Web', 'tickMs': .01, 'renderMs': .10},
      {'name': 'Filter', 'parent': 'Camera', 'tickMs': .05, 'renderMs': .33},
    ];
  }
}

void main() {
  for (final size in [const Size(320, 640), const Size(780, 360)]) {
    testWidgets('Profiles, layout and sampler stop at $size', (tester) async {
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final bridge = FakeMobile();
      bool layout = false;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: MediaQuery(
              data: MediaQueryData(
                size: size,
                textScaler: const TextScaler.linear(1.25),
              ),
              child: MobilePerformanceSheet(
                bridge: bridge,
                palette: kObsThemes.first,
                oneHand: false,
                onLayout: (v) => layout = v,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final scroll = find.byType(Scrollable).first;
      Future<void> press(String title) async {
        final action = find.text(title);
        await tester.scrollUntilVisible(action, 100, scrollable: scroll);
        await tester.ensureVisible(action);
        await tester.pumpAndSettle();
        await tester.tap(action);
        await tester.pumpAndSettle();
      }

      await press('Eco');
      expect(bridge.selected, 'ECO');
      await press('One-handed mode');
      expect(layout, isTrue);
      await press('Measure for 20 seconds');
      await tester.pump(const Duration(seconds: 2));
      await tester.scrollUntilVisible(find.text('Web'), 80, scrollable: scroll);
      expect(
        tester.getTopLeft(find.text('Camera › Filter')).dy,
        lessThan(tester.getTopLeft(find.text('Web')).dy),
      );
      await tester.pump(const Duration(seconds: 21));
      expect(bridge.samples.last, isFalse);
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox());
    });
  }
}
