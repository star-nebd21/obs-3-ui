# Rust and NEON for ARM64 audio and camera processing

The local `-PobsRustMedia=true` option enables Rust for PCM16 peak and energy measurement, monitor reads and writes, mix peak measurement, and CPU-based camera conversion. The mono VST input remains in C++ in both variants. To isolate PCM16 metering, use `-PobsRustLevels=true` instead. The functions operate on borrowed memory without allocations or additional threads. OBS retains control of monitor atomic indices, buffer lifetimes, the GPU, encoders, and transmission.

The default build uses C++ with NEON. For the experimental variant, install the Rust target `aarch64-linux-android` and make `rustc` available on PATH or in `out/rust-ab/tool/bin`. Run these commands from the project root after preparing the Android dependencies.

```powershell
. ./scripts/common.ps1
$env:JAVA_HOME = Resolve-JavaHome
New-Item -ItemType Directory -Force out/rust-ab | Out-Null
foreach ($variant in @('rust','cpp')) {
    $flags = @('-PwithNdi=true', "-PobsBuildRevision=media-20261215-$variant")
    if ($variant -eq 'rust') { $flags += '-PobsRustMedia=true' }
    ./android/gradlew.bat -p android :app:assembleDebug @flags
    if ($LASTEXITCODE) { throw "No se pudo compilar $variant" }
    Copy-Item android/app/build/outputs/apk/debug/app-debug.apk "out/rust-ab/$variant.apk" -Force
}
python -m pip install --target out/rust-ab/emu unicorn==2.1.4 pyelftools==0.33
python -B experiments/rust-levels/check.py
python -B experiments/rust-levels/media.py
```

## Initial verification, December 15, 2026

The results in this section predate the VST change. The current test checks that the Rust mono-mix symbol is not exported.

Both debug APKs with NDI passed signature verification. Unicorn runs the JNI libraries extracted from the APK and verifies that calls in the Rust variant reach the Rust code. The buffers end next to guard pages without allocating them.

- 760 PCM16 peak and RMS-energy cases compared with the mathematical reference.
- 1.177 monitor, mono-mix, and floating-point peak checks, including partial blocks, shared channels, gain, saturation, ring-buffer wraparound, and 32-bit position overflow.
- 336 camera rows compared byte for byte with C++, at widths from 2 to 4096 pixels, across four chroma-step combinations, BT.601 and BT.709, and full and limited ranges.

ARM64 instructions were counted under emulation, including the transitions into Rust. The tests used 1024 PCM16 samples, 1024 audio frames for the other cases, and one 1920-pixel BT.709 limited-range row with chroma step 2. Reports are in `out/rust-ab/levels.json` and `out/rust-ab/media.json`.

| Operation | C++ | Rust |
| --- | ---: | ---: |
| PCM16 peak | 783 | 535 |
| PCM16 peak and energy | 1299 | 1053 |
| Monitor write | 9220 | 1561 |
| Monitor read | 7190 | 4123 |
| Mix peak | 12292 | 4108 |
| Mono VST input | 1557 | 1107 |
| CPU YUV420-to-RGBA conversion | 80692 | 27904 |

Vector instructions can take several cycles. Comparing time, temperature, and resource use requires running both APKs on the same phone with equivalent scenes and conditions. Camera conversion is used only when receiving YUV planes on the CPU; the direct GPU path bypasses this work. RMS calculation depends on the avatar, while the monitor and VST require their filters to be enabled. Local audio-and-video streaming and recording on Android still need verification.

## Initial ADB tests on Samsung SM-S931B, December 15, 2026

The first comparison used the main APK, 0.6.0+mean-20261215-rust. While idle, Qt set the preview to 6 FPS and the camera to 15 FPS. CPU time for the main process was measured from `/proc/PID/stat` at 100 ticks/s. Over 12 seconds, it used the equivalent of 31 % of one core. After the app moved to the background, the camera returned to 30 FPS before being released roughly 30 seconds later. During that transition, the process used 21 % of one core. A six-second sample after release showed 4 %, with the isolated test running in parallel. Secondary processes are excluded.

The isolated test used `-PegmRegressionApp=true` and `-PwithNdi=true` for both builds, and `-PobsRustMedia=true` only for Rust. Each `libobs-android-jni.so` matched the corresponding main APK by SHA-256. The test ran `scripts/test-performance-device.py --mode vertical --seconds 24 --package org.obsandroid.port.egmtest`. Both variants delivered 30 FPS, with zero RTMP drops and zero decoding errors across five files each. The run used two horizontal outputs, two vertical outputs, and one horizontal recording with audio. No video was encoded on the CPU. The isolated package was removed afterward.

| Variant | Median render time from the third sample | Maximum PSS | Battery temperature during the test | Maximum thermal state |
| --- | ---: | ---: | ---: | ---: |
| Rust | 1,208 ms | 479 MB | 36,3 to 37,8 °C | 0 |
| C++ | 1,272 ms | 441 MB | 37,8 to 37,8 °C | 0 |

Local reports: `out/performance-checks/vertical-20261215-132436` and `vertical-20261215-132603`. The runs were separated by variant, in that order, with USB charging and different initial temperatures. They do not support attributing thermal, memory, or battery-life differences to Rust.

The independent `device.cpp` microbenchmark uses the same native source code with O3 optimization. To reproduce it, run `experiments/rust-levels/build-device.ps1` from the project root, use `adb push` to copy `out/rust-ab/device` to `/data/local/tmp`, enable execution, and pass CPU index 3 or 7 as an argument. Each operation uses two warm-up rounds and 16 pairs with alternating order. Thread CPU time is measured on synthetic data with reused buffers. Results are median relative reductions per pair. CSV files: `out/rust-ab/core3.csv` and `out/rust-ab/core7.csv`.

| Operation | CPU 3 | CPU 7 |
| --- | ---: | ---: |
| PCM16 peak | 30,9 % | 45,5 % |
| Peak and energy | 41,9 % | 44,8 % |
| Monitor write | 62,4 % | 65,2 % |
| Monitor read | 27,9 % | 21,5 % |
| Mix peak | 85,6 % | 88,4 % |
| Mono VST | −3,0 % | 0,3 % |
| CPU YUV420-to-RGBA row | 59,9 % | 57,3 % |

The mono VST input has no consistent advantage. The new benchmark measures two C++ builds as controls for that row. The camera row represents only the CPU path. Measurements of individual functions do not predict overall savings.
## RAM and mono-mix review, December 15, 2026

Version `0.6.0+ram-20261215-rust-b` retains Rust with NEON for operations that improved on both cores. Mono VST mixing returns to C++. All 2.273 checks were repeated against the ARM64 libraries and produced the expected result. The mono code executed 1.557 instructions in both builds. Both browser audio tests passed, including buffer reuse when the block size changes.

The initial 38 MiB difference between peak values compared a first Firefox profile startup with one that was already initialized. To investigate, only the isolated test package was freshly installed for the new-profile tests. For repeat runs, the process was closed while its data was retained. Tests used 30 seconds of horizontal recording and four local RTMP destinations with a test page: two horizontal and two vertical. Memory figures are the main process's PSS, as reported by the app, rounded to whole MiB, with a cache of about three seconds. They exclude secondary processes. The median covers the second half of each test.

| Variant and profile | Peak | Median | Folder under out/performance-checks |
| --- | ---: | ---: | --- |
| Previous Rust, new profile | 485 | 423 | vertical-20261215-132841 |
| Previous Rust, reused profile | 405 | 399 | vertical-20261215-132949 |
| Previous C++, new profile | 480 | 417 | vertical-20261215-133057 |
| Rejected setting, new profile | 478 | 474 | vertical-20261215-133323 |
| Updated Rust, new profile | 483 | 420 | vertical-20261215-133522 |
| Updated Rust, reused profile | 399 | 395 | vertical-20261215-133832 |

Independent sampling of `/proc/PID/smaps` in the test package showed that private-dirty memory for `[anon:js-gc-heap]` with a new profile reached 101,8 MiB in C++ and 65,8 MiB in the final build. In the latter, it returned to 10,1 MiB in the next sample and remained between 9 and 10 MiB with the reused profile. That breakdown was not measured during the first startup of the previous Rust build. Sampling rates and the times of each peak differ. The initial 38 MiB gap did not recur when equivalent profiles were compared. The total-memory peak on first startup remains. A single run per condition does not demonstrate sustained improvement or rule out slow leaks.

The JavaScript collection threshold was lowered, and Gecko's Remote Settings worker wait was shortened to 1,5 seconds after operations finish. The rejected setting changed heap growth without shortening that wait. PCM and Base64 buffers are reused; the capture bitmap is released after PixelCopy completes when the source is hidden; and temporary CPU storage is returned when the hardware buffer is recovered. Garbage collection is not forced, and the pages' maximum size is not limited.

Both final tests maintained 30 FPS and recorded no RTMP drops. The phone was charging over USB and reported thermal state 1. The main APK retained its data, launched in Qt, and was left in the background with the camera released. Streams were local and ran in the auxiliary package using the same JNI library; the package was removed after output verification.
