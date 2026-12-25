# Licenses and provenance

## Effective license of the combined work (`GPL-3.0-or-later`)

Upstream `obs-studio` is licensed under `GPL-2.0-or-later` (see the original text in `COPYING` / `upstream/obs-studio/COPYING`). However, the Android APK combines `libobs` and `GPL-2.0-or-later` plugins with components under **`LGPL-3.0-or-later`** (FFmpeg built with `--enable-version3` to link Mbed TLS), **`GPL-3.0-or-later`** (`waveform`), **`LGPLv3`/`GPLv3`** (Qt 6.9.3), **`Apache-2.0`** (Mbed TLS 3.6.8, MediaPipe Tasks Vision, AndroidX), and **`MPL-2.0`** (GeckoView, Haivision SRT).

Under the FSF's license-compatibility rules, **binary distributions of the resulting combined work must be governed by `GPL-3.0-or-later`**. The APK must be accompanied by the GPLv3 text, third-party notices in `assets/licenses/`, and access to the corresponding source code, including patches, `source-lock.json`, `dependencies-lock.json`, and build scripts. Original source files in this repository retain `SPDX-License-Identifier: GPL-2.0-or-later`, which is compatible with GPLv3+.

> [!WARNING]
> **Publication blocker:** The `Biblia RV1909` text (`BibleDatabase.java` / assets) requires documentary verification of the transcription's exact provenance and notices before redistributing a public APK.

## Component and license inventory

| Component | License or provenance to retain |
| --- | --- |
| `obs-studio` / `libobs` | `GPL-2.0-or-later` (`upstream/obs-studio/COPYING`, commit in `source-lock.json`) |
| FFmpeg `8.0.1` | **`LGPL-3.0-or-later`** (`scripts/build-ffmpeg.sh`: `--disable-gpl --disable-nonfree --enable-zlib --enable-mbedtls --enable-version3`) |
| x264 (`0480cb05...`) | `GPL-2.0-or-later` (linked into `libobs-x264.so`) |
| jansson `2.14` / SIMDe `0.8.2` / Uthash `2.3.0` | `MIT` / `MIT` / `BSD-1-Clause` |
| Mbed TLS `3.6.8` | `Apache-2.0` |
| Haivision SRT `1.5.4` | `MPL-2.0` |
| librist `v0.2.9` | `BSD-2-Clause` |
| LuaJIT `2.1` | `MIT` (`libluajit-5.1.so`) |
| curl `8.11.1` | `curl` license |
| nlohmann/json `3.11.3` | `MIT` |
| Qt `6.9.3` | `LGPL-3.0-only` / `GPL-3.0-only`, depending on installed modules |
| Flutter / Dart Engine `3.44.4` / `3.12.2` | `BSD-3-Clause` |
| Mozilla GeckoView ARM64 `148.0.20260309125808` | `MPL-2.0` (revision `15542f265e9e...`, notices in `assets/licenses/geckoview/`) |
| MediaPipe Tasks Vision `0.10.35` + TFLite models | `Apache-2.0` (notices and SHA-256 in `assets/licenses/mediapipe/`) |
| LibVLC Android `3.7.8` *(when included)* | `LGPL-2.1-or-later` / VideoLAN notices in the AAR |
| `obs-advanced-masks` / `obs-stroke-glow-shadow` / `obs-composite-blur` / `obs-source-clone` / `obs-downstream-keyer` | `GPL-2.0-or-later` (notices in `assets/licenses/`) |
| `waveform` (`0af3367d...`) + `FFTW 3.3.11` | **`GPL-3.0-or-later`** + **`GPL-2.0-or-later`** (`assets/licenses/waveform/`) |
| `html-source` (`0e810117...`) | `GPL-2.0-or-later` (`assets/licenses/html-source/`) |
| `advanced-scene-switcher` `1.37.2` *(optional `-WithSceneSwitcher`)* | `GPL-2.0-or-later` + `json`/`asio`/`websocketpp` notices in `assets/licenses/advanced-scene-switcher/` |
| OMT (`omtplugin`, `libomtnet`, `libvmx`) *(optional `-WithOmt`)* | `MIT` (notices in `assets/licenses/omt/`) |
| Three.js, PixiJS, `@pixiv/three-vrm`, `@pixiv/three-vrm-animation` `3.1.2` | `MIT` (assets in `vtuber/lib/`) |
| Inochi2D (`.inp` / `.inx`) | Custom JavaScript/Canvas2D reader; no third-party code is redistributed |
| Open-Meteo (optional external API) | `CC-BY-4.0` for weather data when the user enables automatic weather |
| VDO.Ninja (optional external service) | Configurable remote URL; VDO.Ninja code is not redistributed |
| Biblia RV1909 | Reina-Valera 1909 — **verify the transcription's provenance before publication** |

## Required exclusions from distributable builds

- **Proprietary NDI runtime (`libndi.so`):** excluded by default and **blocked in `Release` builds** by both `android/app/build.gradle.kts` and `scripts/build-apk.ps1`. Users can import it separately through the on-device selector.
- **Live2D Cubism Core (`live2dcubismcore.min.js`):** explicitly excluded by `stageDistributableAssets` (`build.gradle.kts`). Users may import it locally on the device if they have a Live2D license.
- This derivative is not presented as an official `obsproject` product.
