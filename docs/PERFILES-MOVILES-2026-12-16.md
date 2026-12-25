# Mobile performance in OBS Android

ARM64 debug build `0.7.0+2195b172b626`. In Flutter Studio, tap the speedometer in the top bar for **Performance and one-handed mode**. Scroll the bar horizontally if needed.

## Choose a profile

The [web capture update](OPTIMIZACION-WEB-2026-12-16.md) adds an exception at thermal level 2 for a 30 Hz hardware source and reduces local preview rate at that level.

To reduce workload during a live stream, start with **Eco** and check the smoothness of web content shown in Program. These are the caps for each profile; inactivity, workload, and thermal state may lower them.

| Profile | Preview | Web source capture |
| --- | ---: | ---: |
| Eco | 15 FPS | 15 FPS |
| Balanced | 24 FPS | 30 FPS |
| Pro | 30 FPS | 60 FPS |

**Automatic** selects Eco if Android reports low RAM, up to 4096 MiB of memory, or up to four cores. It selects Pro starting at 7600 MiB, eight cores, and multimedia class 33. Otherwise, it uses Balanced. The Eco preference from earlier installations is preserved.

Preview with a USB camera retains its own policy. Profiles preserve the configured output resolution, FPS, and bitrate. Web animation may look less smooth in the stream when its capture rate is reduced. Thermal bitrate reduction remains optional.

When Android provides a ten-second thermal forecast, two consecutive rises near the threshold can enable anticipatory protection. It caps preview without USB at 12 FPS and browser capture at 24 FPS. When no forecast is available, thermal-state limits continue to apply.

## Diagnostics and controls

- Tap **Measure for 20 seconds** on a representative scene. The panel ranks sources and filters by update and draw time measured on the CPU by libobs. Timings may overlap; they are not GPU percentages or energy measurements.
- Enable **One-handed mode** to move controls toward the bottom on sufficiently tall portrait screens. The preference is saved on the device.
- The engine reuses graphics without changes and reduces texture synchronization. It continues composing video, transitions, and animated sources at the output rate.
- Recovery adds spaced retries for microphone, camera, and web capture. SRT and RIST discard queued frames after disconnection and wait for a keyframe after reconnecting. Test these flows with real peripherals and receivers.

## Isolated test on Windows

Requires an unlocked ARM64 phone with authorized ADB, recording space, Android SDK, Python, Node.js with dependencies for `scripts/rtmp-receiver`, FFmpeg, and FFprobe. From the project root, replace `SERIAL` with the identifier shown by `adb devices -l`.

```powershell
adb -s SERIAL install -r out/artifacts/OBS-Android-Perfiles-Pruebas-20261216.apk
python scripts/test-performance-device.py --serial SERIAL --minutes 15
```

Choose 15, 30, or 60 minutes per run. With `--minutes`, the script always uses `org.obsandroid.port.egmtest`, isolated from `org.obsandroid.port`. The default test uses a synthetic scene, MP4 recording, and two local RTMP destinations through ADB. Ports 1935 and 18081 must be available. Total runtime includes startup, sampling, and decoding.

Each run creates a folder under `out/performance-checks`. `telemetry.ndjson` stores samples on the PC approximately every three seconds. Preserve this file if interrupted. Check `telemetry-summary.json` for covered seconds and `summary-host.json` for audiovisual validation. Confirm `media_validated` before treating the test as complete.

CPU represents the main process, with 100% equal to one core. GPU usage is device-wide and recorded only when a compatible counter is available; a null value means no reading was available. PSS estimates process RAM. Temperature is the battery temperature. Averages exclude startup through the first 15 seconds. Compare runs using the same scene, brightness, power, network, and initial temperature.

## What was verified

Signatures for both APKs, Windows workload policies, 13 Flutter tests, and three simulated telemetry tests were checked. The report-writing method processed 3600 synthetic samples within a 24 MiB Java heap limit on the PC. This build still needs to be measured on the phone.

The prior 68-second comparison applies only to `0.6.0+uvc-fluidity-r2-20261215` and `0.7.0+mobile-cadence-20261216`. From seconds 16 to 68, average PSS changed from 552 to 471 MB, CPU from 61,7 to 62,5%, and global GPU from 37,6 to 34,7%. Both runs maintained 30 FPS. Battery temperatures ended at 40,0 and 40,2 °C, respectively. These data do not demonstrate sustained temperature reduction.
