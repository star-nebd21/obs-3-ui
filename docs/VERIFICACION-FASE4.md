# Android capture: Phase 4 verification

November 23, 2026; Samsung SM-S931B ARM64; Android SDK 37; authorized ADB over Wi-Fi. Verified APK: SHA256 `530D633260B9EAC9559ABFA856CEADD7E78A7A1E7466DA1CC6CB1A904A9EC56B`, retained at `artifacts/phase4/obs-android-capture-arm64-debug.apk`.

## Observed results

- The front and rear Camera2 cameras opened YUV 1280×720 outputs. The 16-second test delivered 485 frames while another Activity covered StudioActivity. Switching between the front and rear cameras and returning to the starting view were also checked in the final build.
- AudioRecord captured mono microphone input at 48 kHz; the engine reported a nonzero sample counter and level. No microphone recording was saved.
- MediaProjection started after fresh user consent. It generated RGBA 590×1280, fitted to the 1280×720 canvas within the original scenes. The camera source remained overlaid.
- An Activity **available only in the debug build** displayed an RGB(200,20,180) pattern and played a 440 Hz PCM tone using AudioTrack, marked USAGE_MEDIA and available for capture. OBS output was checked through its video callback and GPU readback: **478 matches in 483 frames**.
- AudioPlaybackCapture captured the tone. PCM peak = **0,25**; OBS mixer output peak = **0,25**. After muting the real OBS source, output was **0** while the input still contained the tone. The microphone was muted during this check to isolate the mix.
- A foreground service with camera/microphone/mediaProjection types and a partial wake lock stayed active during capture. After **Stop all captures**, all four sources were disabled, the service released the wake lock, and the compositor remained available.
- The first build logged EGL_BAD_SURFACE when StudioActivity was hidden. This was fixed by waiting for OBS display destruction inside `surfaceDestroyed` before Android released the queue. Repeating hide/show and background-capture tests on the final APK produced no EGL errors or process-level Android exceptions.

The adaptations are in `android/app/src/main/cpp/android-sources.cpp`, `obs-session.cpp`, the Java CameraController/AudioCaptureController/ScreenController, CaptureService, StudioActivity, and the manifest. Audio and video enter the original libobs sources; compositing and mixing are not replaced by another engine.

## play

```powershell
& .\scripts\build-apk.ps1
adb -s '<serial>' install -r android/app/build/outputs/apk/debug/app-debug.apk
adb -s '<serial>' shell am start -n org.obsandroid.port/.StudioActivity
# In Sources, add camera, microphone, and screen + internal audio; grant permissions on the phone.
& .\scripts\test-capture-device.ps1 -Serial '<serial>'
```

Evidence: `out/phase4/report.json`, `capture-probe.json`, `logs/capture-device.log`, `lifecycle-before-stop.log`, `stopped-state.log`. The test plays a short tone using the app's own internal audio, which has a compatible capture policy and does not require internet access. CaptureProbeActivity is excluded from Release builds.

## Phase limitations

This verifies the minimum capture integration on this device. Lip sync, exact audiovisual latency, long-term drift, thermal/battery stability, and other manufacturers were not tested. Audio capture from apps that disallow it, DRM, and protected content were not tested. Camera2 timestamps are converted from BOOTTIME to MONOTONIC; AudioRecord uses MONOTONIC timestamps; screen capture uses monotonic arrival time until its specific latency is measured.

The initial path copies YUV/RGBA planes to asynchronous sources and limits screen capture to a maximum of 30 FPS. It is not a copy-free OES path. The camera selects the format closest to 720p/30 within 1080p; manual resolution/FPS selection, camera/screen gestures, manual focus, and camera orientation during rotation remain pending in the full interface. Zoom and exposure compensation are sent to Camera2 when supported, but their optical effect was not measured. AAudio/Oboe monitoring, filters, and advanced recovery belong to later phases.

Phase 5 can proceed using these verified baseline captures; no encoder, protocol, or recording capability is declared approved here.
