# Original OBS Studio interface (C++/Qt 6.9.3, 16 KB, zero-copy, and RTMPS): Phase 7 verification

November 23, 2026; Samsung SM-S931B (`RFCY71VX7YV`, Adreno 830, Android 15) connected over ADB. APK `artifacts/phase7/obs-android-qt6-arm64-debug.apk` (68.874.120 bytes), SHA256 `CE1FCB0C6CF986C592A7A07AFA40875802DE0BD7C7F348AEFA32D32A1FE441FA`.

The complete original **OBS Studio (`frontend/`, C++, and Qt 6.9.3)** interface was built, linked, packaged, and verified on a physical Android ARM64 device (`arm64-v8a`), with all binaries 100 % aligned to **16 KB** pages. The build includes zero-copy GPU presentation using `AHardwareBuffer`, touch controls adapted for Android 15, local MP4 recording, and **live 1080p RTMPS** streaming.

## Dependencies and toolchain

- **Qt 6.9.3** (`tools/qt6/6.9.3/mingw_64` + `tools/qt6/6.9.3/android_arm64_v8a`, including `Qt6OpenGL` and `Qt6OpenGLWidgets`).
- **16 KB ELF alignment (`0x4000`)**: verified with `llvm-readelf -l` across all **26 packaged `.so` libraries** (`0` unaligned libraries; the Android 15 16 KB compatibility warning is gone).
- **`curl` (`curl-8_11_1`)** statically linked with MbedTLS 3.6.8 and **`nlohmann_json` (`v3.11.3`)**, built by `scripts/build-frontend-dependencies.ps1` into `out/deps/arm64-v8a`.
- Patch series `patches/obs-studio/0001`–`0005` (`0005-android-frontend.patch`, 76.231 bytes) verified against a clean clone of `upstream/obs-studio`; 60 files are registered in `android/source-manifest.json` and validated by `scripts/prepare-source.ps1`.

## Qt 6 / Android integration architecture

1. **Zero-copy GPU presentation with `AHardwareBuffer` (`libobs-opengl` -> `OBSQTDisplay`):**
   - `libobs/graphics/graphics.h`, `libobs-opengl/gl-android-loader.c` (`glBlitFramebuffer`, `glCheckFramebufferStatus`, `glFinish`, `glPixelStorei`), and `libobs-opengl/gl-android-egl.c` implement double-buffered `AHardwareBuffer` (`AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM`) backed by `EGLImageKHR` and GLES 3.2 FBOs. Frames are blitted directly into VRAM (`glBlitFramebuffer`), with automatic fallback to `glReadPixels` if a GPU lacks the required extension.
   - On Android, `OBSQTDisplay` (`frontend/widgets/OBSQTDisplay.hpp` / `.cpp`) inherits `QOpenGLWidget`, imports each `AHardwareBuffer` as a GLES texture using `eglGetNativeClientBufferANDROID` + `eglCreateImageKHR` + `glEGLImageTargetTexture2DOES`, and draws a quad without CPU copies. CPU usage fell from ~16,5–20,4 % (CPU readback) to ~7,5–8,9 % at `30.00 / 30.00 FPS`, including Studio Mode with two preview surfaces.
2. **Touch controls, dialogs, and native keyboard/clipboard on Android 15:**
   - **Native Android text editor (`QtObsActivity.openNativeTextInput` + `AndroidTouchHelper`)**: tapping any editable `QLineEdit` (`Server`, `Stream key`, scene/source names, URLs) intercepts `MouseButtonPress` / `RequestSoftwareInputPanel` and opens a native Android `AlertDialog` with a real `EditText` (`IME_FLAG_NO_EXTRACT_UI`), one-tap **paste** and **clear all** buttons, and support for the Samsung keyboard's native typing, deletion, and **recent clipboard items**.
   - **Android 15 Back gesture/button (`OnBackInvokedCallback`)**: bridged through JNI (`NativeBridge.handleAndroidBack`, resolved via `dlopen(..., RTLD_NOW | RTLD_NOLOAD)`) to Qt's GUI thread. It closes popups/menus first, then dialogs (`Settings`, `Add Source`, `Properties`, `Filters`, `Missing Files`) and the keyboard, without exiting or trapping the user.
   - **Automatic dialog and gesture settings (`frontend/utility/platform-android.cpp`)**: all `QDialog` windows are constrained and centered within `availableGeometry()` with a margin above the gesture bar; `QScroller` enables finger scrolling (`MousePressEventDelay = 0.0`, `DragStartDistance = 0.012`) without losing button taps; a long press (550 ms) synthesizes `QContextMenuEvent` (right-click).
3. **Hardware `AMediaCodec` encoders and RTMPS on Android 15:**
   - `frontend/settings/OBSBasicSettings.cpp`, `OBSBasicSettings_Stream.cpp`, and `OBSBasic.cpp` expose `Hardware (Android MediaCodec H.264)` (`android_mediacodec_h264`) and `AAC` (`android_mediacodec_aac`) in Simple output mode, with automatic fallback for existing profiles, removing the `CodecCompat.CodecMissingOnExit` warning.
   - `android/app/src/main/cpp/android-encoders.cpp` continuously drains the `AMediaCodec` output queue before waiting for input buffers (using an internal FIFO and retries for up to 300 ms). It honors `stride` and `slice-height` returned by `AMediaCodec_getInputFormat` for stable 1080p on Qualcomm hardware.
   - `plugins/obs-outputs/librtmp/rtmp.c` loads Android root CA certificates from `/apex/com.android.conscrypt/cacerts/` (Android 14/15+), falling back to `/system/etc/security/cacerts/`, for TLS-verified **RTMPS** connections.

## Verified evidence from physical device (`SM-S931B`)

- **16 KB alignment**: `Checked 26 packaged .so libraries. Unaligned count: 0`.
- **Arranque Qt 6.9.3 + zero-copy**: `Qt Version: 6.9.3 (runtime), 6.9.3 (compiled)`, `Android zero-copy AHardwareBuffer presentation: enabled`, `30.00 / 30.00 FPS` with CPU ~7,5–8,9 % (`out/phase7/v1_main.png`, `out/phase7/v2_dialog.png`).
- **Local MP4 recording via the `Start Recording` button**: file `out/phase7/recorded-sample.mp4` (16.386.706 bytes, `probe_score=100`), verified with `ffprobe`:
  - video: `h264` (`android_mediacodec_h264`), `1280×720`, `30/1 fps`, `bt709`, `747` frames (`24,900 s`, `5,097 Mbps`).
  - audio: `aac (LC)`, `48000 Hz`, stereo, `1167` frames (`24,896 s`, `160 kbps`), A/V sync within 4 ms.
- **Live 1080p RTMPS streaming via the `Start Streaming` button**: successful TLS connection to `rtmps://live-api-s.facebook.com:443/rtmp/` (`57.144.206.149`) (`==== Streaming Start ====`), `1920×1080 @ 30 FPS`, `6000 kbps` hardware H.264 (`stride=1920 slice_height=1080`) + `160 kbps` stereo AAC, with no TLS or encoder errors (`files/obs-studio/logs/2026-11-23 14-32-35.txt`).
- **Settings, native text editor, and Studio Mode**: server/key editing and paste, **settings** saved (`Settings changed (stream 1, outputs)`), dialogs closed with **Back**, and live composition from `Camera (Android)` (`out/phase7/final_rtmp_live.png`, `out/phase7/final_1_settings.png`, `out/phase7/final_2_salida.png`).

## Reproducible build commands

```powershell
& .\scripts\prepare-source.ps1
& .\scripts\build-frontend-dependencies.ps1
& .\scripts\build-libobs.ps1 -Frontend
& .\scripts\build-apk.ps1
```
