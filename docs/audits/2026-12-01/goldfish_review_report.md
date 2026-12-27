# Goldfish Annotated Review Report — OBS Android (complete project)

**Date:** December 1, 2026.\
**Audited base:** `HEAD 4569f4c` plus worktree with local changes (patches `0017`–`0022` uncommitted, `GraphicsDriverSelector.java`, `set-android-renderer.ps1`).\
**Standard:** [`../2026-11-30/criterios.md`](../2026-11-30/criterios.md).\
**Result:** **non-clean**. 2 Blocker, 17 Major, and 6 Nit findings were verified. EGM convergence was not reached.

**Later follow-up:** [local corrections, tests, and limitations](remediation.md). The result above applies to the audited base and is retained as a historical record.

## Method

- Four independent, read-only Goldfish reviewers had no access to the parent's history: `codebase_details`, `design_critic`, `zoom_out`, and `inventive_catalyst`. All completed their reports.
- The Elephant (orchestrator) reread the code for every finding retained here. Findings whose causal chain did not withstand that review were rejected or downgraded (see “Downgraded / rejected”).
- **Comprobaciones ejecutadas:**
  - `python scripts/verify-patch-manifest.py`: **PASS**, 22 patches and 115 inputs.
  - `flutter analyze --no-pub`: **PASS**, `No issues found!`.
  - Built the `-WithOmt -WithSceneSwitcher` APK and installed it on Samsung SM-S931B. Verified Qt Preview brightness under Vulkan (ANGLE) and GLES.
- **Limitations:**
  - No clean build or sanitizers were run.
  - Inferred races (recording, UVC, NDI, and encoder) were not reproduced on-device.
  - Reviewers could not list directories. The orchestrator confirmed correspondence between patches `0017`–`0022` and the tree with `verify-patch-manifest.py`.

## Blockers

### EGM-B1 — Flutter publishes and deletes the recording before the MP4 muxer finishes
- **code:** `obs-flutter-engine.cpp:1312-1335` (`fe_stop_record_locked`); `plugins/obs-outputs/mp4-output.c:457-460,533-534`; `ObsHost.java:371-391,456-490`.
- **Causal chain:**
  1. `obs_output_stop()` only sets `stop_ts`.
  2. Actual finalization (`mp4_output_actual_stop`, which writes `moov`) happens later, when packets with `dts ≥ stop_ts` arrive.
  3. Without waiting for the **`stop` signal, `fe_stop_record_locked` calls `obs_android_on_recording_finished()`.
  4. `ObsHost` copies the file to MediaStore. If the copied byte count matches `src.length()`, it calls `src.delete()`.
- **Impact:** The published MP4 may lack `moov`. The muxer may also finish writing to an already-unlinked inode, losing the recording. The risk occurs on every Flutter “stop recording.”
- **Proposal:** Connect to the **`stop` signal of `g_rec_out` (or wait outside `g_fe_mutex` until `!obs_output_active`) and export only afterward. Add regression that stops a recording and validates the MP4 with `ffprobe`.

### EGM-B2 — Flutter close overwrites Qt output configuration in `basic.ini`
- **Code:** `obs-flutter-engine.cpp:499-521` (read), `569-599` (write), and `2256` (always called from `flutterStopEngine`).
- **Cadena causal:**
  1. the lectura uses only `[SimpleOutput]` and `[AdvOut] RecTracks`.
  2. the write copies those values on `[AdvOut] Encoder/RecFilePath/RecFormat2/FFVBitrate` and `[SimpleOutput] RecEncoder`, without have en cuenta `[Output] Mode`.
- **Impact:** If a user configured advanced output in Qt, enters Flutter, and returns to Qt, the recording encoder, path, format, and bitrate are lost even if they were not edited. Qt tracks in simple mode (`[SimpleOutput] RecTracks`) are not synchronized either.
- **Proposal:** Persist only edited fields (with a dirty flag) and respect `[Output] Mode`. Do not write `basic.ini` on close when nothing changed.

## Major

| ID | finding | evidence verified | Propuesta |
| --- | --- | --- | --- |
| M1 | If `applyChoice()` fails, the app still kills and restarts the process. | `QtObsActivity.java:1270-1283`; `FlutterStudioActivity.java:793-813` | Validate and apply the driver before `beginUiSwitch()`, or abort and reopen the gate. |
| M2 | The “stop and go to Desktop” dialog does not stop outputs, detaches Preview, and discards errors. | `main.dart:466-501`; `obs_bridge.dart:840-844` | Stop outputs and wait for state; if it fails, reattach Preview. |
| M3 | `flutterStopEngine` does not call `obs_shutdown()`. Reopening the app in the same process makes `obs_startup()` fail. | `obs-flutter-engine.cpp:2162,2177,2263-2264` | Complete shutdown, or allow reentry when `obs_initialized()`. |
| M4 | `VtsApiServer` does not validate `Origin` and provides tokens without approval. Any page on the phone can control the avatar. The thread pool is unbounded. | `VtsApiServer.java:61,121-142,202-205` | Reject web origins, request UI approval, and limit the pool and tokens. |
| M5 | WebView grants camera and microphone access without asking `vdo.ninja`/`jitsi`/localhost origins, including third-party overlay iframes. | `BrowserSourceManager.java:533-559` | Opt in per source and validate against the main frame. |
| M6 | The UI selects MKV but records MP4 with `mp4_output`. | `obs-flutter-engine.cpp:1473-1474,1507` | Implement `.mkv` with `ffmpeg_muxer` or remove the option. |
| M7 | `stop_all` disables keepalive while recording remains active, and `refresh_broadcast_keepalive` does not account for `g_rec_out`. | `obs-flutter-studio-ops.cpp:96-108,461` | Use a single aggregator like Qt's `SyncBroadcastKeepalive`. |
| M8 | Flutter never reports background state: `obs_android_set_app_foreground` is called only from Qt. `android_bg_idle` therefore does not act in the default mode. | No calls in app `java/` or `cpp/`; `obs-android.c:9`; `obs-video.c:1165,1233` | Expose it in `NativeBridge` and call it from `onStart`/`onStop`. |
| M9 | `AImage_delete` runs immediately after acquiring the AHB. The producer may rewrite the buffer while GL samples it. In addition, the AHB is leaked if `ensure_hw_oes_ready()` fails. | `android-hw-video.cpp:534-537,591,688`; same pattern in `CameraController`/`BrowserSourceManager` | Retain `AImage` until blit, as `ScreenController` does, and release AHB outside the `if`. |
| M10 | There is no GPU fence between the libobs context and `encoder.egl_ctx`; only `gs_flush()` is called. | `obs-video.c:507-509`; `android-encoders.cpp:749-777` | Use `glFenceSync` in the producer and `glWaitSync` in the encoder. |
| M11 | NDI: `android_ndi_shutdown` calls `dlclose` after asynchronous `obs_output_stop`. Raw pointers are copied outside the mutex and used with a fixed `width*4` stride. | `android-ndi.cpp:732,764-775,816-835` | Wait until the output is inactive, use `shared_ptr` and `linesize[0]`. |
| M12 | UVC: blocking `REAPURB` has no timeout, and `stop` arrives from `onReceive`, risking ANR. `startUvcCapture` is not atomic with `stop_all`. | `android-uvc.cpp:435,496-505,512-529` | Use `poll` with `REAPURBNDELAY`, reap after `DISCARDURB`, and use one mutex. |
| M13 | `gs_texture_unmap` reads a PBO mapped without `GL_MAP_READ_BIT` (BGRA exchange), which is undefined behavior in GLES 3.2. | `gl-texture2d.c:201,235-237` | Use texture swizzling or map with read/write access. |
| M14 | If the device lacks `EGL_EXT_image_gl_colorspace`, the pbuffer remains sRGB while the AHB is UNORM. The Qt Preview darkening fixed that day may recur. | `gl-android-egl.c:145-162,312-317,505-520` | Use a linear pbuffer when `!image_gl_colorspace_supported`. |
| M15 | Flutter's `ObsHost` diverges from `QtObsActivity`: `pickNdiLibrary` is empty, `resolveContentUri` is a stub, and SAF export and `thermal_headroom` are missing. | `ObsHost.java:305-343,371-410,521-531` | Use one shared host for both modes. |
| M16 | Licenses/documentation: GeckoView (MPL-2.0) appears in no document or lockfile (0 matches). Advanced Scene Switcher is missing from the lock. README says `QtObsActivity` can launch, but it is not exported. | `build.gradle.kts:63`; `docs/LICENCIAS.md`; `dependencies-lock.json`; `README.md:16,47` | Record dependencies/licenses and correct README. |
| M17 | CI uses JDK 17 (documentation requires 21) and runs only `gradlew help`. It does not compile Java/C++ or run `flutter analyze`. | `.github/workflows/android-ci.yml:31-33` | Align JDK and add `flutter analyze` and Java build. |

## Nit

| ID | finding | evidence |
| --- | --- | --- |
| N1 | Labels literally display `Pista ${i + 1}` because `$` is escaped. | `main.dart:3732`; `studio_pro_widgets.dart:879` |
| N2 | The monitoring control has 3 states although Android uses `null-audio-monitoring`; “monitor only” skips to 2. | `studio_pro_widgets.dart:843`; `obs-flutter-engine.cpp:1756` |
| N3 | If `glClientWaitSync` returns `GL_WAIT_FAILED`, the slot is never released and the RGBA source freezes. | `android-rgba-frame.cpp:204-206` |
| N4 | `mImportExec` is not shut down in `onDestroy`. | `FlutterStudioActivity.java:56,1180-1182` |
| N5 | Legacy Phases 2–6 harness (about 500 lines) and 3 obsolete debug probes; `test-capture-device.ps1` remains referenced in README. | `obs-session.cpp:1297-1815`; `android/app/src/debug/` |
| N6 | Dart duplication (`_kQuickPlatforms`, leaf frames, name dialogs) and duplicate `#ifdef __ANDROID__` in `SimpleOutput.cpp`. | See `zoom_out` report. |

## Structural contradictions (TRIZ, `inventive_catalyst`)

1. **Zero-copy vs. NV12 contract:** The pipeline converts RGBA → NV12 → RGB (encoder shader) → YUV (MediaCodec). Consider an RGBA fast path to the encoder Surface, with a fence.
2. **Process isolation vs. single control plane:** Two Java hosts and three C++ engines (Qt, Flutter, and legacy harness). Consider one `ObsHost` and removal of the harness.
3. **GPU optimization vs. synchronization:** Qt Preview passes the AHB to the consumer without a fence, and `AndroidRgbaFrame` uses `memcpy` under the same mutex as the graphics thread. Consider stateful slots and a native fence fd.
4. **Thermal saving vs. dynamic bitrate:** The thermal factor multiplies bitrate already reduced for congestion (`android-encoders.cpp:284-303`). Separate the base, network, and thermal factors.

## Downgraded / rejected

- **`g_fe_mutex` deadlock with `obs_reset_video`:** rejected. Preview uses `atomic_load`, and reset releases the mutex.
- **Omitting `gs_enter_context`/`gs_begin_frame` in `obs-video.c`:** correct. `device_begin_frame` does nothing in `libobs-opengl`.
- **`COPY_TYPE_ARB`:** correct. The only possible differing-format pair is `SRGB8_A8` ↔ `RGBA8`, which is compatible; an FBO fallback exists.
- **Persistent `cur_render_target`:** correct in the nominal case because each texture has its own FBO. Failure of `glFramebufferTexture2D` remains a lower-level risk.
- **`gl_hot_success` and sticky GL errors:** downgraded to an observation. It depends on a real GL error occurring first. Verify the `glMapBufferRange` pointer instead of `gl_success()`.
- **UAF in `usbfs` after `DISCARDURB`:** downgraded. usbfs copies data to userspace during reap, leaving only the blocking risk (M12).
- **`WRITE_SECURE_SETTINGS` and exported components:** no IPC surface. Only `LauncherActivity` is exported, and the selector validates and reverts.
- **Qt groups, RTMP error, and `ModeSwitchActivity` with fixed waits:** remain corrected, as verified in the November 30 Round 3.

## Suggested priority

1. **B1** (recording loss) and **B2** (stepped Qt configuration).
2. **M1, M2, M6, and M7:** user-visible failures with bounded fixes.
3. **M4 and M5:** trust boundaries.
4. **M8–M14:** native and GPU robustness.
5. **M15–M17:** parity, licensing, and CI debt.
