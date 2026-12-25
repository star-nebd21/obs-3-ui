# USB UVC camera smoothness

## Fix

The native parser read `dwDefaultFrameInterval` at the offset used by MJPEG and uncompressed video, including for `FRAME_BASED` descriptors. In that format, the default interval starts at offset 17 and the interval type is at 21. The previous parser could request an incorrect rate. The format is now parsed using its proper offsets, and the advertised interval closest to 30 FPS is selected without requesting a higher rate when the camera offers a compatible alternative. Continuous intervals honor their minimum, maximum, and step.

The fix does not change output resolution or encoder FPS. Mode selection now penalizes modes below 30 FPS, so a YUY2 1080p5 source does not win over MJPEG 1080p30 merely to avoid decoding. The UVC log records the negotiated interval and the actual frame delivery rate every two seconds.

While UVC is active, battery-saver mode does not limit its preview to 15 FPS, and StudioIdle does not reduce it to 5 FPS; the normal thermal budget is maintained. The planned safety limit still applies at severe thermal levels.

## Local verification

- The C++ test passes all 10 cases: interval selection plus four cases that penalize slower modes.
- A physical test with the previous build exposed the failure: YUY2 720p10 and 1080p5, incomplete frames, and watchdog restarts. This evidence motivated the FPS-based penalty.
- ARM64 APK v0.7.0, built with RustMedia and NDI: `versionCode=2026121501`, `versionName=0.7.0+uvc-fluidity-20261215`, SHA-256 `6B7A95DFF4703EF2CAB0194F0683DAA417E37CE37E303373E9743A4F7D8F9984`. It has an Android debug signature.
- The previous r2 build was installed through ADB and opened successfully. v0.7.0 has not yet been installed on the phone to avoid interrupting the camera test in progress.
- Smoothness, negotiated mode, and actual FPS for v0.7.0 with the BRIO connected still need to be validated. The test requires disconnecting it to restore USB ADB access.
