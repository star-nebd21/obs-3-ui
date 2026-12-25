# Complete Feature and Plugin Catalog

## 1. Project overview

This repository is an ARM64 Android port of OBS Studio with native `libobs`, an EGL/OpenGL ES 3.2 graphics backend, and two application frontends:

- **Flutter mobile Studio**: the default touch-first interface.
- **Qt 6.9.3 frontend**: the full desktop-style OBS interface adapted for Android.

Both frontends use the same native session and shared scene, profile, collection, audio, source, filter, output, and vertical-studio concepts. The current minimum Android level is API 29, with compile/target API 36 and the only supported ABI set to `arm64-v8a`.

## 2. Complete feature groups

| Feature group | Feature | Available behavior | Flutter | Qt | Notes / limitations |
|---|---|---|---|---|---|
| UI and session | Default Flutter launcher | `LauncherActivity` starts Flutter first | Yes | Switchable | Qt can be selected from the app controls |
| UI and session | Full Qt frontend | Runs native OBS Qt frontend in `QtObsActivity` | Shared engine | Yes | Interface switch is blocked during active streaming, recording, or export |
| UI and session | Shared collection/profile state | Scenes, audio, profiles, and collections persist across frontends | Yes | Yes | Flutter merges collection saves to preserve plugins it does not load |
| UI and session | Foreground capture service | Keeps camera, microphone, screen, and special sessions active | Yes | Yes | Uses Android foreground-service notification and supported service types |
| UI and session | Picture-in-picture | Separate monitoring PiP activity | Yes | Yes | Requires Android PiP support |
| UI and session | Safe interface switching | Switch process waits for old session shutdown and rejects active output changes | Yes | Yes | Uses isolated `:switch` process |
| Studio | Scenes and source layers | Add, remove, move, crop, scale, rotate, lock, hide, reorder, and duplicate layers | Yes | Yes | Touch and desktop controls differ |
| Studio | Scene collections | Create, rename, select, and persist collections | Yes | Yes | Blocked while outputs are active |
| Studio | Profiles | Stream/record settings and profile persistence | Limited UI | Full UI | Qt provides the complete OBS profile controls |
| Studio | Studio mode | Preview and Program workflow | Yes | Yes | CUT/TR behavior is available |
| Studio | Scene templates | Prebuilt scene setup patterns | Yes | Yes | Initial catalog includes common mobile production layouts |
| Studio | Source properties | Native and plugin-specific source settings | Yes | Yes | Some desktop-only properties are not implemented |
| Studio | Filters | Add, copy, move, enable/disable, and remove filters | Yes | Yes | Filter availability depends on the compiled plugin set |
| Studio | Audio mixer | Audio channels, levels, monitor routing, and mute controls | Yes | Yes | Channels 1–6 are associated with the collection |
| Studio | Touch crop editor | Pixel-level crop controls with ±1/±10 adjustments | Yes | Yes | Supports source preview and one-hand operation |
| Studio | 3D perspective | Applies a perspective transformation to the selected layer/source | Yes | Yes | Local layer effect |
| Studio | Stinger transitions | Media and stinger transition support | Yes | Yes | Availability depends on the compiled media modules |
| Studio | Move Transition | Animated source movement and transition controls | Yes | Yes | Included plugin |

## 3. Vertical 9:16 Studio

| Feature | Details | Status |
|---|---|---|
| Independent vertical canvas | Supports 720×1280 and 1080×1920 | Implemented |
| Horizontal-to-vertical copy | Copies Program layers into an isolated 9:16 scene | Implemented |
| Shared source properties | Reuses source settings/capture while canvas transform remains independent | Implemented |
| Independent transforms | Position, crop, scale, rotation, visibility, lock, and order remain per canvas | Implemented |
| Scene links | Assigns a vertical layout to a horizontal scene | Implemented |
| Follow Program | Uses the horizontal Program crop as the vertical output | Implemented |
| Keep previous vertical scene | Keeps the last active vertical layout when the horizontal scene changes | Implemented |
| Fixed output layout | Renders using a fixed vertical layout | Implemented |
| Image/blur background | Adds background output behind the vertical crop | Implemented |
| Vertical streaming | Starts a simultaneous 9:16 stream | Implemented |
| Vertical recording | Records an independent 9:16 output | Implemented |
| Backtrack ring buffer | Saves the previous 15–120 seconds as clips | Implemented |
| Zero-copy preview | Reuses GPU surfaces where supported | Implemented |
| Touch editor | Drag, pinch, crop, and proportional resize | Implemented in Flutter; Qt has touch-compatible controls |

## 4. Capture and Sources

| Source/capture | Details | Status |
|---|---|---|
| Android camera | Multiple Camera2 cameras with independent capture sessions | Implemented |
| Camera switching | Front/rear/USB/PTZ camera selection | Implemented for supported devices |
| Screen capture | MediaProjection/Android screen capture with authorization lifecycle | Implemented |
| USB UVC camera | NV12 direct capture, format/FPS selection, and UVC control | Implemented |
| USB PTP camera | Canon/Nikon/Sony-style PTP camera support | Implemented/experimental |
| Media playback | AMediaCodec/OES, ByteBuffer fallback, FFmpeg fallback | Implemented |
| MediaCodec zero-copy decode | `AMediaCodec -> AImageReader/AHardwareBuffer -> EGLImageKHR -> GL_TEXTURE_EXTERNAL_OES` | Implemented |
| video rotation | 0°, 90°, 180°, and 270° display matrix handling | Implemented |
| Seek/pause/loop | Playback pause, seek, and 30 FPS loop behavior | Implemented |
| Network media | RTMP/RTSP and standard media URL support | Implemented |
| Transparent WebM | VP8/VP9 alpha handling | Implemented |
| Browser/HTML | Firefox GeckoView-backed browser and HTML sources | Implemented |
| Multichat | Combined YouTube, Twitch, and Kick chat in one source | Implemented |
| Image source | Local image source | Implemented |
| Image slideshow | Image/slideshow source | Implemented |
| Color source | Solid-color source/background | Implemented |
| Text source | Native text source and generated graphics text | Implemented |
| VTuber | VRM/Live2D/PNGTuber source with tracking and animation | Implemented |
| NDI source/output | Runtime import and mDNS discovery | Optional/proprietary runtime |
| OMT source/output | Open Media Transport over LAN | Optional plugin |
| VLC source | LibVLC Android integration | Optional/compiled separately |
| RIST source/output | RIST transport | Implemented |
| SRT source/output | Caller/Listener support | Implemented |
| SRTLA source/output | Bonded Wi-Fi/mobile-data transport | Optional experimental |
| HDMI/Miracast | External display mirroring/output | Implemented/platform-dependent |

## 5. Graphics, Video, and Rendering

| Feature | Details | Status |
|---|---|---|
| EGL graphics | Android EGL context and surface management | Implemented |
| OpenGL ES 3.2 | Native mobile graphics backend | Implemented |
| GLES texture paths | 2D, external-OES, RGBA/AHardwareBuffer, and shader paths | Implemented |
| Hardware buffer frame transport | `AHardwareBuffer` + `EGLImageKHR` delivery | Implemented |
| RGBA CPU fallback | Triple-buffer recycled CPU-to-GPU fallback | Implemented |
| PixelCopy fallback | Browser/graphics fallback when GPU transfer fails | Implemented |
| Adaptive frame cadence | Preview pacing and source-specific refresh policy | Implemented |
| Thermal-aware rendering | Throttles preview/render work as Android thermal tier rises | Implemented |
| Studio idle mode | Suspends expensive idle work and browser refresh | Implemented |
| Black-screen/direct mode | Darkens the screen and suspends the local preview while outputs continue | Implemented |
| Android ADPF | Optional performance governor and thermal bitrate policy | Implemented |
| Graphics driver selection | GLES/Vulkan/ANGLE-related diagnostics and renderer choice | Implemented/driver-dependent |
| 2D/3D transforms | Scale, crop, perspective, rotation, and alignment | Implemented |

## 6. Encoding and Output

| Feature | Details | Formats/modes |
|---|---|---|
| MediaCodec H.264 | Surface zero-copy hardware encoding | H.264/AAC |
| MediaCodec HEVC | Hardware encoding where supported | HEVC/AAC |
| MediaCodec AV1 | Hardware encoding where supported | AV1/AAC |
| Software H.264 | `android_cpu_h264` and `obs_x264` | CPU/software fallback |
| AAC audio | 128–320 kbps configured/shared audio | AAC-LC |
| RTMP | Standard RTMP streaming | RTMP |
| RTMPS | TLS RTMP streaming | RTMP over TLS |
| RIST | Reliable Internet Stream Transport output | Implemented |
| SRT | SRT Caller/Listener output | Implemented |
| SRTLA v2 | Bonded SRTLA transport | Optional experimental |
| MP4 recording | Standard MP4 finalization | MP4 |
| ISO recording | Multiple independent source recordings | Up to 4 configured tracks in tested paths |
| 2×2 mosaic | One GPU encoder combines sources into a 2×2 recording layout | Implemented |
| Instant Replay | Ring buffer with bounded duration and asynchronous export | Implemented |
| Multi-stream | Multiple streaming destinations | Implemented |
| WebRTC | Room/guest output support | Implemented/partly platform-dependent |
| Output keepalive | Avoids output teardown during lifecycle transitions | Implemented |
| External display | HDMI/Miracast-style external display output | Implemented/platform-dependent |
| OMT output | LAN media transport | Optional |
| NDI output | RGBA/video and audio runtime output | Optional proprietary runtime |

## 7. Audio

| Feature | Details | Status |
|---|---|---|
| Android microphone capture | `AudioRecord`/native audio capture | Implemented |
| USB/Bluetooth microphone | Route detection and external device support | Implemented/device-dependent |
| Dual microphone | Independent A/B microphone routing | Implemented |
| AAudio monitor | Low-latency monitoring/filter output | Implemented |
| App audio capture | Android playback capture where policy permits | Implemented/device-dependent |
| Audio mixer | 1–6 audio channels | Implemented |
| Volume and sync offset | Per-source volume and synchronization controls | Implemented |
| Voice modulator | Rust-backed voice modulation | Implemented |
| LocalVocal | Local Whisper-based speech transcription/subtitles | Optional mobile plugin |
| Noise elimination | audio filtering/noise suppression | Implemented where filter/plugin is available |
| Lavalier/cable detection | USB and Bluetooth route management | Implemented/device-dependent |

## 8. Live Graphics and Titles

| Feature | Details | Status |
|---|---|---|
| Advanced title generator | GPU graphics and 30 FPS title rendering | Implemented |
| 8 title templates | Lower thirds, ticker, countdown, scoreboard, and preset layouts | Implemented |
| Entry/exit animations | Seven entry styles and four exit styles in the tested catalog | Implemented |
| Shimmer effects | Animated shimmer and visual effects | Implemented |
| Scoreboard | Editable sports scoreboard graphics | Implemented |
| Lower third | Presenter/title lower-third graphics | Implemented |
| Timer/clock | Count-up/countdown and clock graphics | Implemented |
| Bible graphics | Offline RV1909 database with 66 books and 31,102 verses | Implemented |
| Weather graphics | Open-Meteo-based weather and multiple layouts | Implemented |
| Date/time graphics | Live date and time output | Implemented |
| QR/URL graphics | QR generator for remote and invitation links | Implemented |
| Live graphics panel | Flutter control panel for scene graphics | Implemented |

## 9. VTuber and AI Features

| Feature | Details | Status |
|---|---|---|
| PNGTuber | PNG/`.veadomini` image states | Implemented |
| VRM | `.vrm` and `.vrma` rendering/animation | Implemented |
| Live2D | `.cdi3.json`, `.moc3`, and Live2D runtime import | Implemented with proprietary runtime caveat |
| Inochi2D | `.inp`/`.inx`/puppet support | Implemented/partly |
| Face tracking | MediaPipe Face Landmarker, 52 ARKit-style blendshapes | Implemented |
| Hand tracking | MediaPipe Hand Landmarker, both hands/fingers | Implemented |
| Background removal/Bokeh | GPU MediaPipe segmentation with a PBO fallback | Implemented |
| VMC protocol | UDP protocol on port 39539 | Implemented |
| VTube Studio WebSocket | WebSocket control on port 8001 | Implemented |
| Expression state | `.veadomini`, state mapping, gestures, and loops | Implemented |
| VMC/OSC expression control | Remote expression control | Implemented |

## 10. PTZ, Camera Control, and Automation

| Feature | Details | Status |
|---|---|---|
| VISCA over IP | UDP/TCP PTZ control | Implemented |
| ONVIF Profile S | SOAP and WS-Discovery camera discovery/control | Implemented |
| Pelco-D | Serial protocol translated for IP/controller support | Implemented |
| PlayStation controller | DualShock 4/DualSense Bluetooth/USB camera control | Implemented |
| PTZ presets | Camera preset/position support | Implemented |
| Director Deck | One-touch Program/Preview/Transition/Replay/Title/mute controls | Implemented |
| Mobile Director | A/B scene automation every 3–3600 seconds | Optional mobile plugin |
| Voice Director | Chooses between two microphone-directed scenes | Optional mobile plugin |
| Advanced Scene Switcher | Macro/scene automation | Optional Qt plugin |
| MIDI Director | A/B scene control using Note On, Program Change, and Control Change | Optional mobile plugin |
| Motion/move automation | Move transition and dynamic source movement | Implemented |

## 11. Browser, chat, and remote control

| Feature | Details | Status |
|---|---|---|
| GeckoView browser docks | Shared Flutter/Qt browser panel engine | Implemented |
| Custom browser dock | Multiple configurable browser/HTML docks | Implemented |
| Browser source | Shared URL and properties | Implemented |
| HTML Source | Local/remote HTML document source through GeckoView | Implemented plugin |
| Multichat | 1–6 channels, 10 layouts, transparent floating chat | Implemented |
| Twitch chat | IRC/WebSocket TLS transport | Implemented |
| Kick chat | Centrifugo transport with guest token and web fallback | Implemented |
| YouTube chat | Web extraction/session path | Implemented |
| Emote rendering | Twitch/Kick official emotes, GIF animation, 7TV/BTTV/FFZ noted as additional integration | Partly; core official emotes implemented |
| Web Remote | HTTP/WebSocket remote control on port 4455 | Implemented |
| QR remote pairing | Generates QR for LAN remote control | Implemented |
| PC Remote | Native WebSocket v5 connection to OBS on desktop | Implemented |
| Floating chat overlay | Transparent click-through overlay | Implemented |
| Floating scene overlay | Quick scene and production controls | Implemented |
| VTube/WebSocket API | Local VTuber control APIs | Implemented |

## 12. Security and Lifecycle

| Feature | Details | Status |
|---|---|---|
| SecretStore | Android Keystore-backed credential storage | Implemented |
| Web Remote token | Ephemeral session token | Implemented |
| Host/Origin validation | Local server validates Host and Origin | Implemented |
| Backup/restore | ZIP backup with RTMP/SRT/PTZ secrets redacted | Implemented |
| Plugin installation safeguards | ELF validation, ZIP slip/bomb limits, revision cleanup | Implemented |
| Session shutdown | JNI callbacks and native resources drain before closing | Implemented |
| Capture lifecycle | Camera/audio/screen capture follows Android permission/service lifecycle | Implemented |
| Output-aware UI switching | UI switching is denied during active work | Implemented |
| Release proprietary exclusion | NDI and Live2D proprietary assets excluded by default in release | Implemented |

## 13. Native Rust and NEON

| Rust/native module | Purpose | Build mode |
|---|---|---|
| `audio_dsp` | Decimation, VAD, and audio DSP | Optional Rust media core |
| `net_proto` | VMC/OSC, WebSocket codec, PTZ protocols | Optional Rust media core |
| `bitstream` | H.264/HEVC Annex-B parsing, SPS/VPS/IDR | Optional Rust media core |
| `ringbuf` | Ring-buffer implementation | Optional Rust media core |
| `srtla_native` | SRTLA packet/bonding logic | Optional Rust media core |
| `voice_modulator` | Voice transformation kernel | Optional Rust media core |
| `usb_proto` | UVC/PTP descriptors and protocol payload parsing | Optional Rust media core |
| `ws_codec` | WebSocket frame encoding/decoding | Optional Rust media core |
| ARM NEON audio levels | Fast PCM/RMS/audio-level path | Optional Rust/NEON |

Rust is a native optimization core, not the Android application framework. The CMake build enables Rust automatically only if the ARM64 Rust target/core is available; otherwise, the normal C++ fallback remains.

## 14. Included Plugins

| plugin | Package name | Purpose | Build mode |
|---|---|---|---|
| Advanced Masks | `obs-advanced-masks` | Advanced GPU masks and shape effects | Editor/frontend |
| Composite Blur | `obs-composite-blur` | Gaussian, Kawase, tilt-shift, and pixelate blur | Editor/frontend |
| Source Clone | `obs-source-clone` | Creates a cloned source view | Frontend |
| Downstream Keyer | `obs-downstream-keyer` | Always-on-top downstream keying/DSK | Frontend |
| Stroke/Glow/Shadow | `obs-stroke-glow-shadow` | Text/source outline, glow, and shadow effects | Editor/frontend |
| Waveform | `waveform` | Audio spectrum/waveform visualization | Editor/frontend |
| HTML Source | `html-source` | HTML documents rendered through GeckoView | Editor/frontend |
| Move Transition | upstream patch/mobile adaptation | Source movement transition | Editor/frontend |
| Advanced Scene Switcher | `advanced-scene-switcher` | Scene/macros/automation | `-WithSceneSwitcher` / `-WithMobilePlugins` |
| OMT plugin | `libomtplugin`, `libvmx` | Open Media Transport source/output | `-WithOmt` / `-WithMobilePlugins` |
| LocalVocal/Whisper | Mobile voice plugin | Local speech recognition/subtitles | `-WithMobilePlugins` |
| VST2 host | `obs-vst` adaptation | Android ARM64 VST2 `.so` plugin host | frontend/build-dependent |
| VLC video | `vlc-video` | LibVLC playback integration | Editor/frontend |
| OBS FFmpeg | `obs-ffmpeg` | Media input/mux/playback support | Editor/frontend |
| OBS filters | `obs-filters` | Standard OBS filters | Editor/frontend |
| OBS transitions | `obs-transitions` | Standard OBS transitions | Core/graphics |
| OBS outputs | `obs-outputs` | RTMP/MP4 and output modules | Streaming |
| OBS x264 | `obs-x264` | Software H.264 encoder | Streaming |
| OBS WebRTC | `obs-webrtc` | WebRTC/WHIP support | Streaming/build-dependent |

## 15. Plugins and Modules Outside the Android Implementation

The repository classifies upstream OBS modules in `docs/plugins.csv`.

| Not currently implemented as Android modules | Reason |
|---|---|
| Win32 capture/DShow/WASAPI/ASIO/DeckLink/AJA/NVENC/QSV | Windows/desktop SDK and graphics APIs |
| macOS capture/AVFoundation/VideoToolbox/Syphon/virtual camera | Apple-specific APIs |
| Linux PipeWire/PulseAudio/ALSA/JACK/V4L2 capture | Desktop Linux APIs |
| CoreAudio | macOS/iOS audio framework |
| NVIDIA/Intel hardware capture/encoders | Desktop hardware SDK/API |
| VST3 desktop host | No Android-supported OBS VST3 module |
| CEF desktop Browser module | Android uses GeckoView instead |
| OBS WebSocket upstream module | Custom Android PC/WebSocket implementation replaces this path |
| GDI/desktop text modules | Android uses its own text/freetype/image paths |

This is a platform classification, not proof that every function is permanently absent. Many functions are reimplemented using Android native APIs.

## 16. Platform Status

| Platform | Status | Details |
|---|---|---|
| Android ARM64 | Primary implementation | Full app build, Flutter and Qt frontends |
| Android x86/x86_64 | Not the build target | Gradle ABI filter is `arm64-v8a` |
| iOS | Experimental probe only | AVFoundation camera + VideoToolbox probe |
| macOS/Windows/Linux desktop | Not a product target | Repository contains source ports, patches, and analysis for Android adaptation only |

## 17. Build Feature Flags

| Flag | Effect |
|---|---|
| `-BuildType Debug` | Debug APK with probes/test assets |
| `-BuildType Release` | R8/ProGuard release APK |
| `-RegressionApp` | Isolated `org.obsandroid.port.egmtest` package |
| `-WithOmt` | Adds OMT plugin/runtime |
| `-WithSceneSwitcher` | Adds Advanced Scene Switcher |
| `-WithMobilePlugins` | Adds OMT, Scene Switcher, and mobile voice/Whisper |
| `-WithNdi` | Attempts to bundle local proprietary NDI runtime |
| `-ExcludeProprietary` | Excludes NDI/Live2D proprietary assets |
| `-PgoMode GENERATE` | Builds PGO instrumentation APK |
| `-PgoMode USE` | Builds with a validated LLVM `.profdata` profile |
