# Repository Full Analysis

Date: 2026-12-25
Repository: `star-nebd21/obs-3-ui`  
Branch: `main`  
Analyzed commit: `bc92a7bfb1437b5956112e100d7c1ad81ecd9c3d`

## 1. Executive summary

This repository is primarily an Android ARM64 port and experiment for OBS Studio. It hosts a custom native `libobs` Android port under Flutter mobile Studio and the full Qt 6.9.3 frontend, providing two user interfaces. The Android target is ARM64 (`arm64-v8a`), with minimum API 29 and compile/target API 36. The graphics backend is EGL/OpenGL ES 3.2. The native implementation uses Java, C/C++, and Rust; the iOS camera/encoder probe is a small, separate experiment.

The repository’s main artifacts are:

| Artifact | Production and build path |
|---|---|
| `app-debug.apk` or `app-release.apk` | Android app; Flutter is the default launcher, with the full Qt frontend as an alternative |
| Flutter ARM64 AAR | `flutter_ui/build/host/outputs/repo/.../flutter_release-1.0.aar` |
| Native `libobs` libraries | Built in `out/libobs-arm64/` and bundled into the Gradle/JNI APK |
| iOS Xcode probe | `ios/build-probe.sh` produces `out/ios-probe/TCStudioIOSProbe.xcodeproj` |
| RTMP verification server | `scripts/rtmp-receiver/` Node.js package |

## 2. Repository folder map

| Path | Contents | Purpose | Build effect if missing or absent |
|---|---|---|---|
| `/` | Root README, lockfiles, Git metadata, licenses | Project overview, reproducibility pins and top-level license | If the root README is missing, the app build is unaffected; missing lockfiles prevent reproducibility/build auditing and scripts may fail |
| `.github/workflows/` | `ci.yml`, `android-ci.yml` | Host native/JVM/Flutter checks and Windows full Android build | If CI is absent, GitHub build verification is absent; local builds are generally unaffected |
| `android/` | Gradle project, Java host code, JNI/C++, native tests, assets, CMake, preflight, scene switcher CMake | APK app host and native Android integration | This is the primary Android build; if it is absent or incomplete, the APK build fails |
| `android/app/` | Manifest, Gradle module, Java, JNI/C++, resources, assets, ProGuard | current application module | APK cannot be packaged |
| `android/app/src/main/java/org/obsandroid/port/` | Activities, services, Camera2, UVC, MediaCodec, Gecko, VTuber, remote, audio, JNI bridge | Android platform adapters and UI host lifecycle | Build may compile; runtime launch/features fail or Gradle JNI classes missing |
| `android/app/src/main/cpp/` | JNI bridge and OBS Android native adapters | libobs, EGL, encoders, browser, SRT/RIST, VTuber, plugins | CMake build fails if core source absent or JNI target files missing |
| `android/app/src/main/assets/` | Browser HTML/JS, VTuber assets, Gecko assets, Bible TSV, models, licenses | Runtime resources staged into APK | APK may still build, but media, browser, and VTuber features lose assets |
| `android/app/src/debug/` | Debug Manifest, native regression probes | Debug-only probes and isolated test hooks | Main Debug APK build still possible; regression metadata/probes may not exist |
| `android/native-tests/` | C++ and JVM host regression tests | CI-safe tests independent of Android device | CI host test job fails if removed or uncompilable; APK build script may still proceed |
| `android/cmake/` | PGO, voice CMake integration | Rust/PGO/native tuning | Normal build may still work; PGO/voice build features affected |
| `android/preflight/` | Unsupported desktop GL/UUID/toolchain probes | Preflight source evidence | no primary build impact unless CI intentionally runs it |
| `android/scene-switcher/` | Advanced Scene Switcher Android demo/platform CMake sources | Optional Scene Switcher integration | WithSceneSwitcher only affected |
| `android/test-assets/` | Android test image and files | Debug/regression asset staging | Debug APK builds; regression image-based feature tests affected |
| `flutter_ui/` | Flutter/Dart module embedded in Android | Default mobile Studio UI | Flutter AAR build fails if Dart/Flutter SDK or files are missing; embedded app release fails |
| `flutter_ui/lib/` | Services, theme, widgets, vertical studio, plugins, browser/editor UI | Functional touch UI | Flutter analyze/build errors and missing features |
| `flutter_ui/test/` | Dart widget/unit tests | Flutter validation | `flutter test` fails or CI loses coverage |
| `flutter_ui/assets/` | Flutter image assets | OBS logo/visual resources | Asset registration missing; tests/build may fail if pubspec points to it |
| `ios/` | iOS C++/Objective-C++ Qt probe | Feasibility test for AVCapture/VideoToolbox | Android build unaffected; iOS probe cannot build |
| `patches/obs-studio/` | 51 patch files numbered `0001`–`0051` | port upstream OBS into Android EGL/native frontend | `prepare-source.ps1` cannot produces Android source; `build-libobs` fails |
| `patches/<plugin>/` | Android/plugin patches | plugin-specific Android support | Optional plugin builds fail or remain desktop-only |
| `scripts/` | PowerShell, Python, Bash build/test/verification scripts | Dependency/source/APK builds and device validation | Full build may fail immediately; local ad hoc Gradle/Flutter builds may still work |
| `scripts/rtmp-receiver/` | Node.js node-mean-server receiver and package lock | Local RTMP verification | RTMP test scripts cannot receive streams; app runtime unaffected |
| `docs/` | Architecture, dependencies, plans, verification, plugin and handoff reports | Technical documentation and historical evidence | Build unaffected; maintainability/auditability reduced |
| `docs/audits/` | Audit logs and JSON evidence | Reproducibility and device verification records | Build unaffected |
| `artifacts/` | Prebuilt/binary artifacts | Historical deliverable storage | Build normally unaffected; workflow may upload missing artifact only if explicitly depended upon |
| `experiments/` | Rust and C++ performance experiments | Offline/bench code for Rust, NEON, PGO concepts | Production build should remain unaffected unless scripts reference an experiment |
| `out/` | Generated source, dependencies, logs, builds and APKs | Working build outputs | Not present initially is normal; scripts create it; build cannot proceed if required step is skipped |
| `upstream/` | Checked out pinned OBS source | Official source base | `fetch-source` creates/checkouts it; absent before build is normal but full build cannot progress |
| `tools/` | Pinned CMake, Qt, Flutter, SWIG, W64 tools | Host/build toolchains | Full build fails due to missing SDK/tool if not bootstrapped |

## 3. Root files

| File | Why it exists | Missing effect |
|---|---|---|
| `README.md` | Primary build/run documentation | no build effect |
| `COPYING` | Project license text | Packaging/legal metadata impact; build may still succeed |
| `.gitignore` | Excludes generated `out/`, private binaries, tools, etc. | Build output tracking clutter; private proprietary binaries risk being accidentally committed |
| `.gitattributes` | Git line-ending attributes | Usually build unaffected; patch line formatting may drift |
| `source-lock.json` | Pins upstream OBS commit and submodules | `fetch-source.ps1` cannot verify exact source; reproducibility lost |
| `dependencies-lock.json` | Pins SDK versions, dependency commits, Flutter revision, Gecko, NDI and tool hashes | Dependency scripts and CI may fail or resolve wrong versions |
| `android/source-manifest.json` | Hashes Android-patched OBS files | Patch integrity check and Android source verification are unavailable/weakened |

## 4. GitHub Actions workflows

| Workflow | Trigger | Main actions | If file absent/step fails |
|---|---|---|---|
| `ci.yml` | Push to `main`/`master`, pull request | Validate lockfiles; verify ProGuard JNI coverage; run C++ host tests and JDK 21 JVM tests; run Flutter pub get/analyze/test | No hosted quick regression gate. Local builds may work, but lock/JNI/host-logic regressions are not caught in PRs |
| `android-ci.yml` | Every push, every pull request, manual dispatch | Verify patch manifest; set up Python 3, JDK 21, Android SDK/NDK, and CMake; install Qt and pinned Flutter; analyze Flutter; build dependencies/libobs; test thermal/preview/bitrate policy; package isolated `egmtest` Debug APK; upload logs/APK | No end-to-end Windows Android build CI. A missing `out/` directory or skipped native dependencies will fail packaging; logs and artifacts will be unavailable |

### Workflow behavior

| CI condition | Result |
|---|---|
| `dependencies-lock.json` malformed or source pin missing | `ci.yml` lock validation fails immediately |
| Host tool SHA-256 missing/incorrect | Lock validation fails; build cannot be considered reproducible |
| JNI `FindClass` or Java `register*Host` target missing from ProGuard rules | `ci.yml` verification fails |
| C++ host test executable fails | Workflow fails and PR should be blocked |
| JVM policy test fails | Workflow fails; native APK may still compile but policy behavior regressed |
| Flutter analyze/test fails | Flutter job or full Android workflow fails |
| Patch manifest/series drift | `android-ci.yml` patch-manifest job fails |
| Qt or Flutter pinned SDK install fails | `android-build` fails before native compilation |
| Native dependency/libobs build fails | APK packaging cannot proceed |
| Regression APK build succeeds | Workflow uploads logs and APK under `android-build-logs` |
| Artifact upload uses `if: always()` | Logs/APK are attempted even after earlier failure |

## 5. Build scripts

### Core source and tool bootstrap

| Script | Action | Required prerequisite | Missing/prerequisite failure effect |
|---|---|---|---|
| `fetch-source.ps1` | Pins/checkouts OBS upstream commit and submodules | Git, network only for first clone | `upstream/` absent or wrong; prepare/build cannot proceed |
| `bootstrap-tools.ps1` | Downloads and SHA-256 verifies CMake 3.30.8 | Internet, PowerShell | CMake missing/wrong hash; native build fails |
| `prepare-source.ps1` | Clones upstream into `out/src/obs-studio` and applies 51 patch series | `upstream/obs-studio`, clean source | libobs Android source missing or patch drift |
| `verify-patch-manifest.py` | Checks patch/file manifest and source tree drift | Python | Build scripts may continue locally, but reproducibility validation fails; CI fails |
| `common.ps1` | Resolves SDK, Java, Git Bash, Flutter, Git operations and recorded commands | JDK/SDK/tool paths | Any script importing it may fail path resolution |

### Native dependencies

| Script | Action | What it enables | If absent or fails |
|---|---|---|---|
| `build-dependencies.ps1` | Clones pinned sources, builds jansson; optionally FFmpeg/x264 | Core native dependencies | libobs configure/link fails |
| `build-stream-dependencies.ps1` | Builds MbedTLS and streaming crypto dependencies | RTMP/RTMPS/SRT TLS | Streaming or TLS output cannot link/run |
| `build-frontend-dependencies.ps1` | Builds nlohmann JSON and libcurl | Qt frontend HTTP/network functionality | frontend build may fail |
| `build-srt.ps1` | Builds SRT 1.5.4 | SRT output/source | SRT unavailable; CMake/libobs target may fail if required |
| `build-rist.ps1` | Builds librist 0.2.9 | RIST output/source | RIST unavailable |
| `build-vlc-dependencies.ps1` | Downloads verified LibVLC AAR/runtime | `vlc-video` | VLC editor feature absent; APK may omit it |
| `build-webrtc-dependencies.ps1` | Builds/downloads WebRTC dependencies | WebRTC output or guest features | WebRTC integration unavailable |
| `build-luajit.ps1` | Cross-compiles LuaJIT and prepares SWIG | Lua scripting/obslua/frontend-tools | Qt Lua scripting unavailable |
| `build-ffmpeg.sh` | Cross-compiles FFmpeg ARM64 | FFmpeg decoding/muxing/MP4/RTMP | libobs media/plugin build fails |
| `build-x264.sh` | Cross-compiles x264 ARM64 | Software H.264 encoder | `libobs-x264.so` absent; software H264 unavailable |

### libobs build profiles

`build-libobs.ps1` uses a staged CMake/Ninja build. The selected profile controls which targets are available.

| Mode/flag | CMake phase | Targets enabled | Missing/absent effect |
|---|---|---|---|
| `-CoreOnly` | Phase 2 | Core libobs and core test | no graphics, output, editor or Qt frontend |
| Default | Phase 3 | Core + OpenGL, image/transition and graphics test | no streaming output/editor modules |
| `-Streaming` | Phase 5 | Default + outputs, x264, WebRTC, media probe | No editor plugins/frontend, but the streaming core is available |
| `-Editor` | Phase 6 | Streaming + filters, FFmpeg, VLC, advanced plugins, waveform, HTML source | frontend not necessarily built |
| `-Frontend` | Phase 7 | Editor/streaming + Qt frontend API, libobs-studio, Lua, scripting, frontend tools | Full Qt/Android frontend build |

### `build-libobs.ps1` PGO modes

| PGO mode | Result | Missing profile/build effect |
|---|---|---|
| `OFF` | Normal RelWithDebInfo build | no PGO |
| `GENERATE` | Instrumented PGO build | `build-apk` must use same mode; profiling APK needed |
| `USE` | Optimized PGO build using `.profdata` | Profile and SHA-256 must match both libobs/JNI build; missing profile aborts |

### APK packaging and optional plugins

| Script/flag | Action | Absence or failure effect |
|---|---|---|
| `build-apk.ps1 -BuildType Debug` | Builds Flutter AAR and `:app:assembleDebug` | Main development APK |
| `build-apk.ps1 -BuildType Release` | Builds R8/ProGuard release APK | Release signature optional for unsigned release; proprietary exclusion default |
| `-RegressionApp` | Uses `org.obsandroid.port.egmtest` and debug probes | Cannot isolate main app testing |
| `-WithOmt` | Builds/packs OMT binaries and licenses | OMT unavailable; main APK still builds |
| `-WithSceneSwitcher` | Packs Advanced Scene Switcher binaries/assets | Scene automation unavailable |
| `-WithMobilePlugins` | Enables OMT, Scene Switcher and mobile voice | Voice/plugin features unavailable if dependencies omitted |
| `-WithNdi` | Bundles local proprietary `libndi.so` | NDI unavailable unless runtime/import path is used; release blocks proprietary bundling |
| `-ExcludeProprietary` | Excludes NDI and proprietary Live2D Cubism asset | App builds; proprietary VTuber/runtime features excluded |
| `-PgoMode` | Synchronizes PGO mode with libobs | Mismatch aborts APK build |

### Optional/mobile plugin scripts

| Script | Action | If missing/fails |
|---|---|---|
| `build-mobile-voice.ps1` | Builds local Whisper/voice plugin assets/libs | `-WithMobilePlugins` and voice plugin unavailable |
| `build-omt.ps1` | Builds OMT plugin and VMX | OMT unavailable |
| `build-scene-switcher.ps1` | Builds Advanced Scene Switcher ARM64 plugin | Scene Switcher unavailable |
| `prepare-advanced-masks.ps1` | Prepares Advanced Masks source | Filter may be absent |
| `prepare-composite-blur.ps1` | Prepares Composite Blur source | Blur filter unavailable |
| `prepare-downstream-keyer.ps1` | Prepares Downstream Keyer source | DSK unavailable |
| `prepare-source-clone.ps1` | Prepares source clone plugin | Source clone unavailable |
| `prepare-stroke-glow-shadow.ps1` | Prepares stroke/glow/shadow plugin | Related GPU filter unavailable |
| `prepare-visual-source-plugins.ps1` | Prepares visual plugin sources collectively | Visual plugin set may be incomplete |

### PGO and renderer scripts

| Script | Action | Impact if absent/fails |
|---|---|---|
| `build-pgo.ps1 -Stage Training` | Builds instrumented APK/`GENERATE` mode | no PGO profile generation |
| `build-pgo.ps1 -Stage Optimized` | Builds `USE` mode with `.profdata` | Optimized PGO APK unavailable |
| `build-pgo.ps1 -Stage Baseline` | Builds PGO-off APK | Baseline still normal build |
| `collect-pgo.py` | Collects/merges PGO profiling artifacts | Optimized PGO cannot proceed |
| `set-android-renderer.ps1` | Selects/display-setters for Android graphics renderer | Runtime renderer selection unavailable; app default may remain |
| `test-pgo-toolchain.py` | Checks PGO toolchain prerequisites | PGO build should stop as misconfigured |

### Verification and test scripts

| Script | Action | If absent/fails |
|---|---|---|
| `audit-phase1.ps1` | Reproduces upstream source blockers without patching | Historical audit unavailable; normal build unaffected |
| `test-core-device.ps1` | Runs core native device tests | Core Android behavior not validated |
| `test-egm-device.ps1` | Builds/installs isolated EGM regression app and runs device checks | Regression APK/device evidence unavailable |
| `test-capture-device.ps1` | Captures/validates camera capture | Camera test evidence unavailable |
| `test-graphics-device.ps1` | Tests graphics/GPU behavior | Graphics hardware evidence unavailable |
| `test-frame-style-device.ps1` | Tests frame/style plugins | Visual frame behavior unverified |
| `test-move-motion.ps1` | Tests move/motion transitions | Transition behavior unverified |
| `test-multichat-device.ps1` | Tests local/live multichat | Chat integration unverified |
| `test-session-gate-device.ps1` | Tests session lifecycle gate | Session switching/race behavior unverified |
| `test-source-performance.ps1` | Benchmarks source performance | Performance evidence unavailable |
| `test-stream-device.ps1` | Tests streaming device behavior | stream output unverified |
| `test-thermal-policy.ps1` | Compiles deterministic thermal/policy tests | CI policy behavior not checked |
| `test-visual-source-plugins-device.ps1` | Tests visual plugin source on device | plugin package unverified |
| `test-mobile-plugins.ps1` | Tests mobile plugins | mobile plugin integration unverified |
| `test-media-preview-device.py` | Tests media preview on device, with optional RTMP/RTSP | Media preview check unavailable |
| `test-performance-device.py` | Runs device performance tests | Performance evidence unavailable |
| `test-thermal-dual-output.py` | Dual horizontal/vertical thermal test | Thermal dual-output evidence unavailable |
| `test-storage-pip.py` | Storage/PIP tests | Storage/PIP behavior unverified |
| `test-mobile-telemetry.py` | Collects mobile telemetry | Telemetry unavailable |
| `test-browser-motion.py`, `check-browser-motion.py` | Browser/animation/motion checks | Browser motion evidence unavailable |
| `test-mobile-plugins`/`check-mobile-plugins.py` | mobile plugin validation | plugin state unverified |
| `test-websocket-v5.ps1` | Tests OBS WebSocket v5 behavior | Remote protocol unverified |
| `mobile_telemetry.py` | Collects runtime telemetry | Device metrics unavailable |
| `validate-performance-media.py` | Validates generated performance media | Media fixtures may fail |
| `verify-egm-recordings.py` | Verifies EGM recording output | Recording evidence unavailable |
| `verify-patch-manifest.py` | Patch and source integrity | Patch drift/CI failure |

## 6. Build formats and outputs

| Format | Build command | Primary output | When it works | If key prerequisite absent |
|---|---|---|---|---|
| Full Android Debug APK | PowerShell pipeline + `build-apk.ps1 -BuildType Debug` | `android/app/build/outputs/apk/debug/app-debug.apk` | SDK/NDK/Qt/Flutter/native deps complete | Build stops at missing source, native `.so`, Flutter AAR or Gradle/JDK |
| Android Release APK | `build-apk.ps1 -BuildType Release` | `android/app/build/outputs/apk/release/app-release.apk` | Signing vars optional; ProGuard/rules valid | Release is unsigned if keystore absent; proprietary assets default excluded |
| Regression APK | `build-apk.ps1 -RegressionApp -BuildType Debug -WithMobilePlugins` | Debug APK with package `org.obsandroid.port.egmtest` | Main package isolation and debug test assets exist | Main app remains unaffected, but regression APK fails |
| Flutter AAR | `flutter build aar --no-debug --no-profile --target-platform android-arm64` | `flutter_ui/build/host/outputs/repo/.../flutter_release-1.0.aar` | Flutter 3.44.4/Dart 3.12.2 and `pubspec.lock` valid | Embedded Flutter UI cannot package |
| Flutter analysis | `flutter analyze --no-pub` | Analyzer result | Dependencies/AAR setup and Dart SDK valid | CI/Android build fails in workflow |
| Flutter tests | `flutter test --no-pub` or `flutter test` | Test result | Flutter SDK and test assets valid | CI test failure |
| Native ARM64 libobs | `build-libobs.ps1 -Frontend` | `out/libobs-arm64/`, including `.so` modules | Pinned source/dependencies/NDK/CMake/Qt ready | CMake/Gradle APK cannot link native app |
| Core-only native | `build-libobs.ps1 -CoreOnly` | Core libobs only | Core dependencies | No graphics/output/editor features |
| Streaming native | `build-libobs.ps1 -Streaming` | Core + outputs/encoders | Streaming dependencies built | No editor/frontend |
| Editor native | `build-libobs.ps1 -Editor` | Core/streaming/editor plugins | Plugin sources and VLC ready | No Qt frontend |
| PGO training APK | `build-pgo.ps1 -Stage Training` | `out/artifacts/OBS-Android-PGO-Training.apk` | Instrumented native build and device run | no profile generation |
| PGO optimized APK | `build-pgo.ps1 -Stage Optimized -Profile <.profdata>` | `out/artifacts/OBS-Android-PGO-Optimized.apk` | Valid `.profdata` and matching build mode | Build abort, mismatch prevented |
| iOS Xcode probe | `export QT_IOS_ROOT=...; bash ios/build-probe.sh` | `out/ios-probe/TCStudioIOSProbe.xcodeproj` | macOS, Xcode, Qt iOS 6.9.3 | Android build unaffected; iOS probe fails |
| Node RTMP test server | `npm start`/node-mean-server from `scripts/rtmp-receiver` | Local port 1935/relay | `node_modules` and package lock installed | Media streaming verification unavailable |

## 7. Build dependency chain

Recommended full chain:

```text
fetch-source
  -> bootstrap-tools
  -> build-dependencies
  -> build-stream-dependencies
  -> build-frontend-dependencies
  -> build-srt
  -> build-rist
  -> build-vlc-dependencies
  -> prepare-source
  -> build-libobs -Frontend
  -> build Flutter AAR
  -> build-apk
```

Optional branches:

```text
build-libobs -Frontend
  -> build-mobile-voice + build-omt + build-scene-switcher
  -> build-apk -WithMobilePlugins

build-libobs -Frontend
  -> build-pgo -Stage Training
  -> collect-pgo/LLVM merge
  -> build-pgo -Stage Optimized
```

## 8. Build-critical vs optional files

| Critical for full Android build | Optional but feature-sensitive |
|---|---|
| `source-lock.json`, `dependencies-lock.json` | `-WithOmt` binaries |
| `android/app/build.gradle.kts`, `android/settings.gradle.kts` | `-WithSceneSwitcher` binaries |
| `android/app/src/main/cpp/CMakeLists.txt` | `libndi.so` proprietary runtime |
| `android/app/src/main/AndroidManifest.xml` | Live2D Cubism proprietary JS |
| `patches/obs-studio/*.patch` | iOS probe |
| `out/src/obs-studio` and `out/libobs-arm64` | PGO profile |
| `flutter_ui/pubspec.yaml`, `flutter_ui/lib/` | RTMP test package |
| Android SDK 36, NDK 29.0.14206865, JDK 21 | Extra device test scripts |
| Flutter 3.44.4/Dart 3.12.2 | Historical docs/audit logs |
| Qt 6.9.3 ARM64 and host Qt | Binary artifacts |

## 9. Final build-risk assessment

| Scenario | Is build possible? | Expected result |
|---|---|---|
| Delete `.github/workflows/` | Yes, locally | local build works; GitHub CI stops |
| Delete `docs/` | Yes | Build unaffected |
| Delete `experiments/` | Yes | Build unaffected unless custom script added to dependency |
| Delete `patches/obs-studio/` | No, for Android libobs | Patches cannot be prepared/applied; native build fails |
| Delete `android/app/src/main/cpp/` | no | JNI/CMake native target fails |
| Delete `android/app/src/main/java/` | no | Android app source/Gradle compile fails |
| Delete `flutter_ui/lib/` | Release APK may fail | No Dart UI sources; Flutter AAR/build and app embedding fail |
| Delete `flutter_ui/pubspec.lock/pubspec.yaml` | no for Flutter packaging | Pubspec missing or dependency resolution/version drift |
| Delete `out/` | Yes, after rerunning pipeline | Scripts rebuild generated outputs |
| Delete `tools/` | No, if pinned tools are absent | Bootstrap can restore CMake, but SDK/Qt/Flutter still require setup |
| Delete `scripts/build-apk.ps1` | Partial build may work | Standard APK assembly automation lost; manual Gradle/packaging possible |
| Delete `scripts/build-libobs.ps1` | No full native build | You lose the documented CMake target/profile orchestration |
| Delete `dependencies-lock.json` | No reproducible build | Dependency scripts cannot pin sources/tools, and CI fails |
| Delete `source-lock.json` | No reproducible upstream build | Exact OBS commit/submodules cannot be verified |
| Remove all optional plugin scripts | Main APK may still build | plugin features absent |
| Release build with proprietary assets omitted | Yes | Release is redistributable-safe subset; NDI/Live2D exclusions apply |
| iOS-only files removed | Android unaffected | iOS probe unavailable |
