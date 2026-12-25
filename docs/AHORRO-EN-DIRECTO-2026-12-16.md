# Lower load while streaming on Android

ARM64 debug APK `0.7.0+live-eco-20261216`: `out/artifacts/OBS-Android-Live-Eco-20261216.apk`. It was built with RustMedia and NDI. Output resolution, FPS, and bitrate settings are preserved, as are the encoder's existing thermal and network policies.

## preview

In the visible Qt studio, after 12 seconds without interaction, when an output or screen capture is active, only the preview is limited. Touch and keyboard input restore the interactive frame limit. If a USB camera is active or the floating panel is expanded, interactive behavior is maintained. The 5 FPS idle rate remains reserved for cases with no activity that requires inputs to stay awake.

| Effective thermal level | Monitor without interaction | Monitor with Eco |
| --- | ---: | ---: |
| 0 | 15 FPS | 10 FPS |
| 1 | 12 FPS | 10 FPS |
| 2 | 10 FPS | 10 FPS |
| 3 or superior | 6 FPS | 6 FPS |

The effective level includes Android's forecast and battery-saver state. The new monitor mode does not reduce the frame rate of cameras or web sources. Qt draws meters at 10 Hz when the preview runs between 7 and 15 FPS, and at 5 Hz below that range. Audio processing continues. The engine avoids enabling the graphics context for preview surfaces when none needs to be drawn. Resize, first-frame, and color-space changes take priority.

## libobs textures

Patch `0041-android-live-efficiency.patch` initially reserves four RGBA-encoding textures per mix. The queue can grow to ten when full. If growth fails, OBS frame duplication is preserved and further growth is suspended until the encoder restarts. The P010 path keeps its previous reservation.

When the canvas and output have the same dimensions, an additional scaling texture is avoided. At 1920 × 1080 with four bytes per pixel, the six initially avoided textures amount to 47,46 MiB, and the scaling destination to 7,91 MiB. These figures are theoretical pixel-buffer sizes. Physical allocation, driver compression, and queue growth can change observed usage.

When scaling to an RGBA output, the encoder can receive the scaled texture directly when one becomes available. Synchronization barriers and fallback copies remain in place for the original scene, simultaneous unencoded captures, and frames that are repeated more than once.

## Checks

- The ARM64 builds of libobs and Qt and the APK completed. The APK v2 signature is valid. The packaged libobs and Qt build identifiers match the generated binaries.
- `python scripts/verify-patch-manifest.py --local-source out/src/obs-studio` verified 41 patches and 130 inputs.
- `scripts/test-thermal-policy.ps1` and `scripts/test-source-performance.ps1` passed on Windows. The queue test uses simulated textures. Qt's local timer simulation checked touch input, USB, remote start, idle, and return to the foreground. Log: `out/live-budget/transitions.log`.
- ADB did not detect a phone. Installation and sustained device comparison remain pending. Repeat the same scene with and without scaling, horizontal and vertical outputs, and simultaneous captures. Compare initial and final temperatures, thermal state, CPU, GPU, PSS, dropped frames, and decoding under the same brightness, charging, network, and duration conditions.
