# OBS for Android Architecture

## Current implementation architecture (Flutter or Qt + libobs + JNI)

`LauncherActivity` selects the saved preference, with **Flutter as the default**. `FlutterStudioActivity` starts libobs directly through `obs-flutter-engine.cpp`, without loading the Qt frontend. `QtObsActivity` hosts the complete OBS frontend with Qt 6.9.3 and owns the libobs session in that mode. `CaptureService` maintains producers and the foreground service when needed; it is neither a second compositor nor the owner of the frontend.

The modes share profiles and collections on disk. Flutter persists scenes and audio using merged saves, preserves filters from unloaded plugins, and updates only edited server/key fields in the service. Audio channels 1–6 belong to the loaded collection. The Preview callback uses a published strong reference without locking the controller mutex; reconfiguration waits for rendering outside that mutex.

```text
LauncherActivity → FlutterStudioActivity (default) → JNI / libobs
                 ↘ QtObsActivity → frontend Qt / libobs
```

The following list describes capabilities integrated in Qt mode and shared adapters; it does not certify that every panel/plugin has an equivalent control in Flutter.

```text
QtObsActivity (Qt 6.9.3 Frontend + Touch Panels)
        │
        ├── libobs original + backend EGL / GLES 3.2
        │     ├── Native GPU sources: Camera2 / MediaProjection / Browser & HTML GeckoView (AHardwareBuffer → EGLImage,
        │     │     including VerticalDualBgAlpha and ChromaKeyAlpha GPU alpha with AndroidRgbaFrame fallback),
        │     │     CPU graphics (premultiplied AndroidRgbaFrame),
        │     │     VTuber (PNG / Live2D / VRM WebGL2 SideBySideAlphaPack), SRT, RIST, NDI, OMT
        │     ├── GPU filters: Color Wheels (LGG), Shape Mask, 3D Perspective,
        │     │     Background Removal / AI Bokeh (asynchronous double-buffer PBO + MediaPipe)
        │     ├── Encoders: MediaCodec H.264 / HEVC / AV1 (EGL Surface zero-copy + opt-in thermal governor
        │     │     `android_thermal_bitrate`), `android_cpu_h264`, `obs_x264`, and shared AAC
        │     └── Outputs: RTMP/RTMPS, MP4, 9:16 Vertical + Backtrack, ISO multi-source / 2×2 mosaic,
        │           Instant Replay (byte-bounded ring buffer), SRT, RIST, NDI, HDMI/Miracast
        │
        └── Java / JNI layer (obs-android-jni)
              ├── CaptureService (FGS + renewable WakeLock with timeout + audio hotplug)
              ├── ThermalController (hardware thermal tier separate from Eco Mode + cross-cutting StudioIdle)
              ├── BrowserSourceManager (GeckoView + VirtualDisplay + Presentation: HardwareBuffer zero-copy / PixelCopy fallback)
              ├── LiveGraphicsManager (Scoreboard, Lower Third, Timer, Bible, Weather, Titles)
              ├── PtzControlManager (VISCA UDP/TCP, ONVIF SOAP LAN without redirects + bounded WS-Discovery, Pelco-D, PS gamepad)
              ├── WebRemoteServer (HTTP/WS loopback/LAN with ephemeral token, Host+Origin validation, and active socket closure)
              ├── SecretStore (AES-256-GCM encryption in AndroidKeyStore for PC Remote / PTZ credentials)
              └── ExternalDisplayManager / PluginInstaller (ELF ARM64 + Zip-Slip/Zip-Bomb limits + `.revisions/` cleanup)
```

The local `WebRemoteServer` remains bound to `127.0.0.1` until LAN remote control is enabled with a QR code; Web Remote and local VTuber assets use separate tokens and validate the `Host` header. `obs_android_prepare_shutdown` / `android_session_close` drain JNI deliveries; ISO/replay also uses an operation barrier that includes resources removed from globals by workers. `NativeBridge.reopenSession` reopens callback admission; it is not the interface-switching mechanism.

When switching modes, outputs and pending work are checked; Qt saves and blocks its UI on its own thread, and producers and native resources are stopped. Only after explicit confirmation is sent to the `:switch` process does it terminate the previous process and check its exit before launching the new one. Switching is rejected during streaming, recording, or export. These behaviors are implemented; test evidence and its limitations are documented separately in the [EGM remediation report](audits/2026-11-30/remediacion.md), without claiming that all race conditions are impossible.

---

## Historical port reference (Phase 1 diagnostic — archived)

> **Historical note:** The following section documents the original static analysis performed in Phase 1 on `upstream/obs-studio/`, before building `libobs`, MediaCodec, and the Qt 6.9.3 frontend described above. It is retained solely as technical evidence of the blockers resolved by the patch series in `patches/obs-studio/` (tracked in `android/source-manifest.json`). `audit-phase1.ps1` locates the critical points again and saves their actual line numbers in `out/phase1/source-evidence.json`.

## Reusable components

| Subsystem | Original sources | Planned reuse |
| --- | --- | --- |
| Initialization, recording, and lifecycle | `libobs/obs.c`, `obs-module.c`, `obs-data.c`, `obs-properties.c` | Keep the core; adapt paths, module loading, and resources for the Android sandbox. |
| Scenes, sources, canvas, and transforms | `libobs/obs-scene.c`, `obs-source.c`, `obs-canvas.c`, `obs-view.c` | Preserve scenes, layer order, scaling, cropping, signals, and references. The UI will call these APIs through JNI. |
| Audio mixer | `libobs/obs-audio.c`, `obs-audio-controls.c`, `media-io/audio-io.c`, `audio-resampler-ffmpeg.c` | Preserve mixing and synchronization. Capture and monitoring use separate platform adapters. |
| Video composition | `libobs/obs-video.c`, `obs-display.c`, `graphics/graphics.c`, `graphics/effect*.c`, `obs-video-gpu-encode.c` | Keep the compositor; implement the graphics backend operations for EGL/GLES. |
| Filters and transitions | `obs-source-transition.c`, `plugins/obs-filters/`, `plugins/obs-transitions/` | Reuse effect logic and formats. Validate shader translation to GLSL before declaring compatibility. |
| Encoders, services, and outputs | `obs-encoder.c`, `obs-output.c`, `obs-service.c` | Preserve module and package contracts. Register MediaCodec as an OBS encoder. |
| RTMP, TLS, and MP4 recording | `plugins/obs-outputs/rtmp-stream.c`, `librtmp/`, `flv-mux.c`, `mp4-output.c`, `mp4-mux.c` | Adapt the original code with MbedTLS 3.x; verify codec, network, and storage headers. |
| Media, decoding, and conversion | `plugins/obs-ffmpeg/`, `shared/media-playback/`, `libobs/graphics/graphics-ffmpeg.c`, `media-io/*ffmpeg.c` | FFmpeg remains necessary even when MediaCodec is used for encoding. |
| Desktop UI | `frontend/`, `shared/qt/`, `frontend/cmake/ui-qt.cmake` | Qt Widgets/Network/Svg/Xml and the desktop frontend are outside the minimum scope. They are not libobs dependencies. |
| Other items | `deps/`, `shared/`, `cmake/`, `test/`, `docs/sphinx/` | Utilities, included code, build configuration, tests, and API documentation. |

Studio Mode logic also lives in the frontend: keeping libobs does not automatically port Preview/Program management, profile persistence, docks, or Qt tools. A touch UI must manage two views/scenes using the original APIs without duplicating the compositor.

## Confirmed blockers

1. **The SDK CMake version is too old.** The root project and libobs require `3.28...3.30`; the installed SDK contains 3.22.1. The failure was reproduced. Portable CMake 3.30.8 was added and verified in the workspace.
2. **Platform selection is based on the host.** `cmake/common/osconfig.cmake` uses `CMAKE_HOST_SYSTEM_NAME`. On Windows, it enables `OS_WINDOWS` even when the target is Android. The root build also calls `cmake/windows/architecture.cmake` based on the host; configuring with the NDK's Clang then requests the Windows SDK. Installing another Windows SDK does not fix this port: host and target must be separated.
3. **There is no Android branch for libobs.** `libobs/CMakeLists.txt` selects Windows/macOS/Linux/BSD implementations and its module loader using `PLATFORM_ID`. Android has neither a platform implementation nor a loader. Forcing `OS_LINUX` pulls in X11/XCB/LibUUID and optionally PulseAudio/Wayland; that is not a solution.
4. **The POSIX layer is not directly compatible with Android.** `util/platform-nix.c` includes `<uuid/uuid.h>`, XDG paths, executable-relative data resolution, screensaver inhibition, and `/proc` access. NDK r29 does not provide the UUID header; the failure was reproduced with the exact include. Reuse compatible POSIX operations and adapt the rest specifically; do not assume unrestricted `/proc` access.
5. **Desktop OpenGL.** `libobs-opengl/gl-subsystem.c` requires OpenGL 3.3 and desktop extensions; `gl-shaderparser.c` generates `#version 330`. `gl-stagesurf.c` uses `glGetTexImage` and `glMapBuffer`, while other paths use BGRA, clamp-to-border, and sRGB controls that require capability-based decisions. Rejection of `glGetTexImage` with GLES headers was reproduced. EGL manages contexts and surfaces; it does not translate OpenGL to GLES.
6. **Dynamic loading and assets.** `obs-core-modules-loader-nix.c` searches for modules and data relative to the executable. On Android, the executable is the application process; use `nativeLibraryDir`, package `lib/<abi>/lib*.so`, and extract assets/data to private storage. SONAME names/versions must be valid for Android. Do not download executable code into data directories.
7. **Desktop binary dependencies.** obs-deps packages for Windows/macOS are not Android ELF binaries. FFmpeg, jansson, and the remaining libraries must be built for Bionic/ARM64 with the same NDK/API; preserve SIMD using SIMDe. Uthash and SIMDe are headers, not DLLs to install.
8. **Capture and encoding depend on the OS.** This codebase has no Camera2/MediaProjection source or OBS MediaCodec encoder. Windows/macOS/Linux capture plugins do not implement Android contracts.
9. **FFmpeg recording helper.** `plugins/obs-ffmpeg/obs-ffmpeg-mux.c` launches `obs-ffmpeg-mux` with `os_process_pipe_create2`. Reuse requires resolving packaging/execution and Android restrictions; prioritize evaluating the MP4 muxer already included in `obs-outputs`, while documenting format limitations explicitly.
10. **Persistence and lifecycle.** Surfaces, EGL context, camera, permissions, audio, and screen access can be revoked. The Activity must not be the engine's sole owner; the service needs defined states and orderly shutdown. This requires later tests and is not validated by a build.

## Operating-system separation

| Platform | Examples that must not be included in the Android target |
| --- | --- |
| Windows | `libobs-d3d11/`, `libobs-winrt/`, `obs-windows.c`, WASAPI, DirectShow, ASIO, GDI and captures with hooks Win32. |
| macOS | `libobs-metal/`, `obs-cocoa.m`, AVFoundation, VideoToolbox, Syphon, CoreAudio, and macOS virtual cameras. |
| Linux/BSD | `obs-nix-x11.c`, GL X11/Wayland, XCB, PulseAudio, ALSA, PipeWire, JACK, V4L2, OSS, and desktop sndio. |
| shared | Scenes, sources, signals, data, mixing, encoders/outputs/services, compatible filters, RTMP, and portable utilities. |

Plugin category 3 means that **the current module** does not provide a usable Android implementation, not that its functionality must disappear. Essential capabilities are provided through the native Android modules described in the implemented architecture at the beginning of this document (`Camera2`, `MediaProjection`, `AudioRecord`, `MediaCodec`, `BrowserSourceManager`, `LiveGraphicsManager`, `SRT`, `RIST`, `NDI`, `PTZ`, `ISO/Replay`). Vulkan remains an optional future backend after GLES 3.2 is functional.

---

## Project technical glossary

- **`AndroidRgbaFrame`** (`android/app/src/main/cpp/android-rgba-frame.cpp`): triple-buffered pipeline backed by `AHardwareBuffer` + `EGLImageKHR` for RGBA delivery from CPU producers (`LiveGraphicsManager`, `PNGTuber`, and the `PixelCopy` fallback).
- **Merged save** (`obs-flutter-engine.cpp`): Flutter collection-persistence strategy that combines edited scenes/audio with the existing on-disk JSON without deleting filters from plugins not loaded in the Flutter process.
- **`:switch` process** (`ModeSwitchActivity.java`): isolated helper process that terminates the previous main process and waits for it to exit completely before starting the alternate frontend (`FlutterStudioActivity` ↔ `QtObsActivity`).
- **`FGS`** (*Foreground Service*, `CaptureService.java`): Android foreground service with `camera|microphone|mediaProjection|specialUse` types.
- **`EGM`** (*Extended Goldfish Method*): regression-audit and verification methodology used in this repository (`scripts/test-egm-device.ps1`).
