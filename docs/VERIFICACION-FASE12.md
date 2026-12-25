# Program monitor in Web Remote, streaming graphics (Scoreboard / Lower Third / Timer / Bible), vertical scene manager, floating button, and persistence: Phase 12 verification

November 24, 2026; Samsung SM-S931B (`RFCY71VX7YV`, Adreno 830, Android 17 / API 37, SELinux `Enforcing`).
- Archived APK: `artifacts/phase12/obs-android-phase12-arm64-debug.apk` (87.062.413 bytes / 83,03 MB), SHA256 `B4975165768E130476AD08FC1AE904D90E2F2162ED08821364783DFF1CF35DC7`.
- Frontend/renderer patch: `patches/obs-studio/0011-android-phase12.patch` (10 files in `out/src/obs-studio`).

The artifact inventory in this report corresponds to the archived Phase 12 build. The current APK does not include the NDI and Live2D Cubism Core runtimes.

## Implemented capabilities

### 1. Live Program monitor in Web Remote (no emojis)
- `android/app/src/main/cpp/obs-session.cpp` and `WebRemoteServer.java`:
  - New endpoint `GET /api/program.jpg`: on-demand capture of the Program output using `obs_add_raw_video_callback` (`480×270`, `VIDEO_FORMAT_RGBA`), converted to JPEG and refreshed in the browser at about 3 FPS (with *Pause View / Resume View* buttons).
  - Clean, professional web interface with **0 emojis** across all Java, C++, and HTML files.
  - Endpoints `GET/POST /api/graphics`, `GET /api/bible/books`, and `GET /api/bible/search?q=...` let users control the Scoreboard, Lower Third, Timer, Bible, and vertical scenes live from any browser.

### 2. Four new native streaming sources with live controls
- `android/app/src/main/cpp/android-graphics.h`, `android-graphics.cpp`, `LiveGraphicsManager.java` and `BibleDatabase.java`:
  - **Sports Scoreboard (`android_scoreboard_source`)**: home/away teams, colors, `+1/-1` scores, period, tournament label, and match clock (start/pause/restart).
  - **Lower Third / Banner (`android_lowerthird_source`)**: upper label, title, subtitle, 9 visual styles, smooth entrance/exit animation, show/hide controls, and saved presets.
  - **Timer / Stopwatch (`android_timer_source`)**: countdown or count-up mode, progress bar, label, completion message, and start/pause/restart/+1 min/-1 min controls.
  - **Bible (`android_bible_source`)**: a complete Spanish-language database available fully offline (`assets/bible/rv1909.tsv`, 66 books, 31.102 Reina-Valera verses), book/chapter/verse-range selectors, previous/next navigation, and search by keyword or citation.
  - State is persisted in `files/obs-studio/android-graphics.json` and synchronized across OBS source properties, **4 independent OBS dock panels** (`Panels → Control: Scoreboard / Control: Lower Third / Control: Timer / Control: Bible`) with **24 styles total (5 Scoreboard, 9 Lower Third, 5 Timer, and 5 Bible)**, the **Tools → Graphics Control** dialog, and **Web Remote**.

### 3. USB audio, USB (UVC) cameras, camera quality, persistent positioning, Undo button, and touch-friendly panels
- **USB audio (`AudioCaptureController.java`, `CaptureService.java`, `android-sources.cpp`)**: Expanded enumeration of external inputs (`USB_DEVICE`, `USB_HEADSET`, `USB_ACCESSORY`, `LINE_ANALOG/DIGITAL`, `HDMI`, `AUX_LINE`); automatic preference for a connected USB interface as the default device; native sample-rate negotiation (`48/44.1/32–96 kHz` with automatic resampling in `libobs`); and hot reconnection through `AudioDeviceCallback`.
- **UVC USB camera (`UsbUvcController.java`, `android-uvc.cpp`)**: Java forcibly claims `USB_CLASS_VIDEO` interfaces before `usbdevfs`; UVC 1.1 negotiation (`34`/`26` bytes); selection of the smallest compatible `alt-setting` for `dwMaxPayloadTransferSize`, with automatic fallback on `ENOSPC`; support for `MJPEG` + `YUY2` + `NV12`; and corrected `ISO`/`BULK` framing.
- **Selectable camera quality (`CameraController.java`, `UsbUvcController.java`, `android-sources.cpp`)**: `cam_quality` selector (`480p`, `720p`, `1080p`, `1440p/4K` for the integrated camera; `480p`/`720p`/`1080p` for UVC).
- **Persistent camera position and size (`android-sources.cpp`)**: `auto_fit_enum_items()` preserves any position, scale, or custom bounds configured by the user when the app restarts.
- **Undo button and touch panel resizing (`frontend/utility/android-tools.cpp`)**: **Undo** button added directly below **Settings** in the Controls dock (bound to `actionMainUndo`); `QMainWindow::separator` / `QSplitter::handle` narrowed to `7px` for a cleaner, more compact appearance; panels automatically unlocked; and `centralWidget->setMinimumHeight(165)` prevents lower docks from squeezing the canvas.

### 4. Program/preview stability (Normal and Studio Mode), color/exposure correction, and team logos in the Scoreboard
- **Stable Program and preview during resizing (`display-helpers.hpp`, `OBSQTDisplay.hpp/cpp`, `OBSBasic_Preview.cpp`, `OBSBasic_StudioMode.cpp`)**:
  - `GetScaleAndCenterPos()` enforces safe limits (`baseCX/CY >= 1`, `windowCX/CY >= 16`) to prevent negative or collapsed scaling when panels are resized.
  - `OBSQTDisplay` implements `resizeGL()`, explicitly applies `glViewport(0, 0, fbW, fbH)` in `paintGL()`, synchronizes `obs_display_resize()` when dimensions change, and maintains a centered aspect ratio when an old-size AHB frame arrives during resizing.
  - `OBSBasic::RenderMain` and `OBSBasic::RenderProgram` recalculate the centered framing every frame from the actual `obs_display_size()` dimensions (with a compact `4px` margin). In Studio Mode, `programOptions->setMaximumWidth(138)` is used so the preview and Program retain usable horizontal screen space.
- **Correction for overexposed camera and Program images (`CameraController.java`, `libobs-opengl/gl-android-egl.c`)**:
  - `CameraController.java`: Android Camera2 `YUV_420_888` frames use full-range `VIDEO_RANGE_FULL` (`0..255`) by default, using limited range only when `DataSpace.getRange()` explicitly reports `RANGE_LIMITED` (preventing the +16,4 % stretch that clipped highlights to white).
  - `gl-android-egl.c`: `device_present()` temporarily disables `GL_FRAMEBUFFER_SRGB` during `glBlitFramebuffer` from the sRGB pbuffer to the linear `AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM` FBO, removing the double gamma curve in the preview and Program.
- **Team logos in the Sports Scoreboard (`LiveGraphicsManager.java`, `android-graphics.cpp`, `android-tools.cpp`)**:
  - New `home_logo` / `away_logo` source properties and **Home Logo...**, **Away Logo...**, and **Remove Logos** buttons in the **Control: Scoreboard** dock; persisted in `android-graphics.json` and rendered using a `Bitmap` cache with centered aspect ratio in all **5 layouts**.
- **Stability of the `Control: Lower Third` and `Control: Bible` panels (`frontend/utility/android-tools.cpp`)**:
  - `DockScrollArea` container locks the width to the viewport (`ScrollBarAlwaysOff` horizontally); `QComboBox` widgets are constrained (`AdjustToMinimumContentsLengthWithIcon`, `setMaxVisibleItems(8)`, `combobox-popup: 0`); and docks are attached to the right-hand area by default (`setFloating(false)`) instead of opening as floating Android windows.
  - In **Control: Bible**, `QLabel(wordWrap)` was replaced with a read-only `QPlainTextEdit` of fixed height (`74px`) to prevent horizontal expansion when changing verses, alongside a compact `C:`/`V:`/`to:` grid and a fixed-height results list (`120px`).
  - In **Control: Lower Third**, buttons were rearranged into a 2×2 grid, and the preset list now has a fixed height (`112px`), differential synchronization (preserving selection), and double-tap launching.
- **Two-finger pinch-to-scale and drag in Preview (`OBSBasicPreview.hpp`, `OBSBasicPreview.cpp`)**:
  - Native `QTouchEvent` support (`Qt::WA_AcceptTouchEvents`) provides a two-finger pinch gesture to scale and simultaneously move the selected source (or automatically select the source beneath the fingers). It supports both scale-based sources (`OBS_BOUNDS_NONE`) and bounds (`OBS_BOUNDS_*`), stays centered without jumps when a finger is lifted, fully supports **Undo / Redo**, and expands corner touch targets (`HANDLE_SEL_RADIUS = 18.0f`).

### 5. Multistreaming and linked vertical (9:16) scene manager
- `android/app/src/main/cpp/android-multistream.h`, `android-multistream.cpp` and `frontend/utility/android-tools.cpp`:
  - Each **RTMP Multistreaming** destination can stream either the **horizontal Program (16:9)** or the **vertical canvas (9:16)** (`obs_android_multistream_start_target_ex`).
  - New **Vertical Scene Manager** tab: create dedicated vertical scenes (`[V] ...`), duplicate the current main scene, enable 9:16 mode, delete scenes, and **link each main scene to its corresponding vertical scene** (switch automatically on `OBS_FRONTEND_EVENT_SCENE_CHANGED`).

### 6. Floating scene button outside the app (`SYSTEM_ALERT_WINDOW`)
- `android/app/src/main/java/org/obsandroid/port/FloatingSceneOverlay.java` and `AndroidManifest.xml`:
  - Enable it from **Tools → Floating Scene Button (Enable / Disable)**.
  - A draggable `OBS` pill appears automatically when OBS goes to the background and hides when OBS returns to the foreground.
  - Tapping it opens a one-tap scene selector, `LIVE / RECORDING` status, and quick controls (`Go Live`, `Record`, `Lower Third`, `Open OBS`).

### 7. Reliable settings persistence on exit and relaunch
- `QtObsActivity.java`, `obs-session.cpp` and `frontend/utility/android-tools.cpp`:
  - `SaveAllObsStateOnGuiThread()` runs `obs_frontend_save()`, `SaveProject()`, `SaveService()`, and `config_save_safe()` for `basic.ini`, `global.ini`, and `user.ini` (setting `FirstRun=false`).
  - Called automatically from `onPause()`, `onStop()`, and `onDestroy()` (before process shutdown), when changing scenes/profiles/collections, and through periodic autosave every 15 seconds. Also persists `android-multistream.json` and `android-graphics.json`.

### 8. News Lower Third layouts, GPU Shape Mask filter, SRT source/output (Wi-Fi / 4G-5G), integrated `libndi.so`, GPU meter, stability, and recordings folder
- **4 News layouts for Lower Third (`LiveGraphicsManager.java`, `android-graphics.cpp`, `android-tools.cpp`, `WebRemoteServer.java`)**: added *CNN / Breaking News*, *24h Double-Band News (with live HH:MM clock)*, *Editorial / Studio News*, and *Red Alert News (Ticker)* (9 styles total).
- **Native GPU `Shape Mask (Circle / Rounded / PIP)` filter (`android_shape_mask_filter` in `android-graphics.cpp`)**: GLES 3.2 shader with 6 shapes (*Perfect Circle*, *Oval*, *Rounded Rectangle*, *Diamond*, *Soft Vignette*, *PIP Diagonal Crop*), scaling, corner rounding, edge smoothing, X/Y offset, inversion, and optional colored border (in addition to the native `Image Mask/Blend` filter from `obs-filters`).
- **SRT source and output in Tools (`android-srt.cpp`, `libsrt.a` Haivision SRT v1.5.4 + MbedTLS + FFmpeg MPEG-TS)**:
  - **SRT source (`android_srt_source`)**: *Caller* mode (Wi-Fi and 4G/5G mobile data) and *Listener* mode (local port), optional AES encryption, stream ID, audio + video, and automatic reconnection.
  - **Tools → `SRT Output (Wi-Fi / Mobile Data)...` (`android_srt_output`)**: uses OBS MediaCodec H.264 + AAC hardware encoders in `1316`-byte MPEG-TS packets (`7×188`); *Caller* and *Listener* modes; automatic discovery of local IPs (Wi-Fi, Hotspot, USB/Ethernet, VPN, mobile data); persistence in `android-srt-output.json`; and live telemetry (kbps, RTT ms, lost/retransmitted packets).
- **Integrated NDI runtime (`libndi.so`)**: packaged ARM64 `libndi.so` (5,46 MB, aligned to 16 KB `0x4000`) from `TC-STUDIO-main` directly in `lib/arm64-v8a/libndi.so` so the **NDI™ Source** works immediately.
- **GPU meter alongside CPU (`OBSBasicStatusBar.cpp`)**: reads `/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage` (verified on Adreno 830 under SELinux Enforcing, with Mali/Exynos fallback and OBS render time) and displays `CPU: X.X% | GPU: XX%` in the status bar.
- **Crash fixes (`CaptureService.java`, `QtObsActivity.java`, `android-sources.cpp`, `android-ndi.cpp`, `OBSQTDisplay.hpp/cpp`)**:
  - Fixed the `FORTIFY: pthread_mutex_lock called on a destroyed mutex` crash by using `obs_source_get_ref`/`obs_source_release` reference counting outside `source_mutex` for camera, screen, UVC, audio, and NDI frame delivery, as well as `std::atomic<bool> destroying` and `QPointer<OBSQTDisplay>` in presentation callbacks.
  - Fixed the `CaptureService` ANR (`waited 30001ms / 115580ms`) by moving all blocking stops (`camera/microphone/screen/uvc.stop()`) to the background executor (`OBS-CaptureStop`), avoiding `CaptureService` startup when `enabled=false` with no active captures, and unregistering `AudioDeviceCallback` in `onDestroy()`.
- **Visible recordings folder (`QtObsActivity.java`, `android-tools.cpp`)**: default path and automatic migration from root/internal paths to `/storage/emulated/0/Movies/OBS Studio`, with automatic publication through `MediaStore.Video.Media` (if restricted storage prevents direct writes) and immediate indexing via `MediaScannerConnection.scanFile()` for instant visibility in Gallery and My Files.

## Verified evidence
- **16 KB ELF alignment (`0x4000`)**: **29/29** packaged `.so` libraries are aligned (including `libndi.so` and `libobs-android-jni.so` with `libsrt.a`, `unaligned: 0`).
- **Packaged assets**: `assets/bible/rv1909.tsv` (4.189.403 bytes, 31.102 verses) and `assets/vtuber/live2dcubismcore.min.js` (150.389 bytes) are present in the APK.
- **No emojis**: Unicode scan across all Java/C++/HTML confirmed `EMOJIS_REMAINING=0`.
- **Reproducibility**: `upstream/obs-studio` is clean (`git status --porcelain` empty); `patches/obs-studio/0011-android-phase12.patch` and `android/source-manifest.json` were updated.
