# Continuation for Gemini · OBS Android on Samsung

> **Initial plan.** The [Gemini report](HANDOFF-GEMINI-2026-12-18.md) contains a later status update.

## Task to paste into Gemini

> Continue the local OBS Android work on Windows. Read this plan and review the complete worktree, including new untracked files. Prioritize reducing heat while Flutter, the browser dock, and horizontal and vertical outputs are active simultaneously. Preserve streaming quality, links, keyboard input, and Qt compatibility. First compare the dock while hidden and visible under equivalent conditions. Measure which components use resources and test optimizations one at a time. Evaluate ARM NEON if profiling shows substantial CPU work in native code. Use an isolated installation and local RTMP receivers. Preserve the user's installation, scenes, accounts, and configuration. Do not publish or push the project. Report what was measured, changed, and remains to be done.

## Starting point on December 18, 2026

- Windows work directory: `%USERPROFILE%\Downloads\obs port`. PowerShell terminal. Branch `main`, observed HEAD `ee11784665ef776506ae621c01c7c2f025d56c20`.
- **Recent work exists on disk.** When this plan was prepared, 91 inputs were modified or new before this document was added. A repository clone or a diff of tracked files alone will omit some work. Check `git status --short` and `git ls-files --others --exclude-standard`. Avoid `reset --hard`, `clean`, bulk restores, or replacing the directory.
- Samsung SM-S931B, ARM64. The daily-use app is `org.obsandroid.port`, installed version at the time of writing `0.7.0+9d967c5f09ed`. The reference APK is `out/artifacts/OBS-Android-Estudio-Vertical-20261218-arm64.apk`, debug-signed. SHA-256: `8F3490F06A7804E438F594D695962B3389A46B4B9EC7AA1CF2DBD7E00BA6A1E8`.
- The test used `org.obsandroid.port.egmtest` with temporary telemetry. That installation and both port reverses were removed. The 44 original scene, profile, and preference files were verified unchanged. Do not assume that the APK in the generic build directory is the main app; always check the application ID.

## Existing functionality to preserve

1. **Flutter → Vertical, including overlays.** Independent 9:16 scenes, copying Program, duplication, layer editing, 3D perspective, scene links, and output controls. Position, cropping, and visibility belong to each layer. Reused-source properties are shared. In Studio mode, the vertical output follows Program when the transition is made.
2. **Switching to Qt.** A collection edited in Flutter was opened in Qt and its vertical settings were checked. The keyboard in the dock, custom docks created in Flutter, and Qt layout during stream startup also worked. Repeat these tests after changing the browser or view lifecycle.
3. **Scene-link test.** All six of six changes were correct: red horizontal → blue vertical and green vertical → yellow horizontal. Two RTMP streams at 1280 × 720 and 720 × 1280 ran at 30 FPS with fades. The files started at different times, so comparing them alone does not measure absolute latency.
4. **Earlier validation.** All 23 Flutter tests passed and Dart analysis was clean. The isolated native test verified copying, layer isolation, previous-to-Program behavior, hold/follow, order, renaming, and collection reload.

## Real thermal baseline

The test ran for 600 seconds using copies of the user's profile and collection. Linked scenes played local videos in a loop. The Facebook login page remained visible, without copying credentials or signing in. Two local FFmpeg receivers over USB recorded timestamps and counters. Neither video nor audio from this test was retained.

| Measure | start | to the minute 10 | Variation |
|---|---:|---:|---:|
| Bateríto of Android | 36,9 °C | 40,0 °C | +3,1 °C |
| Superficie, sensor SKIN | 38,0 °C | 40,6 °C | +2,6 °C |
| Procesador, sensor AP | 43,0 °C | 48,1 °C | +5,1 °C |

| Output | Configuration | Frames received in 600 s | Maximum interval | Dropped by OBS |
|---|---|---:|---:|---:|
| horizontal | 1920 × 1080, 30 FPS, 6000 kbps | 18.000 | 34 ms | 0 |
| vertical | 720 × 1280, 30 FPS, 3500 kbps | 18.000 | 34 ms | 0 |

- Average render time was 6,52 ms. There were zero render-lag frames and zero frames omitted by the main encoder. Android thermal level rose from 0 to 1 (light) near 6 min 58 s. The dock and both outputs were active in all 300 OBS samples.
- During the additional shutdown seconds, the last reading with streaming active was 40,2 °C battery, 41,0 °C surface, and 48,4 °C processor. Keep these readings separate from the first 600 seconds.
- **Comparison limitation:** The Samsung was charging over USB, and the original app, already open, continued using CPU in the background. The dock showed a static form. The browser's thermal contribution has not yet been isolated, nor has a page with motion or chat been tested. Output cadence also does not show whether every source frame was unique.

## Next session, in order

### 1. Run the measurement safely

- Check the device with `adb devices -l`. USB and wireless debugging may show the same Samsung twice. Select a single device and use `adb -s`. Check whether the user is streaming or recording before interacting with the screen. Do not force-close the main app.
- Create a test variant with `-RegressionApp -WithMobilePlugins`. Confirm its application ID is exactly `org.obsandroid.port.egmtest`. Do not install over the main app or clear its data. Preserve any test variant that belongs to someone else.
- Reuse the profile and authorized media in private copies. Adjust paths in the copies for the test package. Do not copy browser sessions, cookies, passwords, streaming keys, or tokens. Replace the main service and vertical output with local destinations, and disable any other destination in the copies before opening them. Verify both addresses in the interface.
- The previous test used `rtmp://127.0.0.1:19743/live` and `rtmp://127.0.0.1:19744/live` with dummy keys `horizontal` and `vertical`. Use free ports, listen only on 127.0.0.1, and use `adb reverse --no-rebind`. To collect timestamps without recording content, use FFmpeg with `-listen 1`, `-map 0:v:0 -c:v copy -an -f framecrc`. Read the temporary port assigned to each receiver from its startup output.
- **First technical task:** Turn the previous sampling into a reproducible test, optionally for the isolated variant. Temporary instrumentation in `FlutterStudioActivity.java` was removed at the end. Use the existing `flutterGetStateCompact()` metric and the `vertical.stats` object from `flutterGetMultistream()`. Log only numbers and states, never the full configuration JSON. Existing performance scripts provide a starting point and need adaptation for two outputs and a visible dock.
- Every 2 s, collect FPS, average render time, processed/late/omitted/dropped frames, reconnects, dock visibility, and counters for both outputs. Every 5 s, sample battery temperature with `dumpsys battery`, and SKIN/AP temperatures and thermal state with `dumpsys thermalservice`. Use the current HAL section to avoid cached readings. Synchronize against the phone's monotonic clock. Stop the test if Android reports severe thermal level or higher.

### 2. Isolate browser cost

| Test | Keep both outputs active | Question |
|---|---|---|
| A | Dock hidden, same scenes looping | How much resource use comes from the rest of OBS? |
| B | Dock visible with the same Facebook form | What does the static page add? |
| C | Dock visible with chat or local synthetic motion | What changes when the content updates? |
| D | Repeat the most expensive case with one code change only | Is there a repeatable improvement without losing functionality? |

Run each test for 10 minutes. Keep brightness, orientation, dock size, ambient temperature, USB charging, other applications, and output profile comparable. Let the device cool between runs, aiming for starting temperatures within 0,5 °C of each other. Alternate the order A/B and B/A. Log the main process, Gecko processes, and original app separately. If the original app is inactive at the start, keep it closed throughout the runs.

### 3. Optimize the component indicated by the data

- If the hidden dock is costly, review visibility, timers, Gecko sessions, and resumption. Confirm that hiding the view does not stop required chat services. If the static form is costly, look for redundant repaints and size changes. Verify that the keyboard retains focus while entering dummy usernames and passwords.
- If test A is also costly, separate video decoding, previews, 9:16 composition, and simultaneous encoding. Also review background instance usage and idle suspension.
- **ARM NEON** code already exists in `android-alpha.cpp` and `android-audio-simd.cpp`. The earlier transparency test measured one specific operation. First confirm that the costly path actually uses that code. If so, compare scalar and SIMD paths using the same inputs, validate pixels, odd widths, and padded rows, and then measure the full stream again.
- Preserve streaming resolution, FPS, and bitrate. Do not accept savings at the cost of frozen output, broken links, or an unavailable browser.

### 4. Verify and report

1. Compare battery and surface temperature rise and peak, time to thermal warning, FPS by minute, frame intervals, and OBS counters. Require repeatable results before attributing savings to a change.
2. Repeat the six scene changes, Studio mode, keyboard text entry, and opening the Qt docks. Check Qt stream startup for possible layout shifts.
3. Stop the outputs. Remove only the port reverses and temporary test installation created for this test. Compare hashes of the original installation's scenes, profiles, and preferences locally without disclosing their contents.
4. Provide a before/after summary, pending tests, file paths, and the test APK if built. Preserve the reference APK. Do not publish or update the main installation unless the user asks.

## Mapa of the code

| Area | Files relative to the repository root |
|---|---|
| Flutter | `flutter_ui/lib/main.dart`, `services/obs_bridge.dart` and `widgets/{vertical_studio,vertical_editor,studio_sheets,touch_crop_editor}.dart` under `flutter_ui/lib/` |
| Android Java | In `android/app/src/main/java/org/obsandroid/port/`, review `FlutterStudioActivity.java`, `CustomBrowserDockManager.java`, `BrowserSourceManager.java`, `BrowserFrameGate.java`, `CaptureService.java`, and `ThermalController.java`. Distinguish the browser dock from a web source in a scene. |
| Engine | In `android/app/src/main/cpp/`, review `obs-flutter-vertical.cpp` and its header, `obs-flutter-engine.cpp`, `obs-flutter-studio-ops.cpp`, `android-multistream.cpp`, and `CMakeLists.txt`. |
| Qt | `patches/obs-studio/0047-android-flutter-browser-docks-and-stream-layout.patch` and `android/source-manifest.json`. The `out/src/obs-studio` tree is generated. Keep changes reproducible through the patches. |
| tests | `flutter_ui/test/vertical_studio_test.dart`, `flutter_ui/test/vertical_browser_test.dart`, `android/app/src/debug/cpp/egm-regression.cpp`, `scripts/test-egm-device.ps1`, `scripts/mobile_telemetry.py`, `scripts/test-performance-device.py`. |
| documentation | `docs/ESTUDIO-VERTICAL-2026-12-04.md`, `docs/REPOSO-ECO-ADB.md`, `docs/NEON-LOCAL-2026-12-15.md`, `docs/REPOSO-Y-NEON-2026-12-15.md`. |

## commands of partida en PowerShell

```powershell
# Ejecutar desde la raíz del repositorio.
git status --short --branch
git ls-files --others --exclude-standard
git diff --check
adb devices -l
Push-Location flutter_ui
try {
    dart analyze lib test
    flutter test --no-pub -r expanded
} finally {
    Pop-Location
}
& ./scripts/build-apk.ps1 -RegressionApp -WithMobilePlugins
$meta = Get-Content -Raw android/app/build/outputs/apk/debug/output-metadata.json | ConvertFrom-Json
if ($meta.applicationId -ne 'org.obsandroid.port.egmtest') { throw 'Paquete incorrecto' }
$meta.elements | Select-Object versionName, outputFile
```

If Qt patches are changed, verify the series with `python scripts/verify-patch-manifest.py --check-local-tree out/src/obs-studio`. First review local dependencies and the usage permissions of components included in the build.

## Local evidence

- `out/thermal-local-20261218/Informe-Samsung.html` and `Por-minuto.csv` contain the chart and results. The folder also contains `thermal.csv`, `obs.jsonl`, `cpu.csv`, `horizontal.csv`, and `vertical.csv`. The latter two are FFmpeg framecrc logs.
- `out/vertical-local-20261218/simultanea/measures.json` and `out/vertical-local-20261218/Samsung-escenas-vinculadas.mp4` document the separate test with synthetic colors.
- The handoff package contains the plan, report, minute-by-minute data, and synthetic measurements. Source code remains in the user's workspace. If Gemini works outside that workspace, use necessary local-tree files only with the user's authorization, and exclude secrets, personal media, and private binaries.
