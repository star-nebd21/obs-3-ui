# Remediation for the December 1, 2026 audit

Base: `HEAD 4569f4c` and pre-existing local changes, preserved. Changes from this task remain local; no commit was created and nothing was published to GitHub.

The current tree contains corrections for 2 Blocker, 17 Major, and 6 Nit findings. This document describes implementation and concrete checks; it is neither a new independent audit nor a declaration of EGM convergence. The original audit retains the record for the reviewed base.

## Recording and configuration

| Go | Correction | check |
| --- | --- | --- |
| B1 | `fe_stop_record_locked` waits for the stop signal and inactivity before export or releasing the output. On timeout it preserves the source and file. `mp4_output_actual_stop` signals completion after flushing/closing the writer. Failures retain the private file. Filenames include monotonic time to prevent overwrites between consecutive recordings. Java checks that the MP4 is readable before publishing or recovery. | Samsung: two consecutive recordings; three readable tracks already inside the callback; `ffprobe` verifies video and two AAC tracks, packet counts, and duration. FFmpeg decodes the expected color. |
| B2 | Preserve local save corrections by modified field and simple/advanced mode. Advanced bitrate uses `streamEncoder.json`, without changing FFmpeg recording bitrate or simple options. Synchronize `SimpleOutput.RecTracks`. | Samsung: advanced configuration remains intact after save without changes, close, and reopen; editing simple tracks preserves advanced encoder and recording bitrate. |

## Major

| Go | Correction implemented | evidence or limit |
| --- | --- | --- |
| M1 | Qt and Flutter abort restart if `applyChoice` fails; they reopen the session and cancel the switch reservation. | Java built. A `Settings.Global` failure was not forced in the user's app. |
| M2 | Flutter stops streams and recording before switching to Desktop. Java waits for exports. Switch errors reach Dart and Preview remains available. It also confirms whether additional or vertical streams exist. | Reservation/export regression and rejection while output is active; no visual Qt switch in the user's app. |
| M3 | Reopening reuses initialized libobs; startup and module loading are not repeated. Close releases scenes, channels, and references before reopening. | Actual engine restart in the same process, repeated with advanced and simple profiles. |
| M4 | VTS rejects all web `Origin`s, requires Android approval for stream tokens, limits tokens to 32 and workers to 4, closes sockets on stop, and allows listener restart. | Real loopback sockets: HTTPS, localhost, and null origins rejected; invalid token and anonymous plugin rejected; fifth client rejected. Positive approval requires manual interaction. |
| M5 | Each camera/microphone request for a source requires approval. Compare scheme, host, and port with the main page, and again at confirmation. Iframes from other origins receive no access. | Android origin-comparison tests; capture dialog/permissions await manual testing. |
| M6 | Flutter recording offers MP4/FLV; it does not offer MKV without an available muxer. Removed the fallback that could write FLV with an MP4 extension. Independent Qt MKV configuration is preserved. | Dart analysis and real MP4 test. |
| M7 | `android-output-keepalive.h` aggregates all active recording, streaming, and multistream outputs. `stop_all` does not stop the service if recording remains. | Samsung: `stop_all` during recording keeps keepalive active. |
| M8 | `NativeBridge.setAppForeground` sends Flutter `onStart/onStop` to libobs's idle controller. | Java/JNI compiled; no prolonged background thermal measurement. |
| M9 | Decoder retains `AImage` until GPU copy completes and coordinates release with the reader. Releases AHB if OES setup fails. Camera, screen, and browser complete GPU copy before returning the ImageReader to the producer. | ARM64 build. `glFinish` waits prioritize correctness; FPS/temperature with real capture must be measured. |
| M10 | A GL fence accompanies the libobs texture to MediaCodec and back to the producer. Each consumer waits for the prior one; producer waits before reusing the texture. Also destroys fences for released tails. | Surface recording on Samsung with expected composition-color decoding. Does not cover every driver. |
| M11 | NDI retains receivers with `shared_ptr`, serializes start/update/close, and waits for output inactivity before unloading runtime. Uses `linesize[0]` stride. Completes output capture begin/end contract. | Build; transmission and reception with proprietary SDK remain pending. |
| M12 | UVC uses `REAPURBNDELAY` and bounded `poll`; drains cancellations before recycling URBs. Start/stop share mutex and session gate. UI stop dispatches to a thread. | Build; physical USB camera/capture card pending. |
| M13 | BGRA PBO maps for read/write, without incompatible invalidation flags. Checks the pointer returned by map. | Samsung GLES: exact BGRA pixel round-trip. |
| M14 | sRGB pbuffer is requested only when EGLImage colorspace support also exists; otherwise the linear path is preserved. | Build and Samsung graphics test. Device without the extension remains untested. |
| M15 | `ObsHost` shares URI resolution/cache, MediaStore/SAF publishing, NDI setup, and thermal information with Qt. Flutter has an SAF recording picker. Clip replay retains its private copy. | Java build. MediaStore and SAF providers were not exercised with user files. |
| M16 | GeckoView remains registered with coordinate, Mozilla revision, SHA-256, and MPL-2.0; notices and license are packaged. Scene Switcher uses the lockfile revision. README explains internal Qt access and removes old harness instructions. | Local POM/AAR metadata and packaged configuration. |
| M17 | CI uses JDK 21, pinned Flutter, Dart analysis, real dependency/libobs/Qt/JNI/Java builds and APK; runs thermal, pacing, and bitrate tests. | Workflow is pinned; not run in GitHub because this task was not published. |

## Nit

| Go | Correction |
| --- | --- |
| N1 | Remove the escaped-dollar leak in labels `Pista ${i + 1}`. |
| N2 | Remove monitoring controls not implemented on Android; backend reports the limitation and preserves the disabled state. |
| N3 | If fence wait fails, complete GPU work before recycling the slot and prevent it from remaining busy indefinitely. A real GL context loss was not injected. |
| N4 | Call `mImportExec.shutdown()` when destroying FlutterStudioActivity. |
| N5 | Delete the demo engine from Phases 2–6 and the three capture, streaming, and editor activities that used it. Remove their service paths and obsolete JNI APIs. Old scripts report their removal; valid tests use the real engine. |
| N6 | Share the platform catalog, leaf frame, and name dialog between scenes/collections. Remove the duplicate Android block from `SimpleOutput.cpp`. |

## Checks performed

- `python scripts/verify-patch-manifest.py`: **PASS**, 23 patches and 119 inputs. Patch 0023 applies the new changes to the derived tree without modifying `upstream/` or earlier patches.
- `flutter analyze --no-pub`: **PASS**, no issues.
- Incremental ARM64 build of libobs, OpenGL backend, obs-outputs, and Qt frontend: **PASS**.
- Java/JNI and APK with `-WithOmt -WithSceneSwitcher`: **PASS**, JDK 21.0.10.
- Separate `org.obsandroid.port.egmtest` package installed on Samsung SM-S931B: **PASS**. It did not install an update over the main app or alter its data.
- MP4: **PASS**, two distinct files; valid video and two audio tracks per file, durations, and packets; decoded central pixel `[0, 0, 254]` for the test scene's blue.
- VTS origins/authentication/worker limits, profiles, reopening, keepalive, collections, ISO barriers, and concurrent signals: **PASS** in the isolated package.
- `test-graphics-device.ps1`: **PASS**, dynamic BGRA, PNG/sRGB, composition, blend, and crop. The test uploads only necessary modules, uses a separate temporary directory, and releases sources before libobs closes.
- `test-thermal-policy.ps1`: **PASS**, thermal policy, pacing, and configured/network/thermal bitrate separation. Updates the old Preview test expectation to the existing 30 FPS normal and 15 FPS severe thresholds without changing production policy.
- `git diff --check` and PowerShell syntax for modified scripts: **PASS**.

Local evidence: `out/audit-2026-12-01/`, `out/egm-remediation-2026-11-30/device-regression.json`, `out/egm-remediation-2026-11-30/ffprobe-recordings.json`, and `out/phase3/logs/device-graphics-test.log`.

## Limitations and architectural proposals

No clean build, ASan/TSan, public streaming, real NDI reception/transmission, USB capture, manual SAF/MediaStore provider test, or long camera/browser session was performed. The console graphics test uses GLES; it is not equivalent to new visual testing of the Qt view under ANGLE or devices without colorspace support.

The TRIZ proposal to separate base/network/thermal bitrate was implemented and tested. The host now shares operations that had diverged, and the alternative harness was removed. An RGBA fast path to MediaCodec, native-fence protocol for presenting AHB in Qt, and reduced capture waits remain additional architecture/performance work; they are not implemented here and were not measured as improvements from this remediation.

## Prepared artifact

Debug APK of the main package, with OMT and Advanced Scene Switcher: `out/artifacts/OBS-Android-audit-2026-12-01.apk`.

SHA-256: `ad1e506f36e947e47fb4b9ec26d84fbfcd3870b612caa887daf461383f17c6ae`.

The APK ZIP was checked for GeckoView, OMT, and Scene Switcher notice/license evidence and for absence of the three removed activities. The isolated test app was stopped at the end; its results and recordings are retained in `out/`.
