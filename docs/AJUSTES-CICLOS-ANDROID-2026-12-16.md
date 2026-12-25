# Capture and output scheduling in OBS for Android

The setting preserves Program's configured frame rate and the audio clock. It builds on the [frame-cadence analysis](audits/2026-12-16/goldfish_review_report.md) and [preview and texture changes](AHORRO-EN-DIRECTO-2026-12-16.md).

## Changes

- Screen and accelerated web sources use accumulated deadlines in nanoseconds. Each reader retains at most one pending update and releases the previous one when another arrives. The latest image is also delivered if the source becomes static. Opaque web sources switch to PixelCopy when GPU delivery is rejected. The VTuber packed-alpha path is excluded from this switch.
- Camera2 can request a range of up to 30 FPS when an output at 30 FPS or lower is active. A compatible range, automatic exposure, and no face tracking are required. The original request is restored when conditions change. The saved setting is not modified. A camera configured for 60 FPS can temporarily run at 30 while a 30 FPS stream is active.
- Pending images reserve GPU capacity before being sent. The unencoded-video cache reserves each frame on first use. MediaCodec RGBA avoids an additional NV12 pair on devices that previously created one. An output consuming unencoded video can eventually use the entire cache.
- The remote thumbnail reduces the frame rate before scaling to 480 × 270. With a 30 FPS mix, the divisor is five. This preserves GPU readback of the mix while the thumbnail is enabled.
- External Program output maintains the mix frame rate. The phone preview can sleep and wake when its limit is raised or an output starts. The interface idle timer applies to Qt.
- Java commands for remote streaming and recording reactivate suspended inputs. When called off the main thread, they wait up to 1,2 s for the first delivery of each requested type. The timeout allows the command to return with a warning if an input fails; it does not guarantee that every camera or microphone is available in multi-device installations.
- If GPU startup fails, OBS rolls back the added connections. If encoding fails while running, shutdown is handled on another queue to prevent the GPU thread from waiting on itself.

## Checks on December 16, 2026

The ARM64 debug APK was built with Rust media support and NDI. Its v2 signature is valid. Build identifiers for the core, Qt, frontend API, and packaged outputs were compared. SHA-256 for `out/artifacts/OBS-Android-Ciclos-20261216.apk` is `4e97bb78e6e5b5204da9cc3d5d30f15d197ca99811aeb13a8c5f75afb508fbf3`.

- `scripts/test-thermal-policy.ps1` passed 24 capture simulations and tests for timers, texture queues, thermal limits, bitrate, and encoder failures. The failure test uses production functions with simulated connections; it does not run Android's thread scheduler.
- `scripts/test-source-performance.ps1` passed source-budget, audio, and prefetch tests.
- `python scripts/verify-patch-manifest.py --local-source out/src/obs-studio` applied 42 patches and verified 136 inputs in a clean copy. The local build tree retains 19 earlier differences in other files. Those differences were not included in patch 0042. Patch verification and the local build are separate checks.

## Samsung SM-S931B

The isolated `org.obsandroid.port.egmtest` variant from build `0.7.0+mobile-cadence-20261216` was installed temporarily. It ran `scripts/test-performance-device.py --mode smoke --seconds 30 --host-decode`. The test variant was removed afterward; the regular app and its data were preserved.

| Metric | Result |
| --- | --- |
| Synthetic scene, recording, and local RTMP | 1280 × 720 at 30 FPS |
| RTMP segments A and B | 8,10 s and 30,97 s. The test stops A on a schedule |
| Dropped frames reported for A and B | 0 and 0 |
| Full FFmpeg decoding | MP4 and two FLV files with no errors |
| Video encoding | Shared surface encoder; zero CPU-encoded frames |
| Engine render time | Median 1,10 ms and maximum 2,34 ms in the samples |
| Process proportional memory (PSS) | Median 387 MB, maximum 428 MB, and 405 MB at shutdown |
| Battery temperature while charging | 36,9 °C at start and 38,2 °C at the end |
| Android thermal state | 0 to 1 |

Results are in `out/performance-checks/smoke-20261216-084539/`. Render-time figures do not indicate GPU utilization. Hardware encoding also does not measure total CPU usage.

## Measurement scope

This session verifies continuity and local decoding. Quantifying savings requires comparing two versions in sessions of equal duration, with the same scene, initial temperature, charging state, brightness, and network. CPU, GPU, memory, temperature, and dropped frames must be measured. Recovering images previously discarded by the filter may increase work for some sources. Camera2, MediaProjection, external display, remote recovery from idle, and induced GPU failures still need hardware testing. No public stream was sent.
