# Android adaptation plan by phases

This document preserves the initial plan and its phase-specific criteria. Implementation status and later evidence are recorded in `VERIFICACION-FASE*.md`; for current resource and stability settings, see [performance and lifecycle](VERIFICACION-RENDIMIENTO-2026-11-25.md). Descriptions of the initial phases do not represent the port's current status.

## Phase 1 — completed

Result: official checkout fixed and intact, architecture described, 44 plugins classified, tools inventoried, and a reproducible diagnostic.

Created files: `source-lock.json`, `scripts/{common,fetch-source,bootstrap-tools,audit-phase1}.ps1`, `android/preflight/`, documentation in this folder, `README.md`, `.gitignore`, and `COPYING`. No original OBS file was modified.

Completion criterion: audit PASS, evidence for each blocker, registered commands, verified ARM64 tools, and no claim that an APK/libobs build is functional. Logs from expected failures are part of the diagnostic; they are neither hidden nor changed into success messages.

## Phase 2 — real ARM64 libobs build

The minimum output will be a shared library with the original public APIs, scenes, mixing, and utilities; **without a simulated video reset or renderer**. A build is not a run. A JNI start/shutdown harness may be added for diagnostics, without a production interface; a visible scene begins in phase 3.

Concrete order:

1. Pin the real FFmpeg 8.x, jansson, SIMDe, and uthash releases/commits/hashes and prepare their build scripts. Choose the FFmpeg shell and matching toolchain before installation. Preserve all logs and options. Do not use desktop OBS dependency binaries.
2. Prepare a derived working tree from the pinned checkout, keeping `upstream/` clean. Apply the patch series in `patches/obs-studio/` with commit checks and `git apply --check`; do not substitute a reduced source list for the original target.
3. Add an explicit Android selection to the original CMake, compiling the `libobs` target and original dependencies with C17/C++17. Keep the root source in the OBS tree: several CMake files use `CMAKE_SOURCE_DIR` for `deps/`, so a simple `add_subdirectory` from another project breaks those paths unless adapted.
4. Reuse POSIX with localized changes. Implement sandbox paths, safe UUIDs, loader, hotkeys, and monitoring that is temporarily unavailable with honest states. Do not return success for functions that do not exist.
5. Link with `--no-undefined`; inspect architecture, symbols, SONAME, NEEDED, and 16 KB alignment for every dependency. Consolidate to one `libc++_shared.so` from the NDK if necessary. Preserve the public OBS symbols.
6. Test loading/startup/shutdown on Android or an ARM64 emulator when a harness exists. Keep build results separate from execution results. Create a scene only after confirming whether that route requires initialized graphics state; do not force the API merely to simulate a functional scene.

### Exact files planned for modification

Paths are relative to the derived OBS tree. **Still unmodified.**

| File | Planned modification |
| --- | --- |
| `CMakeLists.txt` | Android branch; do not invoke `cmake/windows/architecture.cmake` for Android; add an explicit core-only option that does not add desktop backend, frontend, scripting, or test-input. Preserve desktop behavior. |
| `cmake/common/osconfig.cmake` | Select the Android target before host branches. Ensure Android is known before `bootstrap`; the configuration script passes `-DCMAKE_SYSTEM_NAME=Android` with the official toolchain. |
| `cmake/android/compilerconfig.cmake` — new | Include common C17/C++17, PIC, and suitable Clang options without MSVC flags. |
| `cmake/android/defaults.cmake` — new | Installation/staging prefixes, assets, and Android paths; no CPack, XDG, or desktop packages. |
| `cmake/android/helpers.cmake` — new | Adapt target properties/export and packaging; preserve names and metadata compatible with the Android loader. |
| `libobs/CMakeLists.txt` | Add the `OS_ANDROID` branch, Android loader, and source selection; preserve original engine and FFmpeg lists. Avoid APK-incompatible versioned SONAME names. |
| `libobs/cmake/os-android.cmake` — new | Bionic pthreads, dl/m/log/android, compatible POSIX utilities, and Android adapters; no X11/Wayland/LibUUID. |
| `libobs/obs-android.c` — new | Platform information, resource location, and platform hotkeys initially declared unavailable. Log that limitation explicitly in the core-only build. |
| `libobs/obs-core-modules-loader-android.c` — new | Resolve modules and data inside package paths supplied by the application; initially use an empty plugin list, not simulated loading. |
| `libobs/util/platform-nix.c` | Add minimal Android guards for UUID, paths, and desktop functions; extract only required operations into Android files if that reduces patch size. Do not duplicate the full POSIX layer. |
| `libobs/util/platform-android.c` and header — new | Private library/JNI paths, UUID v4 with safe entropy, and Android-exclusive functions. |
| `libobs/util/threading-posix.c`, `libobs/util/pipe-posix.c` | Reuse and patch only if real builds reveal incompatibilities. Do not claim that all symbols fail. Do not depend on `/bin/sh` for normal operations. |
| `libobs/cmake/obs-core-modules.cmake` and related metadata | Preserve the original target and module manifest; generate a minimal list without attaching desktop plugins. |

For the first build, the original `audio-monitoring/null/null-audio-monitoring.c` may be selected: it explicitly reports unavailable audio. AAudio will be integrated later. This does not disable the mixer. Disabling global hotkeys is a documented platform limitation; touch controls remain possible.

### Target configuration expected from the phase 2 script

This is the planned contract, **not a command run or feature that works in the current checkout**. It requires the patches, dependencies, and `out/src/obs-studio` tree created in that phase. `OBS_ANDROID_CORE_ONLY` is a proposed new option, not an upstream option.

```powershell
$sdkRoot = $env:ANDROID_SDK_ROOT
$nativePrefix = "$PWD/out/deps/arm64-v8a"
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe `
  -S .\out\src\obs-studio -B .\out\libobs-arm64 -G Ninja `
  "-DCMAKE_MAKE_PROGRAM=$sdkRoot/cmake/3.22.1/bin/ninja.exe" `
  "-DCMAKE_TOOLCHAIN_FILE=$sdkRoot/ndk/29.0.14206865/build/cmake/android.toolchain.cmake" `
  '-DCMAKE_SYSTEM_NAME=Android' '-DANDROID_ABI=arm64-v8a' `
  '-DANDROID_PLATFORM=android-29' '-DANDROID_STL=c++_shared' `
  "-DCMAKE_PREFIX_PATH=$nativePrefix" "-DCMAKE_FIND_ROOT_PATH=$nativePrefix" `
  '-DCMAKE_FIND_ROOT_PATH_MODE_PACKAGE=ONLY' `
  '-DCMAKE_FIND_ROOT_PATH_MODE_LIBRARY=ONLY' '-DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=ONLY' `
  '-DCMAKE_FIND_ROOT_PATH_MODE_PROGRAM=NEVER' '-DCMAKE_POSITION_INDEPENDENT_CODE=ON' `
  '-DCMAKE_BUILD_TYPE=RelWithDebInfo' '-DOBS_ANDROID_CORE_ONLY=ON' `
  '-DENABLE_FRONTEND=OFF' '-DENABLE_SCRIPTING=OFF' '-DENABLE_CORE_MODULES=OFF' `
  '-DOBS_VERSION_OVERRIDE=0.0.1-android-dev' '-DOBS_BUILD_NUMBER=1'
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe --build .\out\libobs-arm64 --target libobs --verbose
```

The script must block host packages and isolate `PKG_CONFIG_LIBDIR`/the FFmpeg sysroot, not merely add a prefix. The `0.0.1-android-dev` version must be identified as an experimental derivation with the original commit, not used as an official OBS label. New compiler/linker failures determine the next patches; they must not be hidden with stub symbols.

Completion criterion for phase 2: reproducible build of original ARM64 libobs and dependencies, complete symbols, and preserved logs. Document loading/startup on a device separately. Do not advance to the renderer with missing symbols or without verifying the native binary.

## Phase 3 — EGL/GLES and visible scene

Adapt `libobs-opengl/CMakeLists.txt`, `gl-subsystem.{c,h}`, `gl-shaderparser.c`, `gl-stagesurf.c`, `gl-texture2d.c`, and `gl-helpers.c`; add `gl-android-egl.c`. Preserve the original effects and compositor.

- EGL context is 3.x, with a persistent pbuffer/context for survival across Activity changes. `ANativeWindow` surfaces are used for Preview/Program, with references and destruction on the correct thread.
- GLSL is 300/310 with precision qualifiers and capacity-based equivalents, without blindly replacing the `#version` string.
- Readback uses FBO and `glReadPixels`, PBO/fences, and `glMapBufferRange` where appropriate; never `glGetTexImage`.
- Validate BGRA, sRGB, blending, clamp-to-border, and HDR formats by capability; use correct alternatives or declare an unsupported effect.
- A real scene with color and image, two transformed sources, cropping/fading, and Preview/Program comparison. Enable only the original modules needed for this test, even if the complete catalog arrives in phase 6.

Completion: a libobs-composed image on a real screen, captures/comparison results, resize, rotation, and Surface recreation without a persistent black screen. Vulkan is postponed until this point.

## Phase 4 — capture and audio

Add separate Android OBS modules: front/rear Camera2 with queried capabilities, AudioRecord for microphone/playback capture, and MediaProjection for the screen. Configure resolution/FPS/focus/exposure/zoom only if the device exposes them. CameraX may be used as a lifecycle layer without replacing the OBS source contract.

Video: evaluate original asynchronous OBS first frames and integrate an external OES texture and backend synchronization if it measurably reduces copies. Audio: feed `obs_source_output_audio` with a monotonic timestamp and declared format; preserve mixer volume/mute/metering and test resampling. Monitor AAudio/Oboe later with buffers and disconnection handling.

The [MediaProjection documentation](https://developer.android.com/media/grow/media-projection) requires session consent and specific rules for its token/service. Internal audio depends on permission, Android version, and the emitting application's policy. Do not capture protected content by bypassing those restrictions.

Completion: sources mixed in the same scene, measured synchronization, permission loss/revocation, camera changes, and capture shutdown without leaks. Measure microphone, internal audio, and monitoring separately.

## Phase 5 — MediaCodec and RTMP/RTMPS

Create an OBS MediaCodec encoder for H.264/AAC; HEVC is conditional on device and target capabilities. Integrate the encoder EGL surface with the OBS frame-delivery model. Convert codec configuration and packets to the headers/extradata expected by OBS outputs, with correct PTS/DTS and keyframes. Avoid CPU readback as the final route if the GPU can write directly to the encoder Surface.

Reuse `obs-outputs` and the custom service for endpoint, key, bitrate, keyframe interval, resolution, and FPS validation. Check hardware support and CBR/VBR modes; do not interpret codec availability as guaranteed acceleration. Add reconnection and packet-queue limits; keep keys out of logs.

The foreground service uses the applicable types and permissions for camera/microphone/screen and starts through an allowed flow. Android imposes different requirements by type: [official documentation](https://developer.android.com/develop/background-work/services/fgs/service-types). Declaring types does not guarantee unlimited execution of every stream.

Completion: receive a real stream on test RTMP and RTMPS servers, inspect resolution/FPS/codecs/keyframes, synchronization, and reconnection after network loss. Hardware is confirmed through capabilities/runtime; TCP connectivity must not be confused with valid streaming.

## Phase 6 — expand original features

Persistent scenes, sources, transforms/cropping, audio/GPU filters, images/text/media, and the transition catalog. Reuse OBS saved/load data where available and map properties to Android controls. Validate effects one at a time. Do not promise functional stingers without media decoding and synchronization.

Completion: restoration of a real collection, retained settings, filters without distortion, and transitions verified in Program and encoded output.

## Phase 7 — production touch UI

Use Kotlin/Compose with surface views and typed JNI: scenes, sources, mixer, Preview/Program, Studio mode, transitions, settings, and transmission/recording controls available according to state. The engine and resources belong to the service; the UI subscribes to signals/statistics.

Calculate gestures in canvas coordinates and apply them to `obs_sceneitem_set_pos`, scale, crop, and order through the OBS API. Serialize commands and manage references so destroyed sources are never used. Avoid blocking work on the UI thread and per-frame JNI callbacks.

Completion: gesture editing verified on phone/tablet, with rotation and return from the background preserving the session and real engine control.

## Phase 8 — recording, SRT, and stability

Support MP4 and other compatible containers without depending on an unpackaged desktop helper; evaluate the original OBS mux before creating an additional adapter. Use libsrt and the selected SRT path for simultaneous streaming/recording that share an encoder when the contract permits.

Persist files using paths/file descriptors and publish through MediaStore/SAF according to destination. Track memory, dropped frames, queues, GPU/CPU load, battery, and thermal state; gradually adapt bitrate/FPS/resolution within capability limits. Test long runs, network loss, Bluetooth/USB, and different manufacturers.

Completion: reproducible and recoverable files after interruption, real SRT reception, simultaneous operation, and measured thermal profiles. Do not claim optimization solely from selecting a hardware codec.

## Phase 9 — APK and delivery validation

Pin Gradle/AGP/SDK to compatible versions, ARM64, and minimum manifest and permissions per feature; include assets, shared libraries, and notices. Check ELF and ZIP alignment for [16 KB pages](https://developer.android.com/guide/practices/page-sizes), sign it, and log artifact hashes.

Separate evidence: build, installation/startup, visual interaction, camera/audio/screen, real transmission, recording, duration/temperature, and recovery. Test more than one manufacturer and relevant Android version. Deliver a verifiable APK with corresponding source, patches, scripts, and licenses; preserve observed failures and limitations.

An installable diagnostic APK in an early phase does not replace this final functional validation.
