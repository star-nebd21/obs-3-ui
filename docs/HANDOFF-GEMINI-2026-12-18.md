# Report and Handoff for Gemini · OBS Android (December 18, 2026)

## Summary to continue in Gemini

> Continue the OBS Android work from the `main` branch, which is already updated on GitHub. First read this document (`docs/HANDOFF-GEMINI-2026-12-18.md`) and [multimedia verification](VERIFICACION-MULTIMEDIA-2026-12-18.md). The OBS patch series now reaches `0051` (`51` patches and `171` inputs verified with no drift). The main APK (`org.obsandroid.port`) on the Samsung SM-S931B was updated with Zero-Copy OES, half-turn rotation, 9:16 preview before streaming, and WebM VP8/VP9 alpha support. It passed a 10-minute thermal test with both outputs active and Facebook visible at thermal level 0 (`56,73 %` CPU, `2,11 ms` average render time, `0` dropped frames). Follow the security rules: always test in `org.obsandroid.port.egmtest`, preserve the reference APK and user configurations, and do not upload secrets, personal data, or restricted-distribution binaries.

---

## 1. Executive summary of completed work (patches `0048`–`0051`)

### Work completed on December 18, 2026
1. **Phases 1 and 2 — hardware decoding and Zero-Copy OES (`0048` and `0049`):**
   - Added `AMediaCodec → AImageReader (AHardwareBuffer) → EGLImageKHR → GL_TEXTURE_EXTERNAL_OES` in `shared/media-playback` and `plugins/obs-ffmpeg`, with exact Codec2 cropping (`AMEDIAFORMAT_KEY_DISPLAY_CROP`), automatic fallback to ByteBuffer NV12 and FFmpeg software decoding, Gecko at 30 Hz, idle pauses in Flutter and Qt, and the Flutter general vertical canvas aspect-ratio fix (`1080×1920`).
2. **Phase 3 — rotation, inactive 9:16 preview, pause/seeking, and WebM alpha (`0050` and `0051`):**
   - **Patch `0050` (`0050-android-media-display-rotation-and-inactive-preview.patch`):**
     - Reads FFmpeg's display matrix (`av_display_rotation_get` / `displaymatrix`) and applies `0°`, `90°`, `180°`, and `270°` rotations in the OES shader (`u_turns` in `kFfOesVS`, swapping `out_w`/`out_h`) and in OBS's asynchronous paths.
     - Lets the auxiliary view (such as the 9:16 preview before vertical streaming starts) display the first frame of local sources with `restart_on_activate` / `close_when_inactive` without enabling Program or starting audio, and releases the file when the view is hidden.
     - Fixes seeking while paused and command processing during idle, and preserves source context during full decoding into the cache.
   - **Patch `0051` (`0051-android-webm-alpha-fallback.patch`):**
     - Preserves 8-bit alpha in WebM VP8/VP9 using FFmpeg's native path (decoding the `BlockAdditional` block, type 1, and matching it through `AV_CODEC_FLAG_COPY_OPAQUE`) when the build does not include `libvpx`.
   - **Multimedia test automation:** Added `scripts/test-media-preview-device.py` and `android/app/src/debug/java/org/obsandroid/port/MediaPreviewReceiver.java`.

---

## 2. Device status, installed APK, and verification

- **Device:** Samsung SM-S931B (ARM64). Select only the device listed by `adb devices -l` and use `adb -s $serial`.
- **installation main (`org.obsandroid.port`)**:
  - updated in-place with `out/artifacts/OBS-Android-Vertical-OES-Rotacion-20261218-arm64.apk`.
  - **SHA-256 verified directly on the device (`base.apk`):** `7DBC3DAF0C72C0897C9F2E6AC71D2682E77A22B28F603EA7F8FEF7DDB5123077`.
  - The test variant's 60 native libraries matched those in the main app.
  - The user's **17 configuration files** were identical before and after installation and testing (local backup encrypted in `out/thermal-rotacion-20261218/config-before.tar.dpapi`, with hashes in `before.json` / `installed.json`).
- **Limpieza**:
  - `org.obsandroid.port.egmtest` was uninstalled after the 10-minute test.
  - `adb reverse --list` was empty.
  - The original reference APK, `out/artifacts/OBS-Android-Estudio-Vertical-20261218-arm64.apk` (`8F3490F06A7804E438F594D695962B3389A46B4B9EC7AA1CF2DBD7E00BA6A1E8`), remains intact.
- **Political of publication in GitHub**:
  - Upload only source code, patches, tests, and sanitized documentation (no phone serial number, personal paths, scene names, credentials, or local APKs containing restricted-distribution components).

### Verificaciones automatizadas previous to the cierre
| verification | result |
|---|---|
| Patch manifest (`verify-patch-manifest.py`) | **51 OBS patches and 171 inputs verified** (0 drift) |
| Flutter analysis and tests (`dart analyze`, `flutter test`) | **No warnings · 25/25 tests passed** |
| Native C++ host tests (`session-gate`, `bitrate-policy`, `move-motion`, `uvc-frame-rate`, `preview-pacing`, `audio-buffer-policy`, `source-warmup-policy`) | **All PASS** |
| Java host tests (`ThermalBudgetTest`, `CadenceTest`, `SourceWorkBudgetTest`, `MobilePluginsTest`, `SecurityAndProtocolTest`) | **All PASS** (`DIRECTOR_MIDI_PASS`, `SRTLA_LOOPBACK_PASS`, `24` cadence simulations) |
| Multimedia device suite (`test-media-preview-device.py --rtmp --rtsp`) | **56/56 checks passed** (9:16 rotation, OES/ByteBuffer/cache, pauses/seeking, filters, WebM VP9 alpha `127/255`, RTMP/RTSP, Flutter keyboard, Flutter → Qt docks, and Qt streaming at 30 FPS) |

---

## 3. Results of the 600 s (10-minute) sustained thermal test

**Conditions:** An isolated copy of the collection and profile was used in `org.obsandroid.port.egmtest`, with five vertical links and looped playback. Both RTMP outputs were active simultaneously, targeting local FFmpeg receivers (`127.0.0.1` in `framecrc` mode, without recording content). The Gecko dock showed the Facebook login page (without signing in or copying cookies). The Samsung was connected over USB, and the main app `org.obsandroid.port` was inactive (`orig_main = 0,0 %`).

### 3.1. 600 s summary (`rotacion-facebook`)
| Metric | Horizontal (`1920×1080`) | Vertical (`720×1280`) |
|---|---:|---:|
| Frames received in the first 600 s | **18.000** (`1.800/min × 10`) | **18.000** (`1.800/min × 10`) |
| Total packets at shutdown (`~601,8 s`) | `18.052` | `18.059` |
| Average / minimum OBS FPS | **30,0 / 30,0 FPS** | **30,0 / 30,0 FPS** |
| Measured effective bitrate | `5.714,9 kbps` *(target 6000)* | `3.285,0 kbps` *(target 3500)* |
| Minimum / maximum frame interval | **`33 ms / 34 ms`** | **`33 ms / 34 ms`** |
| Late / omitted / dropped / reconnects | **0 / 0 / 0 / 0** | **0 / 0 / 0 / 0** |

- **Renderizado medio OBS**: **`2,11 ms`** (peak **`2,63 ms`**).
- **Average CPU (`test_main` / Gecko helper processes):** `56,73 %` / `3,40 %` (stable at `46,5–58,5 %` during minutes 2–8; Gecko activity peaked at `11,9–21,1 %` during minutes 9–10, raising `test_main` to `61–76 %` without affecting FPS or triggering a thermal warning).
- **Average RAM (`test_main` / Gecko):** `473,7 MB` / `514,2 MB` (maximum of 4 Gecko processes).
- **Maximum Android thermal level (`thermal_peak`):** `0` across 120 samples (level 1 was never reached).
- **Visible dock:** `295` of `301` samples while both outputs were active; the app was foregrounded in `118/120` samples.

### 3.2. Minute-by-minute results (`out/thermal-rotacion-20261218/Por-minuto.csv`)
| Min | Battery (°C) | SKIN surface (°C) | AP SoC (°C) | Thermal level | Frames H / V | OBS CPU (%) | Gecko CPU (%) | Average render (**ms) |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 0 | 37,0 | 37,9 | 42,7 | 0 | — | — | — | — |
| 1 | 37,5 | 37,7 | 41,2 | 0 | 1.800 / 1.800 | 64,88 | 0,26 | 2,044 |
| 2 | 37,2 | 37,4 | 40,6 | 0 | 1.800 / 1.800 | 53,98 | 0,13 | 2,136 |
| 3 | 36,9 | 37,0 | 39,7 | 0 | 1.800 / 1.800 | 58,49 | 0,00 | 2,270 |
| 4 | 36,8 | 36,9 | 39,9 | 0 | 1.800 / 1.800 | 57,45 | 0,03 | 2,285 |
| 5 | 36,9 | 37,1 | 40,3 | 0 | 1.800 / 1.800 | 50,55 | 0,23 | 2,212 |
| 6 | 36,9 | 37,1 | 40,4 | 0 | 1.800 / 1.800 | 49,46 | 0,12 | 2,165 |
| 7 | 36,9 | 37,2 | 40,4 | 0 | 1.800 / 1.800 | 46,50 | 0,02 | 2,056 |
| 8 | 37,0 | 37,2 | 41,2 | 0 | 1.800 / 1.800 | 49,18 | 0,00 | 2,155 |
| 9 | 37,3 | 38,2 | 45,1 | 0 | 1.800 / 1.800 | 61,19 | 11,89 | 1,934 |
| 10 | 37,9 | 38,0 | 42,4 | 0 | 1.800 / 1.800 | 76,34 | 21,07 | 1,845 |
| **Summary** | **37,0 → 37,9 (+0,9)** | **37,9 → 38,0 (+0,1, max 38,4)** | **42,7 → 42,4 (-0,3, max 45,1)** | **Max 0** | **18.000 / 18.000** | **56,73 avg** | **3,40 avg** | **2,11 avg (2,63 peak)** |

### 3.3. Historical comparison (600 s with dual output and Facebook visible)
| Test | Battery start → end (**max) | SKIN start → end (**max) | AP start → end (**max) | **`thermal_peak` | **`test_main` CPU avg | Average / peak render |
|---|---|---|---|---:|---:|---:|
| Referencia SW initial (`PLAN-GEMINI-NEON`) | `36,9 → 40,0 °C` (+3,1) | `38,0 → 40,6 °C` (+2,6) | `43,0 → 48,1 °C` (+5,1) | `1` (to 6m58s) | `~133 %` | `6,52 ms` |
| ByteBuffer `AMediaCodec` (`0048`) | `41,3 → 41,5 °C` (42,4) | `41,2 → 41,2 °C` (42,3) | `47,5 → 46,6 °C` (50,7) | `2` | `86,64 %` | `7,52 / 9,84 ms` |
| Zero-Copy OES (`0049`) | `39,4 → 40,7 °C` (40,7) | `40,2 → 40,4 °C` (40,7) | `46,3 → 44,7 °C` (46,8) | `1` | `68,02 %` | `3,19 / 4,96 ms` |
| **OES + rotation + WebM alfa (`0050`–`0051`)** | **`37,0 → 37,9 °C` (37,9)** | **`37,9 → 38,0 °C` (38,4)** | **`42,7 → 42,4 °C` (45,1)** | **`0`** | **`56,73 %`** | **`2,11 / 2,63 ms`** |

> **Important methodological limitation:** This run began with the Samsung cooler (`37,0 °C` battery temperature, compared with `39,4 °C` in `0049` and `41,3 °C` in `0048`), which explains some of the lower peak temperature and thermal level `0`. In addition, the dock showed the static Facebook login form (with less continuous activity than a live chat; Gecko peaked only during minutes 9–10). Even so, the lower `render_ms` (`2,11 ms`) and `test_main` CPU (`56,73 %`) confirm that patches `0050` and `0051` did not regress Zero-Copy OES.

### 3.4. Thread profile at `t=590 s` (`out/thermal-rotacion-20261218/trial-final/threads.txt`)
- `JNISurfaceTextu` (`obs_graphics_thread`): **`6,0 %`**
- Encoders HW (`Thread-31` `5,0 %`, `Thread-7` `2,8 %`, `NDK MediaCodec_` ×3 `6,7 %`): `~14,5 %`
- Flutter UI (`1.raster` `4,1 %`, `AndroidUI` `3,2 %`, `RenderThread` `1,7 %`, `OBS-FlutterCore` `1,4 %`): `~10,4 %`
- `audio-io: audio`: `4,3 %`
- `mp_media_thread` (×2 decodificadores activos H + V): **`1,7 % + 1,8 % = 3,5 %`**
- `rtmp-stream` (×2): `0.9 % + 0.9 % = 1.8 %`
- `:gpu` (`Renderer`): `2,4 %` (increased during minutes 9–10).

---

## 4. Remaining work for future sessions

1. **Thermal run with continuous chat activity (`--chat-port`) on `0050`–`0051`:** Confirm that thermal and CPU savings persist during constant GeckoView animation with the current patches.
2. **Complete Stinger transition with WebM alpha:** Patch `0051` validated the WebM VP9 source with a Stinger flag (`alpha = 127/255`), but the complete end-to-end Stinger transition and its sustained performance still need testing.
3. **Transformation-matrix edge cases:** Matrices for mirrored/reflected video or arbitrary angles other than `0°/90°/180°/270°`, and real external RTSP/RTMP network cameras, were outside the scope of this test.
4. **Next efficiency opportunities (if CPU usage can be reduced further from `56 %`):**
   - **Flutter UI (`~10,4 %`):** Check whether VU meters and the preview wake the rasterizer at 60/120 Hz while OBS delivers 30 FPS.
   - **Gecko with active chat:** Limit `:gpu` (`Renderer`) work without affecting interactivity or the keyboard.
   - **`audio-io: audio` (`4,3 %`):** Review mixing/resampling of inactive tracks and ARM NEON coverage.
5. **Local evidence (outside Git):**
   - Interactive HTML report and minute-by-minute table: `out/thermal-rotacion-20261218/Informe-Samsung.html`, `out/thermal-rotacion-20261218/Por-minuto.csv`, and `out/thermal-rotacion-20261218/validacion.json`.
   - Host validation logs: `out/thermal-rotacion-20261218/{host-tests,flutter-analyze,flutter-test,manifest}.log`.
   - Evidence for the 56/56 suite: `out/handoff-codex-20261218/`.
