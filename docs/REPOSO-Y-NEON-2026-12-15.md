# OBS idle on the Samsung SM-S931B

On December 15, the local NEON version was observed with Qt, Eco mode, USB connected, battery at 13 %, no screen projection, and both output counters at zero. OBS was left in the background without changing the scene.

## interface and camera

For each sample set, the first top reading was discarded. The following readings cover three intervals of three seconds. Percentages are per-core thread usage. Records: `out/neon/idle-top.txt` and `out/neon/background-top.txt`.

| thread | OBS visible | second plano before of suspender camera |
|---|---:|---:|
| qtMainLoopThread | 40,3–45,6 % | 1,3–5,0 % |
| OBS-Camera2 | 2,3–2,6 % | 3,0–3,3 % |

The thermal profile limited the preview to 15 FPS. SurfaceFlinger recorded 47,9 and 47,3 presentations per second in two windows of 127 Qt-surface markers. That surface includes the interface, so its presentation rate is not the video's FPS. Visible meters request redraws every 50 ms. `simpleperf` could not attribute the cost to a specific function.

Camera2 opened the front camera at 1280 × 720 with a fixed 30–30 range, GPU delivery without copies, and no CPU readback. The activity paused at 08:03:36. At 08:04:06, CaptureService suspended the inputs and Android confirmed that the camera disconnected. The battery measured 42,0 °C when the app went to the background and 41,6 °C at 08:04:42. The thermal level remained at 2. Energy use was not measured, and the effects of brightness, USB charging, and camera hardware were not isolated.

## ARM64 audio test

The local executable `experiments/neon-audio/bench.cpp` compares loops equivalent to those in `android-sources.cpp` and `android-audio-monitor.cpp`. It was compiled with NDK 29 and Clang -O3, pinned to core 2. The order was alternated over 40 rounds per case after four warm-up rounds. Tests covered silence, PCM16 extremes, irregular sizes, and wraparound at the end of the stereo circular buffer. Medians from the second run, in nanoseconds per block, are in `out/neon/audio.csv`.

| Operation | Optimized C++ | NEON |
|---|---:|---:|
| Peak over 960 samples | 112 | 84 |
| Peak and RMS energy over 960 samples | 1025 | 233 |
| Stereo monitor, 192 frames | 564 | 134 |
| Stereo monitor, 1024 frames | 2989 | 665 |

The monitor combines contiguous-segment traversal with NEON. The entire difference is not attributed to vector instructions alone. RMS energy is needed only when avatar voice tracking is active. CPU-side YUV-to-RGBA conversion is another candidate for devices without the GPU path, but it was not measured here.

## Priorities for the next test

1. Measure and coordinate updates for the interface, meters, and horizontal and vertical previews. Compare the same scene with and without visible meters before attributing usage to them.
2. In Eco mode with no outputs, check Camera2 ranges and reduce the frame rate after inactivity if the device supports it. Restore the rate before recording, streaming, or using replay. Avoid changing exposure or frame rate during output.
3. Evaluate the audio improvements with monitoring or the avatar active. The microseconds saved per block do not, by themselves, explain the observed heat.
