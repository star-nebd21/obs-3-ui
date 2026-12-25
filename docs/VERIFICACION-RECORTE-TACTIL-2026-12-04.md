# Touch cropping for sources — December 4, 2026

Touch-friendly cropping controls were added to Qt, Flutter, and Compose. Cropping modifies the scene item, like an OBS transform; it does not add a filter to every instance of the source.

## usage

1. Select a source on the canvas or in the source list.
2. Tap **Crop**. In Qt, it is also available under **Tools → Touch Crop Source…**.
3. Drag **Left**, **Right**, **Top**, or **Bottom**. The **− / +** buttons adjust by **1 or 10 pixels**. The preview updates immediately.
4. **Clear Crop** removes only the four margins. **Reset to Initial** restores the values that were present when the panel opened. **Done** saves and closes.

The Qt panel is independent and docks beside the preview in landscape or in the lower half in portrait. Flutter and Compose use a scrollable bottom panel. Adjustment buttons have touch targets of at least 44 logical units. Sliders can crop more than 45% of a dimension and constrain each edge against the opposite edge, preserving at least one pixel.

Locked sources and sources without video dimensions cannot be edited. Flutter and Compose pin the destination scene when the editor opens and serialize changes through JNI, coalescing intermediate events from fast slider movements. Changes are saved on release and on close. In Qt, closing the panel adds an undo operation that restores only the edited item's margins.

## Files

- Flutter: `flutter_ui/lib/widgets/touch_crop_editor.dart`, accessed from `studio_pro_widgets.dart` and `main.dart`.
- Compose: `SourceCropSheet.kt`, accessed from `ObsStudioApp.kt`; `ObsModels.kt` and `ComposeStudioActivity.kt` pass existing dimensions and margins.
- JNI: `obs-flutter-studio-ops.cpp` validates margins against actual dimensions and can pin the scene for `transform_set`.
- Reproducible Qt change: `patches/obs-studio/0030-android-touch-source-crop.patch` and hashes in `android/source-manifest.json`. The patch adds `frontend/utility/android-touch-crop.hpp` and access points in `android-tools.cpp`.

## Verification

- **PASS:** Flutter analysis completed without issues.
- **PASS:** Seven widget tests covered existing large crops; opposite-edge limits; 1/10 px buttons; ordered writes and saving on Back; clearing/restoring without resetting transforms; locked/dimensionless sources; and 320×640 and 780×360 screens without overflow. Some cases are grouped in the same test.
- **PASS:** Qt frontend ARM64 build and link.
- **PASS:** Compose module and Android bridge Kotlin build.
- **PASS:** The patch reproduces both Qt files exactly; all manifest hashes match the prepared source.
- **PASS:** ARM64 debug APK built with OMT and Advanced Scene Switcher. The APK's three libraries (Qt, JNI, and Flutter AOT) match their final packaged outputs; Flutter also matches the AAR, and the Qt build identifier matches the newly linked frontend. Evidence: `out/touch-crop/package-check.json`.

Flutter tests use a simulated bridge: they verify interactions, values, and request ordering, not pixels rendered by libobs. `adb devices -l` found no connected devices. Installation, visual checks with real video, physical use of the controls in all three interfaces, and persistence across a phone restart remain pending.

Records from this run are in `out/touch-crop/`. The APK is built at `android/app/build/outputs/apk/debug/app-debug.apk`, including OMT and Advanced Scene Switcher.

SHA256 of the APK verified: `6d53401b47890821d9b9d5e1f1f58d6acbb5fdc42470d0998ae247bd3bdfc691`.

## Later phone check

The APK was installed in the main package on the same December 4. During the product review, the **0 → 1 → 0 px** crop workflow was checked in Qt and Compose on screen sources and in Flutter on the camera. Qt also respected the camera lock. After returning to Qt, the margins and lock were restored; comparison found a difference in the camera's relative coordinate, while absolute position and scale were preserved. This is not described as an exact restoration of every field.

Real captures exposed panel-space limitations, differences between interfaces, and a capture-consent flow that needs improvement. Details, evidence, and closure criteria are in the [mobile consolidation plan](PLAN-CONSOLIDACION-MOVIL-2026-12-04.md).
