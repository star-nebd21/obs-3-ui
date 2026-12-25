# MediaCodec and RTMP: Phase 5 verification

November 23, 2026; Samsung SM-S931B connected over ADB Wi-Fi. APK `artifacts/phase5/obs-android-rtmp-arm64-debug.apk`, SHA256 `5DA6E503444AB1C0E5040C85C4566D11C1EC350545E00D30E6D291D8B801E51A`.

The original `obs-outputs` module was built, and its original `rtmp_custom` service was logged without the desktop provider/curl catalog. Mbed TLS 3.6.8 was built from the commit and submodule pinned in `dependencies-lock.json`. Android integration adds `obs_encoder_info` adapters that pass MediaCodec packets to the original libobs encoder/output/interleaver. The UI accepts the server, key, bitrate, and keyframe interval. The core is configured to reconnect 20 times at 2-second intervals.

## Test results with camera and microphone

- Hardware H.264 encoder `c2.qti.avc.encoder`; NV12, Baseline, 1280×720/30, requested CBR 2500 kbps, 2-second keyframes, no B-frames.
- AAC LC `c2.android.aac.encoder`, **system software encoder**, stereo 48 kHz/160 kbps. No compatible hardware AAC encoder appeared in this device's selection. This is not described as hardware audio acceleration.
- Original RTMP output: 771 frames, 0 drops reported by OBS, 2.473.558 bytes sent. The local receiver stored 2.473.980 bytes of FLV. The service continued while the phone was on the home screen.
- The received file was decoded using the pinned FFmpeg build: **771 H.264 frames**, **1.233.920 AAC samples**; 13 keyframes, maximum interval 2,000 s; **0 errors**. Video duration was 25,666 s, audio duration 25,707 s; audio RMS was 0,0074302 with a real microphone. The duration difference is not a lip-sync measurement.
- The original fade transition changed scenes halfway through transmission: decoded background-pixel luminance increased from 71 to 101. The camera PIP and microphone were included in the scenes during the test; private captures are not included in this documentation.

Evidence: `out/phase5/report.json`, `stream-probe-camera-mic.json`, `decoded-camera-mic.json`, `received-camera-mic.flv`. A previous test with silent audio also passed. The real analysis-executable failure caused by a missing swresample link was retained and fixed by adding the library, without hiding symbols or ignoring linker errors.

## play

```powershell
& .\scripts\build-stream-dependencies.ps1
& .\scripts\prepare-source.ps1
& .\scripts\build-libobs.ps1 -Streaming
& .\scripts\build-apk.ps1
adb -s '<serial>' install -r android/app/build/outputs/apk/debug/app-debug.apk
# Open StudioActivity and grant camera/microphone permissions if testing those inputs.
npm ci --prefix scripts/rtmp-receiver --ignore-scripts
& .\scripts\test-stream-device.ps1 -Serial '<serial>' -WithCaptures
```

The diagnostic receiver, Node Media Server 2.7.4 pinned by package-lock, listens only on 127.0.0.1. `adb reverse tcp:1935 tcp:1935` forwards RTMP to that receiver. The phone runs the engine, capture, encoder, and RTMP output; the computer serves only as the test destination. For standalone phone streaming, configure an RTMP server reachable on its network. A public platform and mobile internet were not tested here.

## Limitations

This initial path reads/converts the GPU composition on the CPU into YUV buffers; video is then hardware-encoded. A zero-copy surface encoder, HEVC, 1080p/60, thermal control, and dynamic bitrate remain pending. The codec's CBR negotiation does not demonstrate a constant measured bitrate across all scenes.

RTMPS is blocked in the UI/JNI for this phase: the original code looks for Unix certificates in `/etc/ssl/certs`; Android's certificate store still needs to be integrated and verified while preserving TLS validation. Validation is not disabled. SRT and recording belong to later phases. Reconnection is configured but has not yet been tested against network outages. The service uses camera/microphone/mediaProjection types for capture and declares specialUse for scene streaming without capture on API 34+; store acceptance and long-duration operation have not been validated.
