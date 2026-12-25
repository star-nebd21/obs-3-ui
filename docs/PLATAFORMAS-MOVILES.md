# Shared foundation for Android and iOS

Android provides Flutter mobile Studio (the default) and the full Qt frontend, both backed by libobs. Switching between them restarts the session after checking for idle state and preparing shutdown. Persisted state is shared, while panel and plugin availability depends on the mode. The media contract described here defines a boundary between the engine and each platform's native APIs so a future iOS client can reuse the same experience and media flow.

## Media contract

`android/app/src/main/cpp/mobile-media-contract.h` define descriptores independent of the system operativo for:

- Video metadata: dimensions, timestamp in nanoseconds, format, range and color matrix, rotation, and mirroring.
- Audio metadata: sample rate, channels, samples per channel, timestamp, and sample format.
- Encoding capabilities: dimension/FPS limits, instance count, hardware acceleration, and native-surface support.

The contract includes no Android or Apple headers or types and does not own buffers. Each adapter must preserve the properties and lifecycle of its native resources. On Android, the camera and screen-capture JNI paths already populate video metadata; the `AHardwareBuffer` path retains the Android buffer and passes it to the existing GPU path. The fallback path receiving YUV/RGBA planes now reuses a recyclable CPU buffer to avoid allocating memory for every frame. YUV conversion in that fallback remains CPU-based; compatible devices normally use the `AHardwareBuffer`/GPU path.

## Adaptadores by plataforma

| Area | Current Android implementation | Future iOS adaptation |
| --- | --- | --- |
| Camera | Camera2/JNI and `AHardwareBuffer` or YUV planes | AVFoundation, `CVPixelBuffer`, and timestamp synchronization |
| Screen capture | MediaProjection and GPU/RGBA buffers | ReplayKit and `CVPixelBuffer` |
| Encoding | MediaCodec and Android capabilities | VideoToolbox and device capabilities |
| Audio | Android capture and libobs audio | Map AVAudioSession/AVAudioEngine to the audio contract |
| UI and scenes | Flutter or Qt on libobs; alternative owners of the Android session | Evaluate each frontend and adapt libobs; a Flutter UI does not establish that an OBS iOS engine exists |

The table describes the intended integration boundary. `ios/` currently contains a separate native camera/VideoToolbox probe; it is not yet an OBS/libobs product target and does not connect those APIs to the engine. API and format differences are handled inside each adapter before data is passed to the shared engine.

## Next technical stage

1. Run `ios/tcstudio-ios-probe` in Xcode and on a device, recording permissions, frames per second, and hardware-encoder usage.
2. Create an iOS target for Qt/libobs and adapt its graphics backend to Metal; the Android/EGL target cannot be reused unchanged on iOS.
3. Connect AVFoundation/ReplayKit capture and VideoToolbox to OBS sources and encoders, translating `CVPixelBuffer`, packets, and timestamps to the shared APIs.
4. Measure CPU, GPU, memory, and temperature on each platform before deciding whether to replace another shared path, such as FFmpeg decoding.

This contract is an initial foundation; it does not standardize adapter lifecycle control. The iOS probe tests only the feasibility of capture and encoding and does not replace the OBS interface.
