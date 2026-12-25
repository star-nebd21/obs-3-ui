# Dependencies and build commands

## Current build environment (ARM64 Android + Flutter + Qt 6.9.3)

| Tool | Pinned/required version | Purpose |
| --- | --- | --- |
| Git | 2.40+ | Check out official sources (`upstream/`) and apply patches |
| Android SDK | `compileSdk = 36`, `targetSdk = 36`, `minSdk = 29` *(also verified on Android 17 / API 37 devices)* | Build and package `android/app/build.gradle.kts` (`arm64-v8a`) |
| Android Build Tools | `36.0.0` | APK packaging |
| Android NDK | `29.0.14206865` (Clang 21) | Native C17/C++17 build (`aarch64-linux-android29`) |
| JDK | OpenJDK 21 (for example, Android Studio's `jbr`) | Gradle 8.13 and Java build |
| Portable CMake | `3.30.8` (downloaded to `tools/`, SHA-256 verified) | Meets the `obs-studio` minimum of 3.28 |
| Ninja | `1.10.2+` (included in SDK `cmake/3.22.1/bin/ninja.exe`) | Fast build generator |
| Qt 6 Android + Host | `6.9.3` (`android_arm64_v8a` + `mingw_64` in `tools/qt6/6.9.3/` or `QT6_ANDROID_DIR`) | Complete OBS frontend in `QtObsActivity` |
| Flutter / Dart | `3.44.4` / `3.12.2`, Flutter revision `ad70ec4617166f1c38e5d2bfd388af71fda14f06` | ARM64 AOT AAR for the mobile Studio (`FlutterStudioActivity`, default startup) |
| w64devkit + SWIG | `2.12.0` + `4.3.0` (SHA-256 pinned in `dependencies-lock.json`) | Host tools to build LuaJIT and Lua bindings (`obslua`) |
| .NET 8 SDK *(optional)* | 8.0+ | Required only when building with optional `-WithOmt` support |

All exact versions, revisions, and SHA-256 hashes are pinned in `source-lock.json` and `dependencies-lock.json`.

## Compiled and integrated dependencies (`dependencies-lock.json`)

| Dependency | Pinned version/revision | Role in the ARM64 Android port |
| --- | --- | --- |
| FFmpeg | `8.0.1` (`LGPL-3.0-or-later`, `--enable-mbedtls --enable-version3`, without `--enable-gpl`/`--enable-nonfree`) | Decoding, MP4/RTMP muxing, and audio resampling |
| x264 | Commit `0480cb05...` (`GPL-2.0-or-later`) | H.264 software encoder (`libobs-x264.so`) |
| jansson | `2.14` (`MIT`) | JSON persistence for the `libobs` core |
| SIMDe | `0.8.2` (`MIT`) | ARM64 NEON translation of SIMD intrinsics |
| Uthash | `2.3.0` (`BSD`) | Internal `libobs` hash tables and lists |
| Mbed TLS | `3.6.8` (`Apache-2.0`) | TLS/RTMPS for `obs-outputs` and FFmpeg |
| Haivision SRT | `1.5.4` (`MPL-2.0`) | SRT Caller/Listener source and output |
| librist | `v0.2.9`, commit `8fc343a3...` (`BSD-2-Clause`) | RIST source and output (`android-rist.cpp`) |
| LuaJIT | `2.1`, commit `b82d612f...` (`MIT`) | Lua engine (`libluajit-5.1.so`, `libobs-scripting.so`, `libobslua.so`) |
| curl | `8.11.1` (`curl`) | HTTP/HTTPS client and service updates |
| nlohmann/json | `3.11.3` (`MIT`) | JNI messaging and Android module configuration |
| Mozilla GeckoView ARM64 | `148.0.20260309125808` (`MPL-2.0`) | Shared Firefox engine for browser sources, HTML Source, Chat, and Docks |
| Qt 6 | `6.9.3` (`LGPLv3/GPLv3`) | Complete OBS frontend (`QtObsActivity`) and touch panels |
| Flutter / Dart Engine | `3.44.4` / `3.12.2` (`BSD-3-Clause`) | Default mobile interface (`FlutterStudioActivity`) |
| LibVLC Android *(optional)* | `3.7.8` | Additional media playback (`vlc-video`) |
| MediaPipe Tasks Vision | `0.10.35` (`Apache-2.0`, `Delegate.GPU` + CPU fallback) | AI segmentation (Background Removal / Bokeh) and VTuber face/hand tracking |
| `obs-advanced-masks` / `obs-stroke-glow-shadow` | `v1.6.1` (`GPL-2.0-or-later`) | GPU mask, edge, and shadow filters |
| `obs-composite-blur` / `obs-source-clone` / `obs-downstream-keyer` | `v1.6.1` / `0.2.3` / `0.4.5` (`GPL-2.0-or-later`) | GPU blur, source cloning, and DSK layers |
| `waveform` (+ FFTW 3.3.11) / `html-source` | Commits `0af3367d...` / `0e810117...` (`GPL-3.0-or-later` / `GPL-2.0-or-later`) | Audio spectrum visualizer and integrated HTML source |
| `advanced-scene-switcher` *(optional)* | `1.37.2` (`GPL-2.0-or-later`) | Scene automation (`-WithSceneSwitcher`) |
| OMT (`omtplugin`, `libomtnet`, `libvmx`) *(optional)* | Pinned in `dependencies-lock.json` (`MIT`) | Open Mean Transport source and output (`-WithOmt`) |

## Build and packaging flags (`scripts/build-apk.ps1`)

| Parameter / Gradle property | Default | Description |
| --- | --- | --- |
| `-BuildType Debug\|Release` | `Debug` | `Debug` builds `:app:assembleDebug` (with test probes); `Release` builds `:app:assembleRelease` with R8/ProGuard and signing via `KEYSTORE_PATH`/`KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD`. |
| `-WithOmt` (`-PwithOmt=true`) | `false` | Packages `libomtplugin.so`, `libvmx.so`, and their license notices. |
| `-WithSceneSwitcher` (`-PwithSceneSwitcher=true`) | `false` | Packages the 3 `advanced-scene-switcher` libraries (requires `build-scene-switcher.ps1`). |
| `-WithNdi` (`-PwithNdi=true`) | `false` | Packages proprietary `libndi.so` only in `Debug`; **blocked in `Release`**. |
| `-RegressionApp` (`-PegmRegressionApp=true`) | `false` | Uses `applicationId = org.obsandroid.port.egmtest` and enables isolated regression probes. |
| `-PgoMode OFF\|GENERATE\|USE` / `-PgoProfile` | `OFF` | LLVM PGO profiling synchronized between `build-libobs.ps1` and `build-apk.ps1`. |
| `-FlutterPath` / `$env:FLUTTER_ROOT` | Auto | Path to the pinned Flutter SDK (`3.44.4`). |
| `-Pqt6AndroidDir` / `$env:QT6_ANDROID_DIR` | `../../tools/qt6/6.9.3/android_arm64_v8a` | Configurable path to Qt 6 for Android ARM64. |

## Setting up the pinned Flutter SDK

Check out the revision declared in `dependencies-lock.json` and set `FLUTTER_ROOT`:

```powershell
git clone --branch 3.44.4 --depth 1 https://github.com/flutter/flutter.git tools/flutter
$env:FLUTTER_ROOT = (Resolve-Path tools/flutter).Path
& "$env:FLUTTER_ROOT/bin/flutter.bat" --version --machine
. ./scripts/common.ps1
Resolve-FlutterSdk $env:FLUTTER_ROOT
```

The preflight checks Flutter version `3.44.4`, revision `ad70ec4617166f1c38e5d2bfd388af71fda14f06`, and Dart `3.12.2`; any mismatch stops packaging before binaries are copied. The AAR `flutter_ui/build/host/outputs/repo/.../flutter_release-1.0.aar` is generated automatically when input hashes change.

## Environment variables and full build (PowerShell)

Set `ANDROID_SDK_ROOT` and `JAVA_HOME` to your local Android SDK and JDK 21 installations:

```powershell
$sdkRoot = $env:ANDROID_SDK_ROOT
& "$sdkRoot\cmdline-tools\latest\bin\sdkmanager.bat" '--licenses'
& "$sdkRoot\cmdline-tools\latest\bin\sdkmanager.bat" 'platform-tools' 'platforms;android-36' 'build-tools;36.0.0' 'ndk;29.0.14206865' 'cmake;3.22.1'

& .\scripts\fetch-source.ps1
& .\scripts\bootstrap-tools.ps1
& .\scripts\build-dependencies.ps1
& .\scripts\build-stream-dependencies.ps1
& .\scripts\build-frontend-dependencies.ps1
& .\scripts\build-srt.ps1
& .\scripts\build-rist.ps1
& .\scripts\build-vlc-dependencies.ps1
& .\scripts\prepare-source.ps1
& .\scripts\build-libobs.ps1 -Frontend
& .\scripts\build-apk.ps1
```

- Verified SHA-256 hash for `cmake-3.30.8-windows-x86_64.zip`: `ec0de3ecbc1e02ed0304d42dccdbf8f36b705af74f1783b07d612b4a02ae2808`.
- SHA-256 hashes for `w64devkit-x64-2.12.0.7z.exe` and `swigwin-4.3.0.zip` are verified in `dependencies-lock.json`.
- Verify patch and manifest integrity with: `python scripts/verify-patch-manifest.py`.
- Replay the historical Phase 1 diagnostic on `upstream/obs-studio` without patches: `& .\scripts\audit-phase1.ps1 -SdkRoot $env:ANDROID_SDK_ROOT`.
