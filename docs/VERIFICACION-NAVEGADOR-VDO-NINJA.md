# Browser: GPU capture of VDO.Ninja — November 24, 2026

## Diagnosis

On Samsung SM-S931B, Android API 37, the configured link was already in view mode (`view`) and the page received video. Local WebView debugging showed `readyState=4`, active playback, 1278×651, and 171 decoded frames, with no video-element error.

The implementation captured the page with `WebView.draw(Canvas(bitmap))`. Chromium documents that software drawing omits features such as video and WebGL, and recommends using a `Presentation` window on a `VirtualDisplay` to capture WebView: [Chromium documentation](https://chromium.googlesource.com/chromium/src/+/refs/tags/108.0.5359.153/android_webview/docs/software_draw_deprecated.md).

The logs also contained DNS failures for some TURN/STUN servers. Confirmed video reception distinguishes those messages from the capture failure; DNS, certificates, and the user's link were not changed.

## Changes

- `BrowserSourceManager.java` uses a private virtual display with an accelerated WebView window. It does not mirror the physical screen or require MediaProjection.
- The `ImageReader` consumer drains frames on a capture thread to keep display latency low.
- `PixelCopy` captures the WebView window's Surface before the display compositor flattens transparency. Pixels are passed to libobs's existing asynchronous RGBA path.
- Only one copy may be pending per source. The bitmap copy and JNI delivery run outside the main thread. Buffers are not recycled while a copy is pending.
- In Interact mode, capture uses the dialog window and the WebView rectangle; closing the dialog restores the private window. Size changes recreate the surfaces, and destruction releases the display, window, and consumer.
- Page/HTTP error codes and JavaScript error messages are logged. New load messages retain only the host and omit URL parameters.
- The properties explain use of the `?view=...` link and the need to keep the sender active.

Reference for window capture: [Android PixelCopy](https://developer.android.com/reference/android/view/PixelCopy).

## Build and installation

> **Historical note:** This report records the initial test of the WebView/PixelCopy backend, before migration to GeckoView and routing through `LauncherActivity` (`QtObsActivity` now has `android:exported="false"` and is opened from within the app).

```powershell
& .\scripts\build-apk.ps1
adb -s '<serial ADB>' install -r android/app/build/outputs/apk/debug/app-debug.apk
adb -s '<serial ADB>' shell am start -W -n org.obsandroid.port/.LauncherActivity
```

- Build: `BUILD SUCCESSFUL`; JNI and Java compiled.
- ADB installation: `Success`; launch: `Status: ok`.
- Artifact: `artifacts/browser-vdoninja/obs-android-browser-gpu-arm64-debug.apk`.
- SHA256: `A69E90E3B29EFF7D1F1A82614868C4783E3392DF0304C464D0135EC7DD1CC860`.
- The APK preserves this session's Move and Stinger improvements. It was installed with `-r`, without clearing data.

## Device verification

- A private 1280×720 window was created, and the first GPU frame was delivered to JNI.
- The same real VDO.Ninja link resumed receiving video after restart. A physical phone capture showed the browser source video in the OBS canvas alongside the existing camera and background.
- In a later check, the session remained active with no video-element error, at sender resolution 1334×768 and 2920 decoded frames. The source output retained its configured 1280×720 size.
- No `FATAL EXCEPTION` or fatal process signals appeared during the check. Initial JavaScript messages from the page did not prevent reception or the observed composition.
- Recording and streaming were not started. Those paths were not verified by inspecting the canvas.

Local evidence in `out/browser-vdoninja-checks/`: page state before and after, `phone-gpu.png`, `final-runtime.log`, and `apk-build.log`. Private files containing user links or images are not part of the APK.

## Limitations

The controlled test of semitransparent alpha and WebGL in the canvas did not complete, so those cases are not declared validated. Page interaction, size changes, extended suspension, audio to the OBS mixer, multiple simultaneous browsers, and other devices were also not tested. Browser-source audio remains outside the scope of this video-capture change.
