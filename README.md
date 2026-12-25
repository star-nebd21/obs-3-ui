# Native OBS Studio for Android (ARM64)

An experimental native Android ARM64 port of the **complete original `libobs` engine**, with a graphics backend adapted to **EGL / OpenGL ES 3.2**, the default **Flutter mobile Studio** frontend, a switchable full **Qt 6.9.3** interface, **simultaneous 9:16 vertical studio**, **Zero-Copy GPU media decoding (`AMediaCodec → AHardwareBuffer → OES`)**, a native **Rust + ARM NEON** core, and live-production plugins.

- **Pinned upstream base:** [`obsproject/obs-studio`](https://github.com/obsproject/obs-studio/tree/0c790bd0151fb9f574867e025ecf57e6eedc58e2) (`0c790bd0151fb9f574867e025ecf57e6eedc58e2`, observed November 23, 2026). The official checkout remains untouched in `upstream/`; a reproducible series of **51 patches** (`0001`–`0051`, 171 verified inputs) is applied to `out/src/obs-studio`.
- **This is not an official OBS Project release.** It requires Android ARM64 with EGL / GLES 3.2 support.

---

## Notable Recent Updates

- **Simultaneous 9:16 vertical studio (Flutter and Qt):** independent vertical scenes (`720×1280` / `1080×1920`), **Program copy**, touch editor with pinch/drag and **3D Perspective**, automatic **Links** to horizontal scenes (with synchronized transitions and **Downstream Keys**), full-screen 9:16 preview (including the first frame from local sources before streaming), simultaneous streaming, recording, and **Backtrack** (15–120 s).
- **Flutter vertical main canvas (`1080×1920`):** the main preview texture dynamically adapts its aspect ratio when `baseW × baseH` changes at runtime, preventing distortion in vertical configurations.
- **Zero-Copy GPU media playback (`0048`–`0051`):**
  - `AMediaCodec → AImageReader (AHardwareBuffer) → EGLImageKHR → GL_TEXTURE_EXTERNAL_OES` pipeline with exact Codec2 cropping (`AMEDIAFORMAT_KEY_DISPLAY_CROP`) and automatic fallback to ByteBuffer NV12 and FFmpeg software decoding.
  - **Automatic rotation (`0° / 90° / 180° / 270°`)** for videos recorded vertically on a phone (`displaymatrix`).
  - **8-bit VP8/VP9 WebM alpha transparency** in the native FFmpeg path, without requiring `libvpx`.
  - Seeking while paused, continuous looping at up to 30 FPS without freezing, and support for **RTMP / RTSP** network sources.
- **Thermal efficiency, idle behavior, and Rust / ARM NEON core:**
  - Background pauses (Flutter and Qt, `~4,4 %` idle CPU), a 30 Hz refresh cap for GeckoView panels, **black-screen / Safe Live mode**, notifications, and an optional thermal governor (`ADPF` + `android_thermal_bitrate`).
  - Native **Rust (`#![no_std]`, fat LTO + ARM64 NEON)** core with `36` exported functions: `bitstream` (Annex-B H.264/HEVC SPS/VPS/IDR), `usb_proto` (UVC ISO/Bulk descriptors and payloads + PTP/MJPEG), `audio_dsp` (decimation/VAD, LocalVocal 16 kHz + HTML alpha NEON), `net_proto` (iterative VMC/OSC UDP + Euler head tracking, RFC 6455 WS + constant-time comparison, PTZ VISCA/Pelco-D), `ringbuf`, `srtla_native`, `voice_modulator`, `ws_codec`, and SIMD paths in `audio-levels` / `media`.
- **Mobile plugins and automation (`-WithMobilePlugins`):** automatic Director (Advanced Scene Switcher in Qt + A/B switching in Flutter), **Voice Director** (2 microphones), **native MIDI**, **LocalVocal · local Whisper captions**, **custom GPU Shader filter**, **audio monitor (AAudio)**, **SRTLA v2** (experimental Wi-Fi + mobile-data bonding), **OMT**, **Waveform 1.9.1**, and **HTML Source 0.1.0**.
- **GeckoView browser panels and Multichat:** custom panels shared between Flutter and Qt with reliable touch-keyboard support; **Multichat** combines up to 6 channels (YouTube, Twitch, Kick) in 10 layouts, and **floating game chat** uses a transparent click-through overlay.

---

## Two Interfaces on the Same `libobs` Engine

The APK opens **Flutter mobile Studio** by default from `LauncherActivity`. The top bar lets users switch to the full **Qt 6.9.3** frontend (the session restarts, and switching is blocked while outputs or exports are active):

| Capability | Flutter mobile Studio | Full Qt 6.9.3 |
|---|---|---|
| Scenes, sources, filters, collections, profiles, and Studio Mode (`CUT/TR`) | Yes (one-handed touch + templates) | Yes (full desktop-style UI) |
| **9:16 vertical studio** (scenes, links, touch editor, streaming/recording/Backtrack) | Yes (**Vertical** tab) | Yes (**Tools → Live Production**) |
| **Browser panels (GeckoView)** and **Multichat** (up to 6 channels) | Yes (**Panels** tab) | Yes (docks shared with Flutter) |
| **Touch cropping without keyboard or mouse** (`±1 / ±10 px` with preview) | Yes | Yes |
| **Mobile plugins** (A/B and voice Director, MIDI, LocalVocal, Shader, AAudio monitor, SRTLA) | Yes (**Plugins** panel) | Yes (includes Advanced Scene Switcher macros and OMT Output) |
| **Downstream Keys (DSK)**, animated graphics, VTuber, AI background removal, Replay, ISO, and Multistream | Yes (integrated controls) | Yes (full **Tools** menu) |

---

## Live-Production Feature Catalog

### Production, Graphics, and VTuber
- **Director Deck and Safe Live mode:** one-touch switcher (Program / Previous / Transition / Replay / Title / Mute), touch lock for long events, and **black-screen** mode (dims the display and suspends the preview without stopping the stream).
- **Integrated video plugins (ARM64 / GLES 3.2):** `obs-composite-blur` (Gaussian/Kawase/Tilt-Shift/Pixelate), `obs-source-clone`, `obs-downstream-keyer` (always-on-top DSK), `obs-advanced-masks`, `obs-stroke-glow-shadow`, `Waveform 1.9.1`, `HTML Source 0.1.0`, `Move Transition`, and optional `OMT` (`-WithOmt`) and `Advanced Scene Switcher` (`-WithSceneSwitcher` / `-WithMobilePlugins`) modules.
- **Advanced title and graphics generator:** 30 FPS GPU engine with 8 templates, 7 entrance animations, 4 exit animations, shimmer, ticker, sports scoreboard, lower third, stopwatch/timer, offline RV1909 Bible, and **date, time, and weather** (Open-Meteo, 6 layouts).
- **VTuber Pro v2:** zero-copy WebGL capture (`HardwareBuffer` side-by-side alpha packing without `glReadPixels`), local face tracking with **MediaPipe Face Landmarker (52 ARKit Blendshapes)** and **Hand Landmarker (2 hands + fingers)**, `.vrma` animations, Live2D toggles (`.cdi3.json`), `.veadomini` states, **Inochi2D (`.inp`/`.inx`)** puppets, **VMC** protocol (`UDP :39539`), and **VTube Studio WebSocket (`:8001`)**.
- **WebRTC calls and guests:** one-tap room setup (QR / WhatsApp with transparency) or individual guests, with zero-copy GPU capture and automatic layouts (`Full Screen`, `Side by Side`, `2×2`, `PIP`).

### Capture, Cameras, audio, and color
- **Zero-Copy camera and screen capture:** simultaneous independent Android cameras (`Camera2 → AHardwareBuffer`), **USB UVC capture** with direct NV12 delivery to `libobs` and mode/FPS selection, and **Android screen capture** with per-session authorization.
- **AI background removal / Bokeh:** GPU filter using the MediaPipe GPU Delegate and asynchronous double PBO, applicable to any video source.
- **Audio and voice:** Pro Audio (clean chain in one tap), **Voice Modulator** (Rust core), **LocalVocal** (local Whisper transcription), **audio monitor (AAudio)**, and **color wheels (LGG)**.
- **PTZ control:** VISCA over IP (UDP/TCP), ONVIF Profile S (SOAP + WS-Discovery), Pelco-D, and native support for **PlayStation DualShock 4 / DualSense** controllers (Bluetooth/USB).

### Recording, Replay, and Network Outputs
- **Simultaneous dual streaming and Multistream:** RTMP/RTMPS (H.264 / HEVC / AV1 via MediaCodec Surface, `android_cpu_h264`, `obs_x264`, AAC 128–320 kbps), **SRT** (Caller/Listener), **SRTLA v2** (Wi-Fi + mobile-data bonding), **RIST**, **NDI** (mDNS input and RGBA/audio output with an importable ARM64 runtime), **OMT**, and **HDMI / Miracast** output.
- **ISO recording and 2×2 mosaic:** up to 4 independent MP4 tracks with shared AAC, or 2×2 mosaic mode using a single GPU encoder (asynchronous finalization).
- **Instant Replay and 9:16 Backtrack:** ring buffer of up to 60 s (15–120 s in vertical mode), with asynchronous MP4 export and slow-motion camera playback.
- **Web remote control and backups:** local web server with QR on port `4455` (ephemeral per-session token) and `.zip` backup/restore with automatic redaction of RTMP/SRT/PTZ keys.

---

## Verified Thermal Performance (Samsung SM-S931B)

Real measurements over **600 seconds (10 minutes)** of simultaneous **horizontal `1920×1080 @ 30 FPS (6000 kbps)`** and **vertical `720×1280 @ 30 FPS (3500 kbps)`** streams to local RTMP receivers, using looping multimedia scenes and a visible Facebook browser panel (`org.obsandroid.port.egmtest`, without credentials):

| Stage (18/12/2026) | `test_main` CPU | Average / peak render | Battery start → end (max) | SKIN surface | Max thermal level | H / V frames (600 s) | Dropped / discarded |
|---|---:|---:|---|---|---:|---:|---:|
| Initial software baseline | `~133 %` | `6,52 ms` | `36,9 → 40,0 °C` (+3,1) | `38,0 → 40,6 °C` | `1` *(at 6m58s)* | `18.000 / 18.000` | `0` |
| ByteBuffer `AMediaCodec` (`0048`) | `86,64 %` | `7,52 / 9,84 ms` | `41,3 → 41,5 °C` (42,4) | `41,2 → 41,2 °C` | `2` | `18.000 / 18.000` | `0` |
| Zero-Copy OES (`0049`) | `68,02 %` | `3,19 / 4,96 ms` | `39,4 → 40,7 °C` (40,7) | `40,2 → 40,4 °C` | `1` | `18.000 / 18.000` | `0` |
| **OES + rotation + WebM alpha (`0050`–`0051`)** | **`56,73 %`** | **`2,11 / 2,63 ms`** | **`37,0 → 37,9 °C` (37,9)** | **`37,9 → 38,0 °C`** | **`0`** | **`18.000 / 18.000`** | **`0`** *(max gap `34 ms`)* |

> *Methodological note:* The final run (`0050`–`0051`) started with a cooler battery (`37,0 °C` versus `39,4 °C` for `0049`), which affects the thermal ceiling. In the thread profile (`t=590 s`), `obs_graphics_thread` dropped to **`6,0 %`**, and the two `mp_media_thread` decoders to **`1,7 % + 1,8 %`**. The isolated multimedia test passed **56/56** checks (9:16 rotation, filters, pause/seek, VP9 WebM alpha, RTMP/RTSP, Flutter and Qt keyboard input). See the full details in [HANDOFF-GEMINI-2026-12-18.md](docs/HANDOFF-GEMINI-2026-12-18.md) and [VERIFICACION-MULTIMEDIA-2026-12-18.md](docs/VERIFICACION-MULTIMEDIA-2026-12-18.md).

---

## Build and Test

### Requirements
- Git, **Android SDK 36**, **NDK `29.0.14206865`**, and **JDK 21** (on Windows, `JAVA_HOME` can point to Android Studio's JBR), Ninja, Gradle `8.13`, **Flutter 3.44.4 / Dart 3.12.2** (pinned revision `ad70ec4617166f1c38e5d2bfd388af71fda14f06`), and Rust (`aarch64-linux-android`) for the native core.
- **Qt 6.9.3** for Android ARM64 and host MinGW in `tools/qt6/6.9.3/android_arm64_v8a` and `tools/qt6/6.9.3/mingw_64`.
- CMake `3.30.8` is downloaded and verified with SHA-256 by `bootstrap-tools.ps1`. Exact versions are pinned in `source-lock.json` and `dependencies-lock.json` (see [dependencies](docs/DEPENDENCIAS.md)).

### Full build (PowerShell)
```powershell
& .\scripts\fetch-source.ps1
& .\scripts\bootstrap-tools.ps1
& .\scripts\build-dependencies.ps1
& .\scripts\build-stream-dependencies.ps1
& .\scripts\build-frontend-dependencies.ps1
& .\scripts\build-srt.ps1
& .\scripts\build-rist.ps1
& .\scripts\build-vlc-dependencies.ps1
& .\scripts\prepare-source.ps1
& .\scripts\build-libobs.ps1 -Frontend

# Standard APK (add -WithMobilePlugins for OMT + Advanced Scene Switcher + Whisper)
& .\scripts\build-apk.ps1
# Isolated test APK (package org.obsandroid.port.egmtest; leaves the main app untouched):
# & .\scripts\build-apk.ps1 -RegressionApp -WithMobilePlugins
# Release build (R8/ProGuard + signing through environment variables):
# & .\scripts\build-apk.ps1 -BuildType Release
```

### Patch and test verification
```powershell
# 1) Verify all 51 OBS patches and 171 manifest entries (zero drift)
python scripts/verify-patch-manifest.py --local-source upstream/obs-studio --check-local-tree out/src/obs-studio

# 2) Flutter analysis and unit tests (25 tests)
Push-Location flutter_ui; dart analyze lib test; flutter test --no-pub -r expanded; Pop-Location

# 3) Isolated device tests (against org.obsandroid.port.egmtest)
& .\scripts\test-egm-device.ps1 -Serial '<serial ADB>'
python scripts/test-media-preview-device.py --serial '<serial ADB>' --out out/media-check --rtmp --rtsp
python scripts/test-thermal-dual-output.py --serial '<serial ADB>' --seconds 180 `
  --h-port 19753 --v-port 19754 --chat-port 19755 --auto-start-streams --out out/thermal-check
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`. To install it without losing local data, run `adb -s '<serial>' install -r <apk>`, then launch `org.obsandroid.port/.LauncherActivity`.

---

## OMT and Network Operation

- **OMT (`-WithOmt` / `-WithMobilePlugins`):** Requires the .NET 8 SDK (`& .\scripts\build-omt.ps1`). Receive video through **OMT Source** (`omt://IP:port`, TCP 6400 by default); send from **Tools → OMT Output Settings** in Qt (supports direct addresses and `DiscoveryServer` in `files/omt/settings.xml`).
- **SRT / SRTLA:** On mobile data, use **Caller** (CGNAT often blocks **Listener**). **SRTLA v2** requests Wi-Fi and mobile data simultaneously to a compatible receiver that forwards traffic to an SRT server.
- **NDI:** Requires a network with mDNS (UDP 5353) and importing the ARM64 runtime through the app. To stream Program, the runtime must include `NDIlib_send_create`, `NDIlib_send_send_video_v2`, and `NDIlib_send_send_audio_v2`.
- **Web Remote Control:** **Tools → Outputs and Network → Web Remote Control (QR)…** on TCP port `4455`, with an ephemeral per-session token (use a trusted Wi-Fi network).

---

## Documentation

- [Complete documentation index](docs/README.md)
- [Current architecture and glossary](docs/ARQUITECTURA.md) · [dependencies and commands](docs/DEPENDENCIAS.md) · [licenses and distribution](docs/LICENCIAS.md)
- **Latest reports (December 2026):**
  - [10-minute thermal report, Zero-Copy OES, rotation, and current status](docs/HANDOFF-GEMINI-2026-12-18.md)
  - [Multimedia verification 56/56 (9:16 rotation, inactive preview, WebM alpha, RTMP/RTSP, and Qt)](docs/VERIFICACION-MULTIMEDIA-2026-12-18.md)
  - [Zero-Copy OES technical handoff and Flutter vertical canvas](docs/HANDOFF-CODEX-2026-12-18.md)
  - [Mobile plugins and automation (LocalVocal, MIDI, Director, Shader, audio monitor, SRTLA)](docs/PLUGINS-MOVILES-2026-12-17.md)
  - [9:16 vertical studio (Flutter and Qt)](docs/ESTUDIO-VERTICAL-2026-12-04.md)
  - [Multichat](docs/MULTICHAT.md) · [Waveform and HTML Source](docs/PLUGINS-WAVEFORM-HTML-SOURCE.md) · [Firefox GeckoView and idle behavior](docs/FIREFOX-Y-REPOSO.md) · [USB UVC camera](docs/CAMARA-USB-UVC-FPS-2026-12-15.md)
  - [Touch cropping](docs/VERIFICACION-RECORTE-TACTIL-2026-12-04.md) · [Scene templates](docs/PLANTILLAS-DE-ESCENAS.md) · [Shared Android/iOS foundation](docs/PLATAFORMAS-MOVILES.md) · [iOS probe](ios/README.md)
