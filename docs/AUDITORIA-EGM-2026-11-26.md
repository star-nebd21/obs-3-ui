# EGM v2 Technical Audit — Post-Remediation and Advanced Optimizations

- **Date:** November 26–27, 2026
- **Audited commit:** `0664118` (`main`, 11 OBS patches + 111 inputs verified in `android/source-manifest.json`)
- **Scope:** Comprehensive audit across five perspectives (*Codebase Details*, *Hostile Design*, *Zoom-Out Architecture*, *Comprehension & UX/Docs*, *Inventive Catalyst / TRIZ*) after the complete remediation of EGM #1 (`0178efa`) and advanced optimizations (`0664118`).

---

## 1. Executive Summary and Repository Metrics (`HEAD 0664118`)

| Layer | Files | Total lines | Largest modules |
| --- | ---: | ---: | --- |
| frontend Qt Android (`out/src/obs-studio/frontend/utility/android-tools.cpp`) | 1 | **11.251** | Monolito UI + paneles + Director Deck + WebRTC + ISO/Replay |
| layer native C++ (`android/app/src/main/cpp/`) | 39 | **15.991** | `obs-session.cpp` (1.666), `android-sources.cpp` (1.644), `android-multistream.cpp` (1.483), `android-graphics.cpp` (1.283), `android-srt.cpp` (1.191), `android-iso-replay.cpp` (988), `android-encoders.cpp` (948), `android-browser.cpp` (825) |
| layer Android Java (`android/app/src/main/java/org/obsandroid/port/`) | 28 | **13.833** | `LiveGraphicsManager.java` (3.129), `QtObsActivity.java` (1.459), `PtzControlManager.java` (1.027), `BrowserSourceManager.java` (818), `VtuberSourceManager.java` (815), `WebRemoteServer.java` (661) |
| documentation (`docs/*.md`) | 21 | — | includes fases historical 1–12, arquitectura, licenses, performance |

### Status relative to EGM #1

| Category | EGM #1 (pre-`0178efa`) | EGM #2 (`0664118`) | Change |
| --- | :---: | :---: | --- |
| ***P0 Critical** | 12 | **2** (bounded regressions of the changes new) | −83 % |
| **P1 High (stability / security / documentation)** | 18 | **6** | −67 % |
| **P2 Medium (architecture / UX / accessibility)** | 14 | **8** | Structural debt and touch refinements |
| **Next-generation TRIZ advances** | — | **6** | v3 roadmap (full GPU path and unified clock) |

> [!NOTE]
> **Verified EGM #1 closures:** JNI UAF/races in `obs-session.cpp` and `android-session-gate.h`; `CaptureService`/`WakeLock` lifecycle; Zip-Slip/Zip-Bomb/ELF validation in `PluginInstaller`; `WebRemoteServer` loopback isolation and per-session ephemeral token; WebView hardening (`MIXED_CONTENT_NEVER_ALLOW`, `setAllowFileAccess(false)`, `onPermissionRequest`); `AndroidRgbaFrame` in `android-graphics.cpp`; asynchronous double-buffer PBO in `android-bg-removal-filter.cpp`; per-instance mutex in `android-ndi.cpp`; bounded `tex_cache` in `android-encoders.cpp`; secret redaction in backups; and A/V synchronization in `android-iso-replay.cpp`.

---

## 2. Critical Findings (P0 — Resolve Before Production)

### P0-1. Stack references captured by lambdas in detached threads (`OpenBackupRestoreDialog`)
- **Location:** `out/src/obs-studio/frontend/utility/android-tools.cpp:5631-5645, 5658-5681, 5697-5759`
- **Root cause:** Three `std::thread(...).detach()` operations (create backup, export `.zip`, restore) capture `&setBusy` and `&refreshBackups` by reference from the `OpenBackupRestoreDialog` stack frame. `refreshBackups` also captures `[&]`, implicitly referencing `list`, `backupRoot`, and `btnRestore`. Although `btnClose` is disabled, Android's physical Back button/gesture (or closing the main window) triggers `QDialog::reject()`, exits `dlg.exec()`, and destroys local variables while the worker or a pending `Qt::QueuedConnection` event may still use them, causing **use-after-free/undefined behavior**.
- **Remediation:**
  1. Replace `&setBusy` / `&refreshBackups` captures with lambdas that capture only by value, using `QPointer<QListWidget>`, `QPointer<QPushButton>`, `QPointer<QLabel>`, and `QString backupRoot`.
  2. Install an `eventFilter` or minimally subclass `QDialog` to ignore `QEvent::Close` and `Key_Escape` while `isBusy == true`, or wait for completion before allowing the dialog to close.

### P0-2. `AMediaCodec` handle leak and budget counter retained on `start_codec()` failures
- **Location:** `android/app/src/main/cpp/android-encoders.cpp:465-522`
- **Root cause:** In the buffer-fallback path (`start_codec()`), lines `465-469` increment `active_codec_counts[codec_name]` and set `budget_reserved = true`. If format validation (`color_format != 19 && color_format != 21`, `:492-495`), `AMediaCodec_configure` (`:521`), or `AMediaCodec_start` (`:522`) fails afterward, the function returns `fail(...)` without calling `reset_codec()`. The created codec remains orphaned until destruction, and the concurrency quota remains artificially reserved if the encoder is reconfigured or retried.
- **Remediation:** Call `reset_codec()` before returning `fail(...)` from all three error branches in `start_codec()`, as `start_codec_surface()` already does.

---

## 3. High Findings (P1 — Stability, Concurrency, Security, and Documentation)

### P1-1. Race conditions in `BrowserSourceManager.java` (multithreaded zero-copy)
- **Location:** `android/app/src/main/java/org/obsandroid/port/BrowserSourceManager.java:78-83, 98, 240, 251-278`
- **Root cause:**
  1. `surfaceZeroCopy` (`:98`) is a non-`volatile` `boolean`, written on the main thread (`ensurePresentation`) and read without synchronization by `captureHandlerFor(id)` (`:251`).
  2. `activeVisibleBrowserCount()` (`:78-83`) iterates over `sInstances.values()` (a `HashMap` mutated on the main thread by `createOrUpdate`/`destroy`) from the capture thread (`:256`), exposing `ConcurrentModificationException` when another browser is added or removed while one is active.
- **Remediation:** Declare `volatile boolean surfaceZeroCopy;` and migrate `sInstances` to `ConcurrentHashMap<Long, BrowserInstance>` (or maintain an `AtomicInteger sVisibleCount`).

### P1-2. Incomplete GL resource and `EGLImageKHR` cache cleanup in `android-browser.cpp`
- **Location:** `android/app/src/main/cpp/android-browser.cpp:209, 674-699`
- **Root cause:**
  1. `android_browser_shutdown()` (`:674-699`) calls `g_instances.clear()` and destroys `g_browser_oes.prog`/`vao` without calling `hw.clear_pending()` or `hw.destroy_gl_resources()` for instances still in the map.
  2. `BrowserHwState::img_cache` (`:209`) allows up to nine entries (`> 8`) without a generation tag (`reader_gen`), while `ImageReader` uses `maxImages = 3`. If `ImageReader` is recreated (for example, when returning from `interact()` or changing transparency) at the same dimensions, old `AHardwareBuffer` objects remain in `img_cache` until the limit is exceeded.
- **Remediation:** Drain `clear_pending()` and `destroy_gl_resources()` for a copy of `g_instances` inside `android_browser_shutdown()`, reduce the `img_cache` limit to `4`, and purge it when receiving `setVisible(false)` or changing modes.

### P1-3. GUI-thread blocking when stopping ISO and detached workers not drained on OBS shutdown
- **Location:** `android/app/src/main/cpp/android-iso-replay.cpp:767-790`, `out/src/obs-studio/frontend/utility/android-tools.cpp:5631, 5658, 5697, 7801, 8057, 9320`
- **Root cause:**
  1. Although the **Stop ISO** button runs `StopIsoRecordingNow()` in a `std::thread`, `obs_android_iso_stop()` holds `g_iso_mutex` while draining in parallel (up to 1.2 s). During that time, the 1-second `QTimer` calls `obs_android_iso_get_stats()` on Qt's GUI thread and blocks on the same `g_iso_mutex`.
  2. Six `std::thread(...).detach()` calls in `android-tools.cpp` are not counted by the shutdown barrier (`std::atomic<int>` / `OBS_FRONTEND_EVENT_EXIT`). Closing the app while saving a replay or stopping ISO may therefore race with the `libobs` shutdown operation.
- **Remediation:** In `obs_android_iso_stop()`, move `g_iso_tracks` to a local vector under `g_iso_mutex`, then release the mutex before `release_iso_tracks_parallel()` (using `std::atomic<bool> g_iso_stopping` so `get_stats` can return immediately without blocking). Add an atomic counter for active workers and guard it with `androidFrontendClosing`.

### P1-4. Thermal bitrate governor: startup latency and compression impact in Tier 3
- **Location:** `android/app/src/main/cpp/android-encoders.cpp:277-301, 603`
- **Root cause:** When the device is already at thermal Tier 2 or Tier 3 as the encoder starts, `start_codec_surface()` configures the full bitrate and does not apply the thermal factor until frame 60 (~2 s). Also, reducing only bitrate to 65 % at 1080p in Tier 3 degrades sharpness (macroblocking) for limited energy savings, since SoC improvement depends mainly on pixel rate (`W × H × FPS`).
- **Remediation:** Evaluate the thermal tier while configuring `start_codec_surface()` and report effective bitrate in `obs_android_encoder_stats()`. Schedule pixel-rate scaling (60→30 FPS or downscaling in Tier 3) for Sprint 6 (see TRIZ #6).

### P1-5. Token exposure in the UI and missing warnings in sensitive flows
- **Location:** `BrowserSourceManager.java:683`, `WebRemoteServer.java:173-279`, `android-tools.cpp:5690-5693`
- **Root cause:**
  1. `BrowserSourceManager.interact()` (`:683`) shows the full URL (`inst.url`) in the window title, exposing room keys/tokens on screen (contrary to the module's privacy policy).
  2. `WebRemoteServer.showQrDialog()` generates a QR code for `http://127.0.0.1:4455/#token=...` without warning when Wi-Fi/LAN is unavailable, explaining that LAN transport uses plaintext HTTP, or confirming through a Toast when the user taps “disable LAN.”
  3. `OpenBackupRestoreDialog` redacts RTMP/SRT/PTZ keys from exports (`:5598-5604`), but restore (`:5690-5693`) does not warn that current keys will be overwritten with empty values.
- **Remediation:** Show only `Uri.parse(inst.url).getHost()` with `TruncateAt.END` in `interact()`; detect `127.0.0.1` in `WebRemoteServer` to show the Wi-Fi warning, a notice that LAN uses unencrypted HTTP, and a Toast when LAN is disabled; explicitly warn in the restore confirmation that streaming/SRT/PTZ keys must be re-entered.

### P1-6. Contradictions and outdated repository documentation
- **Location:** `docs/ARQUITECTURA.md:34-93`, `docs/DEPENDENCIAS.md:10-86`, `README.md:15, 23-24, 47, 66-67`, `docs/LICENCIAS.md:7, 16-35`, `docs/VERIFICACION-FASE1.md:54`
- **Verified findings:**
  1. `docs/ARQUITECTURA.md:79-93` retains a future-tense section titled “Proposed Android integration, not yet implemented,” contradicting lines `3-30` in the same document.
  2. `docs/DEPENDENCIAS.md` remains at the pre-Phase 2 state (claiming there is no `targetSdk`, `dependencies-lock.json`, or Qt Android, and exposing the local path `C:\Users\derli\AppData\Local\Android\Sdk`).
  3. `README.md:47` still claims that “browser and VTuber use bounded deliveries and retain the necessary CPU copy,” contradicting `README.md:15`. The latter should clarify that zero-copy `HardwareBuffer` applies to opaque browser sources/individual guests, while automatic Room mode preserves alpha through `PixelCopy`.
  4. `README.md:23-24` places the AI Background Removal filter under **Tools → Audio and Color** (although it is a video source filter) and links the thermal governor to the Diagnostics dialog (where it is not yet shown).
  5. `docs/LICENCIAS.md` omits `obs-advanced-masks v1.6.1`, `obs-stroke-glow-shadow v1.6.1`, and `androidx.webkit:webkit:1.14.0`, which are present in `dependencies-lock.json` and `build.gradle.kts`.

---

## 4. Zoom-Out Architecture, Maintainability, and UX/Touch Accessibility (P2)

### 4.1. Structural debt and code duplication
1. **Three copies of the GLES `OesBlit` pipeline (~250 lines each):** `eglGetNativeClientBufferANDROID` / `eglCreateImageKHR` / `GL_TEXTURE_EXTERNAL_OES` are duplicated nearly identically in `android-sources.cpp`, `android-browser.cpp`, and `android-hw-video.cpp,` along with about 13 synchronous `glGet*`/`glIsEnabled` queries per source and frame.
2. **Duplicated `AttachCurrentThread` logic (39 occurrences in 8 C++ files):** Only `android-browser.cpp` encapsulates it in `JniAttachGuard`; the other seven files repeat JNI attach/detach boilerplate.
3. **Difficult-to-maintain monoliths:** `android-tools.cpp` has **11.251 lines** and `LiveGraphicsManager.java` has **3.129 lines**. Splitting `android-tools.cpp` into 5–6 units (`android-tools-webrtc.cpp`, `android-tools-director.cpp`, `android-tools-iso-replay.cpp`, `android-tools-graphics.cpp`, `android-tools-mobile-ui.cpp`, `android-tools-core.cpp`) could speed up incremental builds and reduce conflicts in future OBS patches.
4. **Overlapping control surfaces:** Five distinct ways to change live scenes currently coexist: **Mobile Interface Mode**, **Director Deck**, **Floating Button**, **Web Remote Control**, and **Safe Direct Mode**. Consider making **Director Deck** the primary touch surface for live production and unifying quick access from the mobile bar.

### 4.2. UX polish, Spanish text, and touch accessibility
1. **Missing accents and symbols:** SRT dialog (`android-tools.cpp:5140-5298`: `moviles`, `conexion`, `telefono`, `Contrasena`, `parametros`); mobile bar/docks (`android-tools.cpp:9986-11097`: `Movil`, `Menu`, `clasico`, `%1C` without `°`); `WebRemoteServer.java:415` (`Token invalido`); `QtObsActivity.java:281,308,635` (`moviles`, `Grabacion`).
2. **Engineering jargon exposed to users:** Remove `≥48dp` from Director Deck visible titles (`:9102, 9447`), `GPU zero-copy` (`:8745`), `JNI Bridge` (`:7150`), `libndi.so sender / NDIlib_send_*` (`:9426`), and `dlopen()` (`QtObsActivity.java:1015`).
3. **Incomplete visual states and feedback:**
   - In **Director Deck** (`:9124, 9248-9255`), `btnMic` appears green as `MIC ACTIVE` even when the collection has no `android_microphone` source.
   - In **Advanced Titles** (`:9064-9066`), the button turns blue (`#2563eb`) after `autoHideSec`, instead of returning to the original green (`#16a34a`); the three spinboxes (`In / Out / Auto`) lack individual labels and `setSpecialValueText("Manual")`.
   - In **ISO**, the heading always says “Independent MP4 files,” even in **2×2 Mosaic** mode; it does not show an `X/4` counter, and `btnStop` remains enabled while stopping.
   - Empty states and disabled buttons when no selection is made are missing in **Director Deck**, **ISO**, **Instant Replay**, **Advanced Titles**, **Backup/Restore**, and **Pro Audio**.
4. **Dialog geometry and touch targets (<48 dp):**
   - `QtObsActivity.showQrDialog()` (`:1271-1334`) does not use `ScrollView`, so the `240dp` QR code is clipped on landscape phones.
   - Eight dialogs (**SRT**, **HDMI**, **PTZ**, **ISO**, **Replay**, **WebRTC**, **Titles**, **Director Deck**) use fixed `520×560` sizes without limiting them to `screen()->availableGeometry().size()`.
   - Mobile-bar controls (`28–30px`) and web-dock-bar controls (`20×22px`) are too small for reliable touch use during live operation; the `🎨` and `↻` buttons and QR images lack tooltips/`contentDescription`.

---

## 5. Inventive Catalyst (TRIZ) — Six Architectural Leaps for v3

| # | Current contradiction | Inventive solution (*TRIZ) | Expected impact |
| :---: | --- | --- | --- |
| **1** | **Zero-copy GPU vs. alpha transparency** (`LiveGraphicsManager` renders with CPU Skia + 2 RGBA copies; `BrowserSourceManager` falls back to `PixelCopy` with `transparent=true`). | Render `LiveGraphicsManager` on the GPU with `HardwareRenderer` + `RenderNode` (API 29+) into `ImageReader(HardwareBuffer)` with alpha; add `u_preserve_alpha` to `kBrowserOesFS`; for VTuber WebGL2, pack RGB+alpha side by side in `HardwareBuffer` without `glReadPixels`. | 0 bytes/s of CPU copies for 30 FPS graphics and transparent overlays. |
| **2** | **Double color conversion in `encode_texture2`** (`RGBA → NV12` in libobs → `NV12 → RGB` in shader → `RGB → NV12` in MediaCodec ISP + 2× `eglMakeCurrent`/frame). | Pass RGBA directly to MediaCodec's `ANativeWindow` in Surface mode and keep the EGL context sticky on the encoder thread. | −2 full-frame shader passes per encoder/frame and lower 4:2:0 chroma loss. |
| **3** | **Forced CPU readbacks by WebRemote and AI Background Removal** (`obs_add_raw_video_callback` enables 30–60 FPS readback for 6 s to display a 5 FPS view; MediaPipe runs on CPU without `Delegate.GPU`, with 4 copies). | Replace `obs_add_raw_video_callback` with on-demand 5 FPS PBO capture in `obs_add_main_render_callback` into a reusable `DirectByteBuffer`; enable `Delegate.GPU` + `DirectByteBuffer` ping-pong (or `AHardwareBuffer`) in `BgSegmenterManager`. | −85 % GPU readbacks in WebRemote and CPU load in AI segmentation. |
| **4** | **Duplicated `OesBlit` and CPU SRT/UVC paths** (3 copies of `EGLImageKHR` + 13 `glGet*`/frame; SRT decodes on 4 FFmpeg CPU threads; UVC converts NV12→I420 on CPU). | Unify in `AndroidAhbTextureSink` with `reader_gen` and no `glGet*`; reuse `AMediaCodec` → `AImageReader` decoding for SRT H.264/HEVC; pass `VIDEO_FORMAT_NV12` directly in `android-uvc.cpp`. | One zero-copy sink for camera, screen, browser, hardware video, and SRT; no `sws_scale` for UVC NV12. |
| **5** | **Multiple `VirtualDisplay` instances and Base64 WebRTC audio** (4 guests = 4 `VirtualDisplay` + 12 surfaces + 50 Base64 allocations/s per guest in `PageAudioBridge`). | Use **Atlas 2×2** with one `VirtualDisplay` and UV sub-sources in `android-browser.cpp`; migrate `PageAudioBridge` from Base64 `@JavascriptInterface` to binary `TYPE_ARRAY_BUFFER` through `WebViewCompat`. | −75 % SurfaceFlinger/VRAM uploads in 4-guest calls and zero GC for web audio. |
| **6** | **Thermal Tier 3 emergencies and 5 clock commands A/V** (reducing only bitrate at 1080p creates artifacts; `android-hw-video` slow motion and `android-srt` use `os_gettime_ns()` independently of PTS). | Pixel-rate thermal governor (Tier 2: Bokeh at 1/4 scale + 720p screen; Tier 3: decimate 60→30 FPS or downscale stream IDR); unify `AndroidSyncClock` with PTS/PLL anchoring and `AudioTimestamp` for screen audio. | Stable streams under extreme heat and <15 ms lip sync, even in Replay 0.5× and SRT. |

---

## 6. Remediation Status (Sprints 5 and 6 Applied)

## 6. Remediation Status (Sprints 5 and 6 Applied)

- **Sprint 5 — 100% closed:**
  - **P0-1 (closed):** `OpenBackupRestoreDialog` migrated to lambdas capturing only by value (`QPointer`, `QString`) plus `BusyCloseGuard`, which blocks close/Back while backup or restore is running.
  - **P0-2 (closed):** `start_codec()` in `android-encoders.cpp` calls `reset_codec()` on the three error paths (`color_format`, `configure`, `start`).
  - **P1-1 (closed):** `BrowserSourceManager` migrated to `ConcurrentHashMap` and `volatile boolean surfaceZeroCopy`.
  - **P1-2 (closed):** `android_browser_shutdown()` drains `clear_pending()` and `destroy_gl_resources()` for all instances before deleting the OES program; `img_cache` is limited to `<= 4`.
  - **P1-3 (closed):** `obs_android_iso_stop()` releases `g_iso_mutex` before parallel draining, using nonblocking `g_iso_stopping`; all detached threads in `android-tools.cpp` honor `androidFrontendClosing`.
  - **P1-4 (Partial / Improved):** The initial thermal factor is applied when starting `start_codec_surface()` and reported in `obs_android_encoder_stats()`.
  - **P1-5 (closed):** `BrowserSourceManager.interact()` displays only the host (no tokens) and has a Back button; `WebRemoteServer` warns about unavailable Wi-Fi (`127.0.0.1`), plaintext local HTTP, and confirms LAN disabling with a Toast; backup restore explicitly warns about redacted keys.
  - **P1-6 (closed):** `README.md`, `docs/ARQUITECTURA.md`, `docs/DEPENDENCIAS.md`, and `docs/LICENCIAS.md` aligned with the current implementation.
- **Sprint 6 — TRIZ quick wins and UX/accessibility polish applied:**
  - **TRIZ #3/#4:** `android-uvc.cpp` passes `VIDEO_FORMAT_NV12` directly to `libobs` (zero CPU `sws_scale`); `BgSegmenterManager` enables `Delegate.GPU` with automatic CPU fallback; and `obs-session.cpp` limits WebRemote view copies to about 6 FPS and 2,5 s of inactivity.
  - **UX/accessibility:** Corrected accents in SRT/mobile/WebRemote/QtObsActivity, removed technical jargon (`≥48dp`, `GPU zero-copy`, `JNI Bridge`, `dlopen()`), added a real microphone indicator in Director Deck (`NO MICROPHONE` when there is no source), added horizontal QR layout with `ScrollView` in `QtObsActivity`, bounded eight dialogs to screen size, enlarged touch targets in web docks and the mobile bar, and added counters/empty states in ISO, Replay, Pro Audio, Backup, and Director Deck.
- **Sprint 7 — Future roadmap (v3):**
  - Extract shared `AndroidAhbTextureSink` + `JniAttachGuard`; split `android-tools.cpp` into thematic modules; use GPU `HardwareRenderer` for `LiveGraphicsManager`; pass RGBA directly in `encode_texture2` with a sticky EGL context; use Atlas WebRTC 2×2 and binary audio `WebMessage`; and add `AndroidSyncClock` plus a pixel-rate thermal governor in Tier 3.

## Later review — November 30, 2026

This report preserves the historical diagnostics and closures from November 26–27. The November 30 round specifically reopened the P1-3 guarantee: ISO resources were moved outside the mutex, and checking `androidFrontendClosing` did not wait for the worker to finish. Later remediation added an ISO/replay operation barrier and protects frontend switching while work is pending. Persistence and documentation were also corrected after Flutter became the default frontend. See the [audit](audits/2026-11-30/goldfish_review_report.md) and [changes and tests](audits/2026-11-30/remediacion.md); their results are not retroactively attributed to this report.
