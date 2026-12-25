# Integrating `flutter_ui` on iOS (Add-to-App)

The [`flutter_ui/`](../flutter_ui) module is **100% shared between Android and iOS** and uses the same `MethodChannel`:

- channel: `org.obsandroid.port/studio`
- methods:
  - `getState` -> JSON of state (`scenes`, `activeScene`, `sources`, `audio`, `streaming`, `recording`, `studioMode`, `fps`, `render_ms`, `cpu`, `health`)
  - `executeAction` (`{"json": "..."}`) -> `switch_scene`, `transition`, `toggle_studio`, `toggle_stream`, `toggle_record`, `set_source_visible`, `set_volume`, `set_mute`
  - `attachPreview` (`width`, `height`) -> returns `textureId` (`FlutterTexture` / `CVPixelBuffer` from Metal/libobs)
  - `detachPreview`
  - `triggerVtuberGesture` (`id`, `durationMs`)
  - `setVtuberExpression` (`key`, `active`)
  - `setVtuberFraming` (`framing`)
  - `hasQtFallback` -> `false` on iOS (automatically hides the button for switching to Qt)
  - `getDefaultUiMode` / `setDefaultUiMode`

## Build the Flutter frameworks for Xcode (macOS)

```sh
cd flutter_ui
flutter build ios-framework --output=../out/ios-flutter-frameworks
```

In the iOS Xcode target (`ios/`), link `App.xcframework` and `Flutter.xcframework` from `out/ios-flutter-frameworks/Debug` (or `Release`). Implement `FlutterMethodChannel(name: "org.obsandroid.port/studio", ...)` and connect `FlutterTextureRegistry` to libobs's Metal buffer.
