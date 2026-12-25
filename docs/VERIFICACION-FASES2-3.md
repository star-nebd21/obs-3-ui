# OBS Android: Phases 2 and 3, 2026-11-23

Official source: commit `0c790bd0151fb9f574867e025ecf57e6eedc58e2`. The `upstream/obs-studio` checkout remains unchanged; patches are applied in `out/src/obs-studio`.

## Phase 2: native build and execution approved

The **complete original libobs** target was built, including scenes, sources, mixing, encoder/output/service, and the original utilities. This is not an alternative library with stub functionality. It compiles C17/C++17 for Bionic/ARM64/API 29 using NDK r29, CMake 3.30.8, and `--no-undefined` linking.

Dependencies were built from the commits in `dependencies-lock.json`: FFmpeg 8.0.1, jansson 2.14, SIMDe 0.8.2 headers, and Uthash 2.3.0. Libcaption remains OBS-included code; zlib comes from the NDK. FFmpeg and jansson are statically linked into libobs; their source, licenses, and options must accompany distribution. No nonfree or optional GPL components of FFmpeg were enabled. Avfilter/avdevice are not needed for this minimum core and remain pending full media integration.

On the Samsung SM-S931B connected over ADB Wi-Fi, `obs-android-core-test` was run: three startup/shutdown cycles, real nested scenes, UUID v4 lookup, volume/mute, JSON, and startup of the 48 kHz stereo audio engine. This does not constitute microphone capture or acoustic mixing measurements. The core test without graphics logs debug messages when releasing resources without a context; it does not claim to render.

The JNI diagnostic APK was also built, installed, and launched. Its first package omitted `libobs.so`; the resulting `UnsatisfiedLinkError` led to explicitly adding the libraries to `jniLibs`. The corrected version loaded the engine, created a scene, and shut down successfully within the application process.

Evidence: `out/phase2/report.json`, `out/phase2/logs/`, and the diagnostic APK preserved at `artifacts/phase2/obs-android-core-arm64-debug.apk`. The Phase 2 hash applies to that build; the libraries changed when Phase 3 was added.

## Phase 3: composition, PNG, transitions, and surfaces verified

The backend adapts the original `libobs-opengl` files, preserving the compositor, effect parser, and modules. It adds EGL/ANativeWindow, actual GLES function loading, and GLSL translation. The initial implementation requires **GLES 3.2**, sRGB decode/write-control extensions, and EGL sRGB surfaces; it is not presented as supporting all GLES 3.0 phones.

results native observados en Adreno 830:

```text
PIXELS red=255,0,0 blue=0,0,255 image=240,243,248
IMAGE_COMPOSITE_PASS PNG=decoded sRGB=verified
FADE_PASS original_obs_transition=500ms
CUT_PASS original_obs_transition_set=verified
GRAPHICS_TEST_PASS real_obs_scene=2_sources EGL=android GLES=3.2 pixels=verified
```

The final message mentions two color sources; the expanded test also adds a PNG source and a destination scene for cropping/fade. The check measures composition samples and sRGB channels, not every pixel or filter.

The APK displays two real Program/Preview surfaces. The PNG decoded by `image-source` was observed, dragged in Preview using ADB input, and its scene was sent to Program using the original fade. Screenshots were captured before and after. The Activity was rotated to landscape and portrait and restarted; both surfaces restored the scene and edited position. Pinch support is implemented but was not verified here with a physical two-finger gesture.

Screenshots: `out/phase3/studio-landscape.png`, `studio-after-fade.png`, and `studio-resumed.png`. GPU and lifecycle logs are in `out/phase3/logs/`.

## Actual errors fixed

- FFmpeg detection used the host OS and searched for DLLs; it was changed to select by Android target.
- The FFmpeg build under Git Bash/Windows required 8.3 paths without spaces and conversion of generated makefile paths. `echo` truncated long lists before they could be written to a response file, so GNU make's `file` function is used. Installation uses `V=1` to avoid the same shell limit when copying many headers. The FFmpeg checkout is not modified.
- Linking static NEON routines against interposable symbols failed with AArch64 relocations. `--exclude-libs,ALL` keeps symbols from static files internal; public libobs symbols retain their visibility.
- GLSL rejected implicit vector conversions, integer LOD/bias values, and two divisions by integer literals. Explicit conversions were added while preserving the original effects.
- `sampler2DRect` does not exist in GLES, so the desktop-only rectangular-texture effect is not loaded. Android images and surfaces use 2D textures; OES capture support is a later extension.
- GLES does not support the desktop BGRA/sRGB combination. Textures store correctly tagged RGBA; CPU BGRA uploads and reads explicitly swap channels. Composition remains on the GPU. This initial CPU-readback path needs optimization when surface encoding is integrated.
- The original loader adds an extension to an extensionless path; the initial adapter passed `.so` twice. The Android loader now provides exact paths to the original callback and preserves the module's logical name without the `lib` prefix.

Earlier logs are retained with the `.previous-*` suffix; expected failures are not reclassified as successful runs.

## Run

```powershell
& .\scripts\fetch-source.ps1 -VerifyOnly
& .\scripts\bootstrap-tools.ps1
& .\scripts\build-dependencies.ps1
& .\scripts\prepare-source.ps1
& .\scripts\build-libobs.ps1 -CoreOnly
& .\scripts\test-core-device.ps1 -Serial '<serial ADB autorizado>'
& .\scripts\build-libobs.ps1
& .\scripts\test-graphics-device.ps1 -Serial '<serial ADB autorizado>'
& .\scripts\build-apk.ps1
```

`build-libobs.ps1 -CoreOnly` builds the minimum target; without that switch, it also builds the renderer and Phase 3 modules. The current APK requires these newer components. The APK build uses installed Gradle 8.13 or the version specified with `-GradlePath`, Android Studio JDK 21, and AGP 8.13.2. An automatic Gradle bootstrap for a new machine is still missing.

## Remaining status

These checks do not cover Camera2 capture, microphone/internal audio, MediaProjection, MediaCodec encoding, RTMP/RTMPS/SRT, recording, persistence of edited collections between processes, runtime/battery life, or multiple manufacturers. Phases 4–9 require independent verification. This stage's APK is a functional but still experimental port of the engine and compositor.
