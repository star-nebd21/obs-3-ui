# Capture and preview savings — 2026-11-24

## Applied changes

The settings reduce auxiliary CPU, GPU, and memory work. They do not move video composition to a software canvas or change the configured FPS, resolution, or encoder for streaming/recording.

### Browser

- `PixelCopy` requests are triggered by new surface-frame notifications, respecting the source's FPS cap and thermal limit. A static page does not keep a periodic capture timer running.
- `BrowserFrameGate` retains a pending request when a new image arrives during an active copy. Only a request that was actually copied is marked delivered; failed copies are retried with backoff.
- Each source can have at most one pending copy. Notifications are coalesced to avoid accumulating tasks on the main thread.
- Hiding a source stops its copies and hides the private window, even if the legacy `shutdown` option is disabled. A delivery that already started may finish.
- The option is labeled **Pause the page when not visible**: when unchecked, the session is retained; when checked, WebView is also paused. Chromium decoding/network activity is not guaranteed to stop while preserving the session.
- Showing a source or opening Interact requests a new frame. Interact uses dialog draw notifications; closing it returns to the private surface.

### Preview displays and thermal state

The limit is applied in `render_display` before drawing and presenting each auxiliary display. OBS previews do not apply a second limit that could inadvertently reduce frequency because of jitter. Dimension/color changes force an immediate refresh.

| Android state | Preview display maximum | Browser capture maximum |
|---|---:|---:|
| Normal (0) | 15 FPS | 60 FPS |
| Light (1) | 15 FPS | 30 FPS |
| Moderate (2) | 12 FPS | 24 FPS |
| Severe (3) | 10 FPS | 15 FPS |
| Critical or higher (4–6) | 5 FPS | 10 FPS |

The browser always respects a requested FPS below the thermal maximum. The cap decreases as the thermal state rises; recovery waits 20 seconds without another state change to avoid oscillation. The source FPS setting is not overwritten.

The controller listens to `PowerManager` through the application context. The health interface reports the effective limits and its tooltip explains that the displayed temperature is the battery temperature. Transitions and graphics retain their content and settings.

## build e installation

```powershell
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe --build out/libobs-arm64 --target libobs obs-studio --parallel 6
& .\scripts\build-apk.ps1
& .\scripts\test-thermal-policy.ps1
```

- Engine, frontend, JNI, and Java compiled; APK generated successfully.
- Installed through ADB with `install -r` and launched on Samsung SM-S931B, Android API 37, preserving data.
- APK: `artifacts/thermal/obs-android-thermal-arm64-debug.apk` (114.525.681 bytes).
- SHA256: `82DE8AC2DF8187EC19506319D42768D513F7ACB1F2E6B963F88604945F117D19`.
- ZIP integrity and debug v2 signature verified. All 29 ARM64 libraries retain minimum 16 KB alignment; thermal classes and the limit API are packaged.

## Local tests

- `THERMAL_POLICY_PASS`: limits for states 0–6, respect for requested FPS, clamping, and static-image behavior.
- Concurrent notifications: 20,000 notifications from two threads without losing request versions.
- Regression for a new image arriving during `PixelCopy`: the earlier delivery preserves the new pending image.
- `PREVIEW_PACING_PASS`: simulated engine at 30/60 Hz, previews at 5/10/12/15 Hz, jitter, dimension changes, and recovery after pauses without bursts of stale frames.
- The tests compile the production policy/gate code and pacing helper.

## Device test with a fixed scene

With the user's assistance, **Camera + Bible** ran for 31,9 seconds across seven samples:

- Engine: 30 FPS reported in every sample; no recording or streaming was active.
- Thermal state: moderate (2). The controller capped previews at 12 FPS and browser capture at 24 FPS.
- VDO.Ninja: video active at 1334×768, `readyState=4`, with no video-element error. Decoded frames advanced from 232 to 396; reception continued throughout the test.
- GPU-copy counters advanced at roughly the rate of received content, below the source's configured 30 FPS.
- GPU: driver readings between 17 and 19%. App CPU meter: 22,4% average. These readings do not attribute all device usage to the app or necessarily include every Chromium process in the CPU percentage.
- Battery: 44,6 → 45,0 °C. **This test does not demonstrate sustained thermal reduction.** The earlier samples mixed scenes and cannot be used to calculate a controlled improvement percentage; the phone was also connected over USB.

During the first launch, while scenes were switched, logs confirmed browser pauses and resumes while retaining the session (`pageKept=true`). During hidden intervals, the counter remained stable except for a delivery already in progress when the source was hidden.

evidence: `out/thermal-checks/host-tests.log`, `native-build.log`, `apk-build.log`, `runtime-initial.log`, `fixed-scene-runtime.log`, `fixed-scene-verification.json`, `device-summary.json` and `apk-verification.json`.

## Limitations and follow-up

- Longer tests with the same scene and comparable workload/environment conditions are needed to quantify usage and temperature.
- No real stream/recording was started, and system thermal states were not forced. Additional states were verified with policy tests; moderate state was observed on Android.
- Interact, long background sessions, many simultaneous sources, and dimension changes did not receive a new full device test in this task.
- When removing the app from Recents, `FORTIFY` messages were recorded during voluntary process exit. This also occurs in versions predating these settings and is outside the thermal fix; it is not claimed to be resolved.

## Replaying the adapted tree

`patches/obs-studio/0025-android-thermal-preview-pacing.patch` contains only changes to the modified OBS files and the new helper. It was checked with `git apply --check --reverse`. Its inputs were updated in `android/source-manifest.json`; Android changes are directly under `android/app/src/main/`.

Prior copies of the modified files are in `out/thermal-checks/baseline/`. The user's earlier changes and this session's Move, Stinger, and VDO.Ninja improvements were preserved.
