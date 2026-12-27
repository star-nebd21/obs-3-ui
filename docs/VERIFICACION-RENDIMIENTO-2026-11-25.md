# Performance, resources, and lifecycle — November 25, 2026

This report describes the experimental OBS for Android ARM64 port. The phase reports preserve their historical evidence. Build, installation, Program observation, stream decoding, and duration testing are distinct checks.

## Implemented changes

### Shutdown and native delivery

- `android-session-gate.h` rejects new callbacks and waits for deliveries already in progress before destroying sources. It covers camera, screen, audio, browser, VTuber, graphics, and segmentation.
- The frontend prepares for shutdown before `ClearSceneData`; the `Activity` also closes callback admission before exiting. Auxiliary outputs stop while OBS video and audio remain available.
- Remote queries use responses with shared lifetimes and bounded waits, avoiding references to variables on the stack while a call blocks the Qt thread during output.
- Failed `MediaCodec` creation releases its concurrency reservation before a retry is allowed.

### Shared encoders and vertical canvas

- Multistream and vertical outputs reuse H.264 for the same `video_t`, resolution, FPS, format, color space/range, and bitrate. AAC shares the 48 kHz stereo mix at 128 kbps.
- Recording uses weak references: it does not keep an encoder alive after its consumers are released. An output with a different bitrate receives a separate encoder instance.
- Hardware `Surface` codecs are queried for the requested configuration, and the instance limit published by Android is checked. This is an approximate limit; real creation can still fail due to available resources.
- A vertical output that connects or reconnects preserves its canvas. A new size, scene, or incompatible framing is rejected before the shared canvas is released or modified.

### Browser and VTuber

- `AndroidRgbaFrame` limits delivery to three buffers. The CPU writes only to free buffers, and GPU fences prevent reuse while they are still in use.
- Browser: `PixelCopy` preserves video and transparency. The bitmap is imported into an `AHardwareBuffer` and used as a texture. The intermediate Java `ByteBuffer`, asynchronous OBS video delivery, and CPU route used to split alpha were removed. Texture loading remains as a fallback if import fails.
- Window capture did not originally include the VTuber WebGL canvas correctly. The route was replaced with PBO/fence reads in WebGL2 and binary `ArrayBuffer` messages from AndroidX WebKit 1.14.0, limited to the loopback origin and the main frame.
- VTuber maintains one pending delivery until it receives a Java response. Row flipping is combined with the native copy, and alpha correction is performed in the shader. If `WebMessage` is unavailable, the previous local HTTP transport is retained; WebGL1 retains synchronous reading.
- PNGTuber sends its `Bitmap` directly to the same queue. When the avatar is hidden, capture, tracking, and the page are suspended. When it returns, the requested FPS and thermal limit are respected.

This does not make browser or VTuber WebGL a route without CPU copies. WebGL still requires pixel reads. PBOs reduce waits, and the binary bridge avoids HTTP transfer in compatible WebViews. FFmpeg, VLC, and NDI multimedia sources retain their existing paths and are not automatically converted to hardware video sources.

### Per-page audio

The **Capture audio of this page (Web audio)** option is disabled by default to preserve the behavior of existing sources. It mixes accessible HTML5/WebRTC elements from the document into one PCM stereo stream per source, with independent OBS volume, mute, and filters.

- It does not request MediaProjection or capture audio from other applications.
- Media on a cross-origin URL requires CORS permission. Cross-origin iframes and Web Audio graphs controlled by the page are not captured automatically.
- An element that already has a Web Audio owner retains that ownership. It does not take control of a cross-origin resource without CORS, because doing so could silence normal playback.
- Repeated injection does not duplicate the graph, and URL changes reuse the element's existing node and remove earlier listeners.
- It avoids mixing the same signal again when internal audio is already being captured.

### Configurable AAC bitrate in RTMP

The **Transmit from libobs** screen allows AAC-LC stereo at 48 kHz to be set from 128 to 320 kbps in 32-kbps steps and remembers the selection. Before starting, Android checks whether any encoder accepts the requested format. If none advertises it, the application shows an error and allows a lower bitrate to be selected. The setting is passed to the MediaCodec AAC encoder in kbps.

This improvement covers the main RTMP output on that screen. It does not change SRT, multistream, or vertical outputs, which retain their own encoders and values. The interface compiles, but live streaming above 128 kbps was not tested on the Samsung device. Real support depends on the encoder and receiving service.

### Camera capture according to visibility

Camera2 and UVC sources now open the device when shown in the Program or Preview and are stopped when they cease to be visible. If another scene continues showing one of these sources, the camera remains active. Microphones and screen audio continue to capture independently.

The ARM64 APK compiles with this change. Scene changes, sources shared between Program and Preview, camera permissions, and reopening after hiding were not tested on a device. Until those tests are complete, battery/temperature savings remain an expectation based on stopping the producer, not a measurement.

### NDI output from Tools

- **Tools → NDI output in network…** transmits the Program through an OBS native output with RGBA video and planar floating-point stereo audio. The dialog defines the announced name and stops the output.
- It requires the `libndi.so` library for 64-bit ARM Android to include the `NDIlib_send_*` sender functions; the receiving runtime alone does not enable streaming. Video and audio use the formats and planar strides documented by the NDI SDK ([frame types](https://docs.ndi.video/all/developing-with-ndi/sdk/frame-types), [NDI Send](https://docs.ndi.video/all/developing-with-ndi/sdk/ndi-send)).
- The menu and dialog were visible on the Samsung, and the APK compiled and installed. NDI streaming on the network was not started because the sender-runtime functions were unavailable on the device, so receiver discovery and audio/video reception remain pending real validation.

### Thermal, quality, and diagnostics

- A 10-second thermal prognosis is queried every 15 seconds, together with the Android state and battery-saving setting. Recovery waits 20 seconds to avoid rapid oscillations.
- Primary auxiliary work is limited: views, browser, rendering, and VTuber tracking. Transmission and recording FPS/resolution settings are preserved.
- The assistant tests the real Program for 2 seconds of warm-up and 12 seconds per candidate. It requires encoded frames and engine FPS at least 95% of the target, delay under 1%, and a thermal state below severe. A configuration that cannot start or sustain the content is no longer accepted as the final alternative. This initial test does not replace a long session.
- Missing capabilities do not assume support for H.264 1080p60/Surface.
- **Tools → Performance diagnostics** shows rendering, hardware/CPU encoders, delays, temperature, and memory, and allows copying a summary without stream keys.
- The bar shows GPU utilization when the controller exposes it; render time is reported as time, not as GPU percentage.

## Local checks

| Check | Result/evidence |
|---|---|
| Engine/frontend C++ and APK JNI/Java | Correct builds; `out/performance-checks/native-build.log`, `final-apk-build.log`, and `out/android/logs/assemble-debug.log` |
| Thermal policy and preview pacing | `THERMAL_POLICY_PASS`, `PREVIEW_PACING_PASS`; includes unknown prognosis, anticipation, a hot real state, and battery saving |
| Browser audio | `BROWSER_AUDIO_PASS`: PCM16, stereo channels, origin limits, reinjection, and source changes |
| JavaScript syntax and Python controller | Checked with Node.js and `compile()` |
| OBS source playback | `prepare-source.ps1` verifies the manifest; `0001` and `0002` apply to a clean upstream copy in `out/performance-repro` |
| Package | Complete ZIP, valid debug-v2 signature, 29 ARM64 libraries with page-alignment segments of at least 16 KB; `apk-integrity.json`, `apk-signature.log`, `elf-alignment.json` |

## Brief tests on Samsung SM-S931B

Android API 37, Adreno 830, USB connection. Destination data was restricted to the local receiver using `adb reverse tcp:1935 tcp:1935`; no public stream was started.

- **RGBA pattern and audio:** Opaque red, red semitransparency over blue, and a transparent region reached the Program. Observed approximate pixels: `(250,1,0)`, `(182,1,182)`, and `(0,0,249)`. The page tone reached approximately −12.25 dB; H.264/AAC reception decoded without errors.
- **Shared usage:** Two RTMP outputs and MP4 shared an H.264 `Surface` encoder. When the first destination was stopped, the second and recording continued. A third destination at 2000 kbps used a second instance; stopping it returned the system to one.
- **Visibility and size:** Changes from 640×360 to 1280×720 and hide/show operations preserved the composition. The pattern disappeared during hiding and returned afterward. No CPU load fallback or occupied-buffer discards occurred in these tests.
- **VTuber:** A procedural 3D avatar was visible in the Program through the binary bridge; evidence: `vtuber-bridge-program.jpg`. This is not a new validation of external Live2D or VRM files or of physical tracking.
- **Vertical:** Two horizontal RTMP outputs, two vertical 720×1280 outputs, and horizontal recording used two H.264 encoders. A third incompatible vertical canvas at 1080×1920 was rejected. Five received/recorded files decoded without errors; the engine ran at 30 FPS for 18 seconds. Evidence: `out/performance-checks/vertical-20261125-102544/`.

## Duration, recovery, and shutdown

The controlled 1800-second test ran in the existing **Camera + Bible** scene. It currently contains FFmpeg media, an Android camera, and a UVC source; no USB device was connected. The previous Program/Preview state was retained and restored at completion. There were two local RTMP destinations and simultaneous MP4 recording; the receiver closed connections at 60 seconds to test reconnection and recording continuity.

The test completed 1800 seconds: 30,000 frames, a minimum of 30 FPS, one hardware encoder, no CPU video encoding, and battery temperature from 42.7 to 44.9 °C with the phone charging. Local control interrupted both destinations at 60 seconds; reconnection and continuous recording were observed. FFmpeg fully decoded the MP4 (54,188 frames, 1806.2 s) and four RTMP segments; audio and video were synchronized, with no decode errors. The maximum Android thermal state was 3. The temperature increase is not attributed exclusively to OBS, and no improvement is inferred against a nonexistent baseline. Evidence: `out/performance-checks/real-20261125-102859/`.

The shutdown tests using File → Exit passed three cycles with concurrent remote capture. Recent shutdown fixes addressed two races: the `AudioRecord` thread no longer calls `join()` while holding the lock it needs to clean up, and `CaptureService` stops microphone and screen/audio capture before Qt closes OBS. The service rejects new capture requests once shutdown begins, preventing a pending request from starting `AudioRecord` after scenes are destroyed.

On Samsung SM-S931B, three controlled shutdowns from Recents ended without `FORTIFY: pthread_mutex_lock called on a destroyed mutex`. In each shutdown, capture stopped before Qt finished clearing the scenes; two prior runs had active microphone and screen audio, and another had an active microphone. The process ended in all three cases. This check covers those configurations on one device; it should be repeated with camera, USB, and different devices before the whole lifecycle is considered closed. Historical regression records remain in `out/performance-checks/recents-runtime2.log` and `out/performance-checks/recents-runtime.log`.

## Artifacts and playback

- Duration-test APK: `artifacts/performance/obs-android-performance-endurance-arm64-debug.apk`, SHA-256 `0c05a26ec30452dc57cfaf36a7cb961b76ebe5fedb453a1fc4a53aa27cfca80c`.
- APK updated with NDI output and orderly microphone/screen-audio shutdown: `artifacts/performance/obs-android-performance-arm64-debug.apk`; its SHA-256 is recorded in `out/performance-checks/apk-integrity.json`. It was installed on the Samsung. Live NDI streaming remains unvalidated because the ARM64 NDI sender runtime was unavailable on the device.
- These are debug builds; the size and SHA-256 for each are recorded in `out/performance-checks/apk-integrity.json`. They were not published, and the signing keystore was not changed.

```powershell
& .\scripts\prepare-source.ps1
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe --build out/libobs-arm64 --target obs-studio obs-android-media-probe --parallel 6
& .\scripts\build-apk.ps1
& .\scripts\test-thermal-policy.ps1
node android/native-tests/browser-audio-test.cjs
python scripts/test-performance-device.py --serial '<serial ADB>' --mode smoke --seconds 20
python scripts/test-performance-device.py --serial '<serial ADB>' --mode real --seconds 1800 --interrupt-at 60
```

Install and open the debug APK before running the controller. The phone must be unlocked; the tests do not bypass the lock screen or Android permissions. The controller neither installs nor stops an existing stream; the test rejects already-active outputs. Its current validation profile expects 1920×1080 at 30 FPS. `npm ci --prefix scripts/rtmp-receiver --ignore-scripts` prepares the receiver. The local test stops if Android reports a critical thermal state.

USB charging and ambient conditions prevent attribution of the thermal improvement percentage to these changes. Public RTMPS/SRT servers, Wi-Fi/mobile-data changes, prolonged MediaProjection, physical USB, and other manufacturers were not retested.

## Primary references

- [MediaCodec concurrency: approximate limit](https://developer.android.com/reference/android/media/MediaCodecInfo.CodecCapabilities#getMaxSupportedInstances())
- [Android thermal API](https://developer.android.com/games/optimize/adpf/thermal)
- [WebMessageCompat and ArrayBuffer](https://developer.android.com/reference/androidx/webkit/WebMessageCompat)
- [Web audio and CORS restrictions](https://www.w3.org/TR/webaudio/)
