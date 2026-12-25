# Local test of transparency and buffers on the Samsung SM-S931B

The installed version is 0.6.0+neon-20261215-main. The `libobs-android-jni.so` library matches the one in the isolated NEON APK. Its SHA-256 is `47cca06697a5dd8b47d942ce4056a5b28ea52474003265f0711b7bd752f0c615`.

## Bitmap delivery to the engine

VisualSourcePluginTestActivity starts the engine and measures `submitBitmap` using synthetic 720 × 1280 planar images. The measurement includes locking, transparency processing, copying, and unlocking; it excludes page generation, final rendering, and encoding. Each round discards the first 8 submissions and measures 48 per mode. The variants were alternated at the same optimization level. The reference is the scalar implementation rebuilt with -O3. Times are medians in milliseconds.

| Round | Single page | Double HTML | Initial battery temperature |
|---|---:|---:|---:|
| scale | 1,593 | 1,111 | 40,6 °C |
| NEON | 0,240 | 0,373 | 40,1 °C |
| scale | 2,145 | 1,318 | 41,4 °C |
| NEON | 0,230 | 0,350 | 41,5 °C |

All four valid rounds passed checks for HTML pixels, automatic dimensions, local and HTTP reloads, source controls, and Waveform response. A failed installation during APK copying was discarded and repeated. Reports: `out/neon/{scalar,simd-2,scalar-2,simd}.json`. To reproduce, build `:app:assembleDebug` with `-PegmRegressionApp=true` and `-PobsAlphaScalar=true` or `false`. Save each APK separately and run `scripts/test-visual-source-plugins-device.ps1` with `-Serial` and `-ApkPath`.

The independent test `experiments/rust-alpha/run.py --neon` compares the integrated implementation with the code from commit 763145e. The output bytes matched, including padded rows and widths that require processing leftover pixels.

## Rust experiment

`experiments/rust-buffers/run.py` runs loops on phone core 2 that are equivalent to AAudio monitoring and RGBA row copies, with 60 paired measurements per case. The outputs matched byte for byte. Medians are in microseconds per operation.

| Case | C++ | Rust |
|---|---:|---:|
| Stereo monitor, 192 frames | 0,475 | 0,415 |
| Stereo monitor, 1024 frames | 2,533 | 2,353 |
| RGBA copy, 720 × 1280 | 157,34 | 157,68 |
| Copy with vertical flip | 161,93 | 162,47 |

Rust was not added to the APK. The audio differences are below 0,2 microseconds per block. These results do not support estimates of battery life, sustained temperature, or FPS while streaming. The battery remained at 12 % with USB connected, and the thermal state varied during the test.
