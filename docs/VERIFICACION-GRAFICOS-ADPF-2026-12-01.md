# Graphics driver isolation and adaptive performance

Date: December 1, 2026. Local changes after the [audit remediation](audits/2026-12-01/remediation.md), on HEAD `4569f4c`; not committed or published.

## What was added

The **Change graphics driver** button in Flutter Settings → Video and Qt's graphics configuration now opens **Graphics and Performance**. It provides the existing GLES/ANGLE selector, **Check Compatibility**, and **Adaptive Performance (ADPF)**.

Diagnostics run in a small library in the private `:graphicsprobe` process; they do not load libobs or initialize the Qt engine. Checks cover GLES 3.2, AHardwareBuffer RGBA import/readback, GL-fence synchronization, and H.264 encoding with MediaCodec Surface at 320×240. System renderer and Vulkan information is included. The process does not open cameras, microphones, user files, or streaming connections. The report can be copied; the three latest results are retained in private preferences.

The process exits after each test. The requested driver is tested in a new process before the main session restarts, in both Flutter and Qt. If the test fails or loads a different backend than requested, the previous selection is restored and an error is shown. Diagnostics cannot start while libobs has active video outputs. The request has a 12-second timeout and bounded cleanup.

ADPF is **disabled by default** and requires Android 13 or later and manufacturer support. When enabled, the graphics thread reports its work duration and target composition interval to Android, while respecting the preview limit when no output is active. The session belongs to that thread and closes when the option is disabled, the device enters idle without graphics work, thermal level 2 is reached, or the thread exits. It can reopen after cooling. CPU affinity, resolution, bitrate, and FPS are unchanged. Functions are resolved dynamically to preserve binary compatibility with Android 10. Status is included in the OBS health report.

Camera, screen capture, browser, VTuber, and MediaCodec video paths share EGL/GLES synchronization using native fences. When a fence can be acquired, Android images remain in a bounded queue and a worker releases them after GPU completion; if fence creation fails or the queue is full, the path waits with `glFinish` and releases synchronously. The MediaCodec decoder uses `AImage_deleteAsync` with the fence. The Java path limits retained images to 16 and does not wait for them on the capture thread. This avoids immediate CPU waits after submitting GPU work without allowing the image queue to grow unbounded.

## Observed test

Samsung SM-S931B, Android 17, Adreno 830. Only the separate `org.obsandroid.port.egmtest` package was installed; the main app was not updated and its data was not cleared.

| Check | Result |
| --- | --- |
| Native GLES | PASS; Adreno 830 renderer; native diagnostic 91 ms |
| ANGLE/Vulkan | PASS; Vulkan 1.3.284; native diagnostic 121 ms |
| AHardwareBuffer RGBA and GL fence | PASS on both drivers; pixel read `[51,102,153,255]` |
| H.264 Surface | PASS with ambos; `c2.qti.avc.encoder`, 3 packages of image and EOS |
| New diagnostics process | PASS; PID differs from engine and previous diagnostic |
| Abrupt termination of test process | PASS; error detected and test engine continued |
| Renderer differs from requested | PASS; rejected ANGLE when native GLES was requested |
| Diagnostics during recording | PASS; rejected before opening the auxiliary process |
| ADPF session | PASS; API available, session enabled, 5 initial reports, error 0, target 33.333.333 ns |
| ADPF thermal suspension/resume | PASS with thermal level injected by the test |
| Disable ADPF | PASS; session closed |
| Engine and Java security regression | PASS; profiles, collections, reopen, shutdown/export barriers, VTS, and browser permissions |
| MP4 after shutdown | PASS; two distinct files, video and two AAC tracks per file, decoded blue pixel `[0,0,254]` |
| Camera and GPU fences | PASS; two real start/stop cycles, 120 fenced frames and no pending images at stop |
| MediaCodec decoder and release fence | PASS; 36 images transferred with fences. Preview blue-pixel count remained zero, so the composed preview image remains unverified by this test |
| GLES image-release comparison | PASS; 24 synthetic RGBA buffers. Native GLES: async release call 0,028 ms vs. 0,115 ms synchronous; ANGLE: 0,054 ms vs. 0,174 ms in this run |
| Synthetic GPU composition/readback | PASS; AHardwareBuffer import, sRGB color, alpha, fence/timing, and H.264 Surface on GLES and ANGLE |
| ARM64 build, Java/JNI, and APK with OMT/Scene Switcher | PASS |
| `flutter analyze --no-pub` | PASS, no issues |
| Source manifest | PASS, 24 patches and 120 inputs; new patch `0024-android-adaptive-performance.patch` |
| `git diff --check` | PASS |

The auxiliary library does not depend on libobs. The libobs binary exports the internal ADPF control/status API and does not directly import `APerformanceHint_*` symbols.

Evidence retained in `out/graphics-adpf-2026-12-01/`: `device-regression.json`, `ffprobe-recordings.json`, and build, analysis, and symbol-verification logs. Original tests and the MP4 are also in `out/egm-remediation-2026-11-30/`.

To repeat the driver comparison, build the isolated APK with `scripts/build-apk.ps1 -WithOmt -WithSceneSwitcher -RegressionApp`, copy it to `out/egm-remediation-2026-11-30/egm-regression.apk`, install it, and temporarily grant `android.permission.WRITE_SECURE_SETTINGS` **to the test package** through ADB. Run `scripts/test-egm-device.ps1 -Serial <serial> -SkipBuild` and revoke the temporary permission afterward. The test restores the package's prior selection when it finishes. Without that permission, it checks the current driver and process separation but does not compare both backends. The script deletes only the test package's data.

## What could be reused from the Need for Speed port

Reviewed [nfsmwpc-recompiled v0.1.17](https://github.com/codepdbh/nfsmwpc-recompiled/releases/tag/v0.1.17), commit `09a0e9d5ce376d6eec45df12d2237bf3232d0edc`. The ideas of probing the GPU in another process and reporting work to the scheduler through ADPF were used as references. The OBS implementation is original, under the project's license, and uses the official API. No game code, binaries, assets, or data were incorporated, and no dependencies from that port were added.

Loading external Vulkan drivers through adrenotools does not directly connect to the ANGLE selected by Android for OBS. The [ANGLE loader](https://chromium.googlesource.com/angle/angle/+/main/src/common/vulkan/libvulkan_loader.cpp) normally searches for the system Vulkan driver; `ANGLE_USE_CUSTOM_LIBVULKAN` changes that decision at build time. The [EGL_ANGLE_platform_angle_vulkan](https://chromium.googlesource.com/angle/angle/+/main/extensions/EGL_ANGLE_platform_angle_vulkan.txt) extension also provides no input for injecting the game's loader. **Turnip/PanVK integration is not implemented**: it requires distributing and integrating a custom ANGLE, resolving Vulkan loading/dispatch, and repeating EGL, AHardwareBuffer, and MediaCodec tests with that combination. Copying a driver ZIP does not provide that integration.

ADPF references: [Native APerformanceHint API](https://developer.android.com/ndk/reference/group/a-performance-hint), [Android Performance Hint API](https://source.android.com/docs/core/perf/performance-hint-api).

## Limitations and APK

These tests do not measure battery savings, temperature, or sustained FPS. Thermal suspension was tested using an injected control level without physically heating the phone. The release microbenchmark uses small synthetic buffers; its timings show only the cost of those calls in this run and do not demonstrate an FPS increase or lower streaming thermals. Diagnostics do not certify YUV cameras, USB, HEVC, simultaneous outputs, public streaming, long sessions, or other manufacturers. The decoder test confirmed fenced transfers but did not verify the preview image. No clean build or new visual check of the entire Qt interface was performed. ADPF performance gains and GPU synchronization under real workloads require sustained measurement.

The debug APK was prepared and installed via ADB in the main package, with OMT, Advanced Scene Switcher, and GPU release fences: `out/artifacts/OBS-Android-gpu-async-2026-12-01.apk`.

SHA-256: `43e83f83a7e6167c33134f24585838a9fa9ed9e1eec0330f252406879acdcbb9`.

The APK contains `libobs-graphics-probe.so` and declares the auxiliary service non-exported in its own process. The pre-audit APK is retained. Nothing was published to GitHub.
