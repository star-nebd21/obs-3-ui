# EGM Audit of OBS Cycles on Android

December 16, 2026 · Project `2f9b492` with local changes, including patch 0041 · OBS base `0c790bd0151fb9f574867e025ecf57e6eedc58e2`.

**Recommended decision.** Preserve the video and audio clocks. First adjust image production for each source to the consumers' actual needs. For 30 FPS streaming with a camera delivering 60, first try requesting 30 from the sensor if the other consumers allow it. If it already delivers 30, this change provides no savings. For screen sharing or games, also correct screen-frame selection.

**Result.** There are two conditional encoder-error deadlocks and several cadence risks. The deadlocks were not reproduced on a phone. There is insufficient evidence to attribute temperature reduction to the current APK. This review does not modify the program.

## Clock used by each operation

the paths of libobs and frontend Refer  to *`out/src/obs-studio/`. the files Java Plough under *`android/app/src/main/java/org/obsandroid/port/` and the files JNI under *`android/app/src/main/cpp/`.

| Work | What determines its cadence | Implication for the phone |
| --- | --- | --- |
| Composition and output | `obs.c:727` calculates the interval from the FPS numerator/denominator. `obs-video.c:860–916,1202–1281,1338–1389` schedules deliveries and counts delays. | At 30 FPS, frames are 33.33 ms apart; at 60 FPS, 16.67 ms. The thread waits for the deadline. No fixed desktop CPU frequency replaces this. |
| Sources and mixes | `obs-video.c:40–96,971–987` visits sources and scenes. `obs-source.c:1406–1479` processes transitions, media, activations, filters, and callbacks. | Disabling Preview does not remove the active streaming composition. A hidden source may still need to process deactivation. |
| Capture | Camera2, projection, and virtual web screens deliver frames according to their own events. `android-sources.cpp:967–987` enters the graphics context and copies an accepted frame to a texture. | Avoidable work occurs before composition. A 60 FPS input can produce up to 60 copies per second even if the mix consumes at most 30 distinct frames. |
| Local presentation | `obs-display.c:257–276`, `obs-video.c:1246–1256`, and `StudioIdle.java:12–69` limit presentation. | Qt lowers the monitor to 6–15 FPS after 12 seconds without interaction in direct mode, with exceptions. Monitor and stream can have different cadences. |
| Audio | `media-io/audio-io.h:31` and `audio-io.c:205–235` process 1,024 samples per channel per block. | At 48 kHz, each block is 21.33 ms. Keep this clock independent of screen refresh. |
| System and temperature | `ThermalController.java:22–34,87–130` checks forecast every 15 s and waits 20 s for cooling before relaxing limits. `obs-android-performance.c:71–102` communicates graphics-thread duration/target with optional ADPF. | ADPF is disabled by default in `GraphicsPerformanceSettings.java:10–17` and suspended at internal level ≥ 2, including Echo. Test it separately if there is headroom. |

Original OBS already uses output deadlines (`git show HEAD:libobs/obs-video.c` in the OBS copy, lines 1112–1170). Android adds idle behavior and limits. With the app in the background and no screen/output, the loop still processes sources and sleeps 100 ms per turn. In the foreground without output, it can wait on the Preview limit. With output, it maintains the video clock. See `obs-video.c:1210–1230,1295–1338`.

The [Android screen synchronizer](https://developer.android.com/reference/android/view/Choreographer) is for scheduling visible work. The [requested surface frame rate](https://developer.android.com/media/optimize/performance/frame-rate) is a preference the system may ignore. Using screen vsync as the master clock would introduce a display dependency, including during background streaming. Keeping the monotonic output clock also supports 29.97 and 59.94 FPS.

## Reproducible evidence

Run `node docs/audits/2026-12-16/cadencia.mjs` from the project. The [model](cadence.mjs) reproduces filter arithmetic with regular events over 60 s. It assumes one frame per turn/source, no delays, the first event accepted, and web timing in integer milliseconds. The alternative keeps deadlines anchored to the origin using the exact FPS ratio. Values are accepted input frames per second before composition. They do not measure energy, encoded FPS, or the actual virtual-screen frequency.

| path | Entregas by second | objective | filter current | Plazos acumulados |
| --- | ---: | ---: | ---: | ---: |
| screen | 60 | 30 | 30 | 30 |
| screen | 90 | 60 | 45 | 60 |
| screen | 120 | 60 | 60 | 60 |
| screen | 60 | 24 | 20 | 24 |
| screen | 60 | 30000/1001 | 30 | 29,97 |
| opaque web via HardwareBuffer | 60 | 30 | 20 | 30 |
| opaque web via HardwareBuffer | 60 | 60 | 40 | 60 |
| opaque web via HardwareBuffer | 120 | 30 | 26,67 | 30 |

With 90 deliveries per second, frames arrive every 11.11 ms. The current threshold for 60 FPS is 15.5 ms. Restarting the count after each acceptance results in one accepted frame every 22.22 ms. The alternative model accepts two of every three events. **Restoring fluidity can increase load.** To save power, it is better to remove excess deliveries at the source and measure the effect before cadence correction. The model does not test frequency changes, pauses, GPU stalls, or final frames of static content.

## Findings and actions

### Conditional deadlocks to resolve before modifying the GPU queue

1. **engine-1. The encoder thread can wait on itself.** If `eglSwapBuffers` fails, `android-encoders.cpp:589–592,1219–1221` returns an error. The thread resets its inactive event before encoding and signals completion at `obs-video-gpu-encode.c:62,171,202,228`. Meanwhile, `obs-encoder.c:1372–1399,418–419` may enter `full_stop` and `stop_gpu_encode`. If the GPU path remains available, `obs.c:3272` waits for the event that the same thread must signal. Move stop to another thread, retain references until the texture is released, and test induced failures while streaming and recording simultaneously.
2. **engine-2. Failed GPU initialization can leave an active encoder without resources.** In `obs-video-gpu-encode.c:253–297`, initial allocation or thread creation may fail. `obs.c:3231–3255` releases resources and returns false without incrementing the count. `obs-encoder.c:380–409` ignores the result and marks the encoder active. If that connection is removed, `obs.c:3263–3272` decrements a nonexistent count and may signal an invalid event through `util/threading-posix.c:76–81`. Propagate the error and undo only completed steps. Verify a second start succeeds. Patch 0041's duplicate-count fix covers later increments, not this initialization path.

The original base contains both connection-management sequences. There is no evidence that the latest changes introduced these failures or that they explain the heat.

### Main findings in the mobile adaptation

| Referencia | finding and efecto | setting and test |
| --- | --- | --- |
| Capture-1 | `ScreenController.java:176–203` restarts the deadline at each accepted frame, and `obs-jni.cpp:59–69` truncates the quotient. `BrowserSourceManager.java:359–398` and `ThermalBudget.java:50–52` round and restart web waits. The latest frame may be lost if no dwell event follows. | Use accumulated nanosecond deadlines. Keep at most one pending update and release it on replacement/close. Rearm after pauses without bursts. Test an animation that ends on a fixed frame. |
| Capture-2 | `CameraController.java:200–207,506–530,597–608,655–705` can request 60 independently of output. The 5 FPS filter only runs while idle. `android-sources.cpp:848–919,967–987` can replace a texture before drawing it. | Compare 60 and 30 input with 30 output. Configure a camera-compatible cadence based on consumer demand. Respect manual exposure, tracking, independent recording, and explicit selection. Count captured frames, copies, and distinct frames used. |
| Capture-3 | If opaque web import fails, `android-browser.cpp:1228–1233` disables the texture and returns −2. `GpuImageLease.java:65–67` rejects the handoff. The change is recorded, but `BrowserSourceManager.java:398,473–475` continues blocking in PixelCopy while the HardwareBuffer path is enabled. | After persistent failure, switch paths in a controlled way and avoid immediately recreating the failed path. Test static page, audio, and induced failures. |
| Engine-3 | The remote Program thumbnail requests 480 × 270 RGBA frames while connected. It copies one every 160 ms and disconnects after 2.5 s without requests. Scaling has already occurred. See `WebRemoteServer.java:461,678–700`, `obs-session.cpp:255–309`, `media-io/video-io.c:148–159`. | Use `obs_add_raw_video_callback2` with an appropriate divisor and review the 160 ms filter to avoid a second reduction. This reduces CPU scaling. GPU-to-CPU access for the mix remains active. Applies only when the thumbnail is used. |
| Cadence-1 | After suspending background inputs, remote start may produce initial frames before audio or camera resumes. `CaptureService.java:51–76,97–136,209–220,543–546` and `frontend/utility/android-tools.cpp:1566–1571,1612–1617,6675–6692` react to output start. `OBSBasic_Recording.cpp:142–155,187–197` shows ordering. | Prepare requested inputs before starting, with bounded waits and a notice if unavailable. Test continuous audio/motion after 10 seconds in the background. |
| Cadence-2 | The external Program is another `obs_display` in `obs-session.cpp:1036–1059`. It shares the phone limit and is not itself counted as output in `CaptureService.java:86–90` and `obs.c:3285–3299`. It could fall to 5 FPS idle or 6–15 during streaming. | Give it an independent cadence and decide whether inputs can idle and how long the compositor sleeps. Test connect/disconnect with and without streaming. |
| Cadence-3 | `obs-android.c:11–16` changes the limit but does not interrupt waits in `obs-video.c:1295–1326` or invalidate the previous deadline in `obs-display.c:257–276`. Touch or start may wait the remainder of a 200 ms interval at 5 FPS. | Wake the thread when idle limits increase and invalidate obsolete deadlines. Measure from the action to the first new frame. |

**Cadence-4, scope and measurement.** The 12 s timer is connected in `QtObsActivity.java:959–979,1062–1073`. Flutter and Compose report foreground state without enabling that same timer. While idle, `obs-video.c:1326–1333` may report nominal FPS even while presenting at 5. Add per-surface counters before comparing interfaces. Throw mode also changes camera and screen, so switching it during tests would mix several effects.

**Engine-4, RAM.** For 1080p NV12 mixes, the six CPU slots reserve approximately 17.8 MiB nominally (`obs.c:43`, `media-io/video-io.c:224–236,262`, `video-frame.c:223`). Study reservation on first use, measuring first-frame latency. With RGBA encoding, investigate whether the second pair and/or UV (2.97 MiB) can be omitted when capture also occurs without encoding (`obs.c:179–211`, `obs-video.c:593–628`). Preserve P010, capacity signaling, and texture ownership. These figures are data sizes, not demonstrated resident-memory savings.

**Rejected proposal.** Skipping composition without a local encoder may break vertical output. `android-multistream.cpp:670–695` consumes the main texture. Transitions, filters, and callbacks also depend on the source lifecycle. Require a consumer map before suspending composition entirely.

## What was measured and what remains

In `out/performance-checks/vertical-20261215-145538/report.json` and `summary.json` are 90 samples from prior version `0.6.0+eco-depth10-20261215`. The minimum reported was 30 FPS. The median render time across samples was 1.30 ms, and the maximum median was 3.55 ms. There were two surface encoders and zero CPU-encoded video frames. Battery temperature rose from 35.4 to 38.4 °C during the test with USB uploads. Maximum memory PSS was 610 MiB. The 90 samples indicated the 30 FPS Preview limit.

The test added a 320 × 180 validation capture (`android/app/src/debug/cpp/performance-probe.cpp:153–200`). The final counter was 2,776 frames without encoding. This demonstrates background work even with MediaCodec surface encoding. Render time does not measure total GPU usage or include all threads. This run does not validate the new monitor mode or estimate temperature savings.

**Reproducibility.** The 41 patches were applied in a separate copy of the pinned commit. All 130 evidence files matched there. Compared with `out/src/obs-studio` after CRLF normalization, 111 matched and 19 differed. The video loop, GPU tail, and Preview criterion matched. Differences include the AAudio monitor in `libobs/cmake/os-android.cmake` versus the invalid monitor in the patch set, P010 detection in `libobs-opengl/gl-subsystem.c`, and Qt functions. The local binary and APK-extracted binary share identifier `30c305b4f08fd40df2d90e4328747a84c2f93548`; the extracted APK requires `libaaudio.so`. Compare sources first when comparing two builds. The patch verifier alone does not establish identity with the local tree.

**Recommended test.** Keep the same phone, brightness, scene, resolution, bitrate, connection, initial temperature, and upload state. Use a local RTMP receiver, record video, and repeat variants in alternating order with cooling intervals. Separate: camera at 30 and 60 with output at 30; screen motion at 90 with target 60; and remote thumbnail enabled/disabled. For at least 15 minutes per variant, log CPU time by thread, identified global GPU load if available, PSS, thermal state, battery temperature, and power. Count unique received frames, copies per source, presentations, drops, A/V offset, and wake-up latency. Disable pixel probe for normal-use measurements; repeat with the probe to check containment. Accept a setting only if it improves the metric sought without degrading output.

**Method.** EGM round adapted to review of existing software using the [project standard](../2026-11-30/criterios.md) and [power-saving report](../../Ahorro-en-directo-2026-12-16.md). Three reviewers without conversation history completed reviews of implementation, capture architecture, and thermal policy. Their findings were checked against the sources. Convergence is not declared. ADB detected no phone. The application was neither installed nor modified.
