# Independent screen audio, automatic landscape fitting, QR-code Web Remote, multistreaming / vertical 9:16, and VTuber (`.veadomini` / PNG / Live2D / VRM): Phase 11 verification

November 23, 2026; Samsung SM-S931B (`RFCY71VX7YV`, Adreno 830, Android 17 / API 37, SELinux `Enforcing`) connected over ADB Wi-Fi.
- Archived APK: `artifacts/phase11/obs-android-phase11-arm64-debug.apk` (96.127.041 bytes / 91,67 MB), SHA256 `18FDA322C0049AC25B0153F9D01D1EF4893AB1F95964C84FD028EB821DF81D10`.

## Implemented capabilities

### 1. Independent audio for `Screen (Android)` and automatic landscape fitting
- `android/app/src/main/cpp/android-sources.cpp`, `ScreenController.java`, `CaptureService.java`, `QtObsActivity.java`:
  - `android_screen` declares `OBS_SOURCE_ASYNC_VIDEO | OBS_SOURCE_AUDIO`, creating an independent channel in the **Audio Mixer** (`Screen (Android)`) with volume, mute, and filters separate from `Mic/Aux` and `Desktop Audio`.
  - `capture_audio` is enabled by default and can be toggled at runtime (`CaptureService.SCREEN_AUDIO`) without interrupting video capture.
  - The `auto_fit` (enabled by default) and `fit_mode` (*Fit without cropping* / *Fill landscape canvas*) properties for **`Screen (Android)`** and **`Camera (Android)`** apply `OBS_BOUNDS_SCALE_INNER` / `OBS_BOUNDS_SCALE_OUTER` to match the exact landscape Program canvas dimensions after any resolution or orientation change.
  - `CameraController.java` compensates for the actual display orientation in landscape (`computeDisplayRelativeRotation`) to keep the rear and front cameras upright.

### 2. Web Remote with native QR-code generator, link copying, and sharing
- `android/app/src/main/java/org/obsandroid/port/WebRemoteServer.java` and `QrCodeGenerator.java`:
  - An embedded HTTP/JSON server on port `4455` (`http://<IP-WiFi>:4455/?token=...`) provides a touch-friendly web interface in any browser for changing scenes, using Studio Mode transitions, starting/stopping streams and recordings, controlling source visibility, and accessing the full Audio Mixer.
  - A pure-Java ISO/IEC 18004 QR Code generator with no external dependencies (`QrCodeGenerator.java`).
  - Native dialog under **Tools → Web Remote (QR)...** with a scannable QR code, **Copy Link**, **Share Link** (`Intent.ACTION_SEND`), and **New QR** (token rotation).
- C++/Qt bridge in `frontend/utility/android-tools.cpp` and `obs-session.cpp` (`obs_android_register_remote_handlers`).

### 3. Simultaneous RTMP/RTMPS multistreaming and independent vertical 9:16 streaming
- `android/app/src/main/cpp/android-multistream.h`, `android-multistream.cpp` and `frontend/utility/android-tools.cpp`:
  - Available from **Tools → Multistreaming and Vertical (9:16)...**.
  - **RTMP/RTMPS multistreaming:** manage and save multiple destinations (`android-multistream.json`), and start or stop each destination individually or all destinations in parallel using `android_mediacodec_h264` + `android_mediacodec_aac` + `rtmp_output`.
  - **Independent vertical 9:16 streaming and recording:** creates a true secondary canvas using `obs_view_create()` + `obs_view_add2()` (`720×1280` or `1080×1920`), with options to follow the Program scene automatically or use a dedicated vertical scene, choose *Fill 9:16* or *Fit*, stream independently over RTMP/RTMPS, and record a vertical `.mp4` indexed in the Gallery.

### 4. VTuber source (`vtuber_source` — `.veadomini`, PNGTuber, Live2D, and 3D VRM with face tracking)
- `android/app/src/main/java/org/obsandroid/port/VeadominiParser.java`, `VtuberSourceManager.java`, `FaceTrackerManager.java`, `android/app/src/main/cpp/android-vtuber.cpp` and `android/app/src/main/assets/vtuber/index.html`:
  - **PNGTuber and `.veadomini` (Veadotube Mini):** a fully native `Bitmap`/`Canvas` engine (zero WebView latency and true RGBA transparency) supporting `.veadomini` v1.4 (ZIP + YAML), `.veadomini` v1.3c (GZIP/binary with embedded PNG/WebP), state/expression selection (`veadomini_state`), individual PNGs, bounce while speaking, automatic/facial blinking, and microphone-driven lip sync.
  - **3D VRM (`.vrm`):** an offline `Three.js` + `@pixiv/three-vrm` (MIT) engine with `android:usesCleartextTraffic="true"` in `AndroidManifest.xml`, direct GPU capture via `gl.readPixels` → `POST /vtuber-frame/<id>` (true RGBA transparency), three-point lighting and anisotropic filtering, a relaxed natural pose (arms down with subtle breathing), an animated wave (`hand_tracking`), SpringBone, and enhanced head tracking (`head_sensitivity`).
  - **Live2D (`.zip` / `.model3.json` / `.moc3`):** `live2dcubismcore.min.js` is integrated directly in `assets/vtuber/` with highest priority alongside `PixiJS` (mipmaps + anisotropic filtering) and `pixi-live2d-display` (Cubism 4) in a dedicated WebGL2 canvas (`#cl2d`). Relative paths are resolved by segments under `/vtuber-file/...`; greeting parameters are discovered automatically from `.cdi3.json` (`hand wave` / `hand wave toggle` + `ParamArm*`/`ParamHand*`); and the `beforeModelUpdate` hook provides enhanced face tracking, waving, blinking, breathing, physics, and live lip sync.
  - **Rendering quality and live tracking:** the `vt_quality` selector (**High 768p** by default, **Ultra HD 1024p** up to `1280×1280`, Standard 512p); `CameraController.java` + `FaceTrackerManager.java` with `STATISTICS_FACE_DETECT_MODE_FULL`; background front-camera tracking; a YUV hand-wave detector (`onFrontCameraYuv`); a UDP **VMC/OSC receiver on port `39539`**; and microphone RMS level (`getMicLevel`).

## Verified evidence

- **16 KB ELF alignment (`0x4000`)**: `llvm-readelf -l` confirmed that **28/28 packaged `.so` libraries** in the archived APK are aligned to `0x4000` (`unaligned: 0`).
- **Live verification on SM-S931B (`task-1686.log` and `logcat`):**
  - Web Remote server active on the LAN: `ObsWebRemote: Web Remote HTTP server listening on http://192.168.15.246:4455/?token=9A15E68C`.
  - Actual JSON response from `GET /api/state` returned `fps: 30.0`, `studioMode: true`, a list of scenes/sources, and **`Pantalla (Android)` listed as an independent Audio Mixer channel** alongside `Mic/Aux`, `Media`, and `NDI™ Source`.
  - `GET /` and `GET /vtuber/index.html` returned HTTP `200 OK`.
  - **Live visual verification of the VTuber Live2D Cubism 4 (`out/phase11/p11_live2d_ok.png`)**: the actual `ASUKA.zip` model (`Asuka.moc3` + `Asuka.4096/texture_00.png`) rendered at **30.00 FPS** with true RGBA transparency, face tracking, and the independent `Pantalla (Android)` audio meter active.
  - **Live visual verification of the 3D VRM VTuber (`out/phase11/p11_vrm_relaxed_pose.png`)**: the `.vrm` model in a relaxed natural pose, arms down, subtle breathing, and background front-camera face tracking.
- **Patch series and reproducibility:**
  - `patches/obs-studio/0001`–`0010` (`0009-android-phase11.patch` and `0010-android-picker-wildcard.patch`) applied cleanly to a clean clone of `upstream/obs-studio`.
  - `upstream/obs-studio` remains unchanged (`git status --porcelain` empty).
  - `android/source-manifest.json` was updated with **68 files** and verified by `scripts/prepare-source.ps1`.
