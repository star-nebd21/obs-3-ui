# Handoff for Codex · OBS Android (December 18, 2026)

> **Historical record.** See the [Gemini handoff](HANDOFF-GEMINI-2026-12-18.md) for the more recent installation and later test results. The [playback and dock verification](VERIFICACION-MULTIMEDIA-2026-12-18.md) covers patches 0050 and 0051.

## Summary to paste into Codex

> Continue the local OBS Android work on Windows (`%USERPROFILE%\Downloads\obs port`). Read this document (`docs/HANDOFF-CODEX-2026-12-18.md`) and `docs/PLAN-GEMINI-NEON-2026-12-18.md` first. The previous session completed the thermal optimization (ByteBuffer `AMediaCodec` and zero-copy `AMediaCodec → AImageReader / AHardwareBuffer → EGLImageKHR → GL_TEXTURE_EXTERNAL_OES`, Gecko at 30 Hz, and idle pauses in Flutter and Qt), fixed multimedia sources freezing after frame 0, and corrected the general vertical canvas aspect ratio (`1080×1920`) in Flutter. Everything was built, verified in isolated 180 s and 600 s tests, synchronized in patches `0048` and `0049` (`49` patches / `171` inputs with no drift), and installed in `org.obsandroid.port` with the user's approval. Review the pending items (OES rotation metadata, vertical preview with `close_when_inactive`, Qt keyboard/streaming verification, and possible additional Flutter/audio savings) before changing code. Follow the security rules: test only in `org.obsandroid.port.egmtest`; do not run `git reset --hard`, `git clean`, or `push`; and do not overwrite the reference APK.

---

## 1. current status of the workspace and of the device

- **Workspace**: `%USERPROFILE%\Downloads\obs port` (Windows PowerShell 5.1, rama `main`).
- **Physical test device:** Samsung SM-S931B (ARM64). Select only the device listed by `adb devices -l` and use `adb -s $serial` in every command.
- **application main instalada (`org.obsandroid.port`)**:
  - Updated in place, with the user's explicit approval, to the **Zero-Copy OES** build (`OBS-Android-Estudio-Vertical-Thermal-OES-20261218-arm64.apk`).
  - Fourteen configuration files were verified by comparing their SHA-256 hashes before and after installation.
  - `org.obsandroid.port.egmtest` was uninstalled, and `adb -s $serial reverse --list` was empty.
- **APKs en `out/artifacts/` (18/12/2026)**:

| file | purpose / package | Tamañor | SHA-256 |
|---|---|---:|---|
| `OBS-Android-Estudio-Vertical-20261218-arm64.apk` | **Referencia original (no sobrescribir ni delete)** (`org.obsandroid.port`) | 263.968.399 B | `8F3490F06A7804E438F594D695962B3389A46B4B9EC7AA1CF2DBD7E00BA6A1E8` |
| `OBS-Android-Estudio-Vertical-Thermal-20261218-arm64.apk` | Hito intermedio: ByteBuffer `AMediaCodec` + fix BSF + fix lienzo vertical Flutter (`org.obsandroid.port`) | 273.041.353 B | `75A0F0E163E051A85E835AA745B139EA3C623318B05D8E18BD19898C99C9C950` |
| `OBS-Android-Estudio-Vertical-Thermal-OES-20261218-arm64.apk` | **Latest build installed on the phone**: Zero-Copy OES + exact Codec2 cropping + previous improvements (`org.obsandroid.port`) | 223.497.432 B | `107329B8FD4EAE9EB52EDCD883A9601E90E69A5E6FE95B3B65130300FBF80D03` |
| `OBS-Android-Thermal-OES-egmtest-20261218-arm64.apk` | Variante aislada usada en the benchmarks OES (`org.obsandroid.port.egmtest`) | 223.497.412 B | `0634590AEA906B52D7FE727F9279FCBEE65169E00790552B3D664A3EAC21B364` |
| `OBS-Android-Thermal-Opt-egmtest-20261218-arm64.apk` | Variante aislada previous (ByteBuffer, `org.obsandroid.port.egmtest`) | 263.981.771 B | `161669E49132B0A6874FC6067418681E6CF600530B25EE3644CA007BD2DD38E6` |

- **state of parches OBS (`out/src/obs-studio`)**:
  - `python scripts/verify-patch-manifest.py --local-source upstream/obs-studio --check-local-tree out/src/obs-studio` → **`Verified 49 OBS patches and 171 manifest entries.`** (0 drift).
- **note of entorno Windows / Gradle**:
  - the JDK by default of the system is Java 25, incompatible with Gradle 8.13 (`FAILURE: 25.0.2`). for build Gradle use always `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"`.
  - `cmake.exe` no is en `PATH`; use `$env:LOCALAPPDATA\Android\Sdk\cmake\3.22.1\bin\cmake.exe` against the directory of build `out/libobs-arm64`.
  - In PowerShell 5.1, avoid `python -c` with nested quotes or redirecting binary output with `>` (which converts stdout to UTF-16LE).

---

## 2. Implemented and fixed in this session

### 2.1. Fixing the general vertical canvas aspect ratio in Flutter (`1080×1920`)
- **Problem reported by the user:** When the general canvas (`baseW × baseH`) was changed to vertical (`1080×1920`) in Flutter (not the 9:16 vertical plugin), all scenes and sources appeared horizontally compressed by about 3.16×.
- **Root cause:** `obs-session.cpp` (`draw_external_program`) and `obs-flutter-engine.cpp` (`draw_flutter_studio_preview`) pillarboxed `baseW×baseH` inside a fixed horizontal `SurfaceTexture` (`1280×720` / `960×540`), and Flutter's `Texture` widget then squeezed that buffer into `AspectRatio(baseW / baseH)`.
- **changes**:
  - `flutter_ui/lib/main.dart`: Added `previewTextureSizeForCanvas(baseW, baseH, maxEdge: ...)` (returns `720×1280` / `540×960` for a vertical general canvas), safe detach/reattach when `baseW×baseH` changes at runtime, and proportional height for the vertical preview card (`LayoutBuilder`, capped at `34 %` of the screen).
  - `flutter_ui/test/preview_aspect_test.dart`: Added unit tests.
  - **Validation:** `dart analyze lib test` completed without warnings, and `flutter test --no-pub -r expanded` passed (`25/25`). The `flutter_release:1.0` AAR was rebuilt and integrated into the APK.

### 2.2. Reproducible telemetry and isolated thermal benchmark harness
- `android/app/src/debug/java/org/obsandroid/port/ThermalTelemetryReceiver.java` and its registration in `android/app/src/debug/AndroidManifest.xml`: debug/regression-only receiver that samples compact OBS metrics (`flutterGetStateCompact()`, `vertical.stats`) every 2 s and can start/stop both loopback outputs (`start_both` / `stop_both`) without exposing secrets or the full configuration.
- `scripts/test-thermal-dual-output.py`: runs reproducible tests in `org.obsandroid.port.egmtest` with local FFmpeg receivers at `127.0.0.1` (`-f framecrc`, without recording media), a local animated-chat server (`--chat-port`), real HAL sampling from `dumpsys thermalservice` / `dumpsys battery` every 5 s, per-process/TID thread breakdown, and security thermal cropping.

### 2.3. Thermal optimization, Phase 1: hardware `AMediaCodec` decoding (ByteBuffer) + Gecko at 30 Hz + idle pauses + Qt foreground
- `patches/obs-studio/0048-android-mediacodec-media-playback.patch` (on `shared/media-playback/media-playback/{decode.h,decode.c,media.c}`):
  - NDK hardware `AMediaCodec` decoding for H.264/HEVC 8-bit 4:2:0 with AVCC/HVCC → Annex-B conversion (`h264_mp4toannexb` / `hevc_mp4toannexb`), `AMEDIAFORMAT_KEY_FRAME_RATE`, automatic fallback to FFmpeg software decoding for unsupported formats or stalls (`>45` packets without output), and idle pauses for local looped files when the app is hidden and no outputs are active.
  - **Critical fix for video freezing after frame 0:** `av_bsf_send_packet(bsf, d->pkt)` empties `d->pkt` (`size = 0`), which returned `0` to `mp_decode_next`, set `d->eof = true`, and caused premature EOS (`buffers after EOS ignored (33333 us)`). Fixed by saving `orig_pkt_size` and passing a referenced copy with `av_packet_ref(d->android_bsf_pkt, d->pkt)`. In addition, `mp_decode_flush` transparently recreates `AMediaCodec` and `AVBSFContext` when `d->android_mc_used == true`, avoiding stalls when restarting 30-second loops.
- `android/app/src/main/java/org/obsandroid/port/CustomBrowserDockManager.java`: fija `layout.frame_rate = 30` en GeckoView and adds `hasVisibleDock()` without bloqueos.
- `android/app/src/main/java/org/obsandroid/port/QtObsActivity.java`: adds llamadas to `NativeBridge.setAppForeground(true/false)` en `onResume()` / `onPause()` for that the mode reposo funcione also en Qt.

### 2.4. Thermal optimization, Phase 2: zero-copy `AMediaCodec → AImageReader (AHardwareBuffer) → EGLImageKHR → GL_TEXTURE_EXTERNAL_OES`
- `patches/obs-studio/0049-android-mediacodec-zero-copy-oes.patch` + `android/source-manifest.json` (`49` parches OBS, `171` inputs):
  - **`libobs/obs.h` and `libobs/obs-source.c`**: exports en Android `obs_source_get_async_width`, `obs_source_get_async_height` and `obs_source_render_async_video_default` for that `ffmpeg_source` delegue without changes cualquier source no-OES (stingers, track mattes, `linear_alpha`, WebM/VP9, fallback SW).
  - **`shared/media-playback/CMakeLists.txt` and `media-playback/{media-playback.h,media.h,decode.h,decode.c,media.c}`**:
    - Enlaza `mediandk` and `android`.
    - Estructura ref-counted `mp_android_reader_ref` + `mp_android_oes_frame` with `atomic_int` that garantiza that `AImage_delete` always corre **before** of `AImageReader_delete` en bucles, seeks and cierre.
    - Jerarquíto automatic of 3 levels:
      1. **Tier 1 (zero-copy OES):** `AImageReader_newWithUsage(w, h, AIMAGE_FORMAT_PRIVATE, AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE, 5, &reader)` + `AMediaCodec_configure(..., win, NULL, 0)` (without forcing `COLOR_FormatYUV420SemiPlanar`). Delivery **`AHardwareBuffer` víto callback **`v_oes_cb` in **`mp_media_next_video` to the timestamp exact of **`mp_media_sleep` with zero copy in CPU.
      2. **Tier 2**: ByteBuffer NV12 `AMediaCodec`.
      3. **Tier 3**: FFmpeg SW.
    - **cropping exacto Codec2 (`1920×1080` and `1080×1920`)**: en `android_mc_update_format` reads `AMediaFormat_getRect(fmt, AMEDIAFORMAT_KEY_DISPLAY_CROP, &cl, &ct, &cr, &cb)` (Codec2 en NDK API 28+ no uses the 4 keys `crop-*` int32), with respaldo to `crop-left/top/right/bottom` and to `stream->codecpar->width/height`, recortando limpiamente the 8 px of relleno macroblock (`1920×1088 → 1920×1080`, `1088×1920 → 1080×1920`).
  - **`plugins/obs-ffmpeg/cmake/android.cmake` and `plugins/obs-ffmpeg/obs-ffmpeg-source.c`**:
    - Enlaza `EGL`, `GLESv3`, `android`.
    - adds `OBS_SOURCE_CUSTOM_DRAW`, `.get_width`, `.get_height` and `.video_render` en `#ifdef __ANDROID__`.
    - Runtime GLES3 by `EGLContext` (recrea shader/FBO/tex to the change between Flutter and Qt) that makes to unique blit GPU by new fotograma decodificado (`eglCreateImageKHR(EGL_NATIVE_BUFFER_ANDROID)` transitorio → `glEGLImageTargetTexture2DOES` → fullscreen triangle with `u_uv_rect` → `s->oes_tex` `GS_RGBA` → `eglDestroyImageKHR`).
    - the `EGLImageKHR` transitorio evita metadatos UBWC obsoletos en Qualcomm Adreno and evita clavar slots of the `BufferQueue`; retener 1 `s->oes_cur` until the next blit deletes tearing without use `glFinish()`.
    - Luego `gs_draw_sprite(s->oes_tex)` participa normalmente en transformaciones, transiciones, filters, sRGB and doble lienzo.
- **Binarios compilados and sincronizados**: `out/libobs-arm64/libobs/libobs.so` and `out/libobs-arm64/plugins/obs-ffmpeg/libobs-ffmpeg.so` are copiados en `out/android/jniLibs/arm64-v8a/`.

---

## 3. Benchmarks medidos (doble output H `1080p30 6000 kbps` + V `720p30 3500 kbps`)

All ByteBuffer (`out/thermal-session-20261218-retest/`) and Zero-Copy OES (`out/thermal-session-20261218-oes/`) runs were performed with `org.obsandroid.port` stopped (`orig_main = 0.0 %`); real playback was verified continuously at 30 FPS on both canvases.

### 3.1. 180 s test with animated chat (Gecko visible)
| Metric | SW baseline (`trial-C`) | ByteBuffer `AMediaCodec` (`D2-real`) | **Zero-Copy OES (`D2-oes`)** | OES delta vs. ByteBuffer |
|---|---:|---:|---:|---:|
| `test_main` CPU avg | `150,47 %` | `90,81 %` | **`88,34 %`** *(stable `73–86 %`)* | `-2,5 pts` (`-41,3 %` vs SW) |
| `test_gecko` CPU avg | `34,24 %` | `36,71 %` | **`30,02 %`** | `-6,7 pts` |
| `render_ms` avg / peak | `6,04 / 7,78 ms` | `4,22 / 5,48 ms` | **`2,27 / 3,22 ms`** | **`-46,2 %` avg / `-41,2 %` peak** |
| RAM `test_main` RSS avg | `716,5 MB` | `465,5 MB` | **`315,9 MB`** | **`-149,6 MB` (`-32,1 %`)** |
| BAT / SKIN / AP delta | `+2,3 / +2,2 / +4,0 °C` | `+1,3 / +1,1 / +1,9 °C` | **`+1,4 / +1,1 / +0,1 °C`** | AP `44,5 → 44,6 °C` |
| `thermal_peak` | `1` | `2` | **`0`** | without throttling |
| RTMP H / V / Drops | `30 FPS`, `0` | `30 FPS`, `0` | **`30,0 FPS`, `0` drops**, `max_gap 34 ms` | `20` inicios/ciclos OES, `0` errors |

### 3.2. 600 s (10 min) test with Facebook panel
| Metric | SW baseline (ref.) | ByteBuffer `AMediaCodec` (`E-real`) | **Zero-Copy OES (`E-oes`)** | OES delta vs. ByteBuffer |
|---|---:|---:|---:|---:|
| `test_main` CPU avg | `~133 %` | `86,64 %` | **`68,02 %`** *(stable `65–71 %`)* | **`-18,62 pts` (`-21,5 %`; `-48,9 %` vs SW)** |
| `test_gecko` CPU avg | — | `0,53 %` | **`1,18 %`** | ~1 % |
| `render_ms` avg / peak | `>6 ms` | `7,52 / 9,84 ms` | **`3,19 / 4,96 ms`** | **`-57,6 %` avg / `-49,6 %` peak** |
| RAM `test_main` RSS avg | `~730 MB` | `454,7 MB` | **`249,6 MB`** | **`-205,1 MB` (`-45,1 %`)** |
| AP SoC avg / peak / fin | — | `47,14 / 50,7 / 46,6 °C` | **`44,62 / 46,8 / 44,7 °C`** | **`-2,52 °C` avg / `-3,9 °C` peak** |
| SKIN avg / peak | — | `41,51 / 42,3 °C` | **`40,14 / 40,7 °C`** | **`-1,37 °C` avg / `-1,6 °C` peak** |
| BAT avg / peak | — | `41,84 / 42,4 °C` | **`40,24 / 40,7 °C`** | **`-1,60 °C` avg / `-1,7 °C` peak** |
| `thermal_peak` | — | `2` | **`1`** | without throttling moderado |
| RTMP H / V (`1800/min × 10`) | — | `18054 H / 18061 V`, `0` drops | **`18051 H / 18063 V`, `0` drops** | `30,0 FPS`, `max_gap 34,0 ms` |

### 3.3. Thread profile at `t=590 s` (600 s Facebook, `trial-E-600s-facebook-oes/threads.txt`)
- `JNISurfaceTextu` (`obs_graphics_thread`): **`18,6 % → 7,3 %`** (`-60,8 %`).
- `mp_media_thread` (×2 decodificadores activos H + V): **`11,2 % (5,6 + 5,6) → 4,0 % (2,0 + 2,0)`** (`-64,3 %`).
- Encoders HW (`Thread-7` 5,1 % + `Thread-5` 3,8 % + `NDK MediaCodec_` ×2 6,5 %): `~15,4 %`.
- Flutter UI (`1.raster` 6,1 % + `1.raster` 1,2 % + `AndroidUI` 2,6 % + `OBS-FlutterCore` 2,0 %): `~11,9 %`.
- `audio-io: audio`: `4,7 %`.
- `rtmp-stream`: `~2.0 %`.
- Contadores of salud logcat en 600 s: **`48` ciclos `ZERO-COPY OES active`**, **`0` `buffers after EOS ignored`**, **`0` `audio is lagging`**, **`0` `falling back to SW`**.

### 3.4. Visual and regression checks completed
- **Horizontal (`1920×1080`) and vertical (`1080×1920`) visuals:** correct orientation (no vertical inversion), exact cropping without green or black bands, faithful BT.709 colors, smooth motion in 30 s loops, and correct fades and transitions.
- Linked scenes and Studio Mode were verified with three horizontal scenes and their vertical counterparts.
- **Background idle:** `4,42 %` CPU in `egmtest`.
- **Flutter → Qt (`QtObsActivity`) switch:** both videos (`1920×1080` and `1080×1920`) rendered through Zero-Copy OES after the `EGLContext` switch, without errors or crashes.
- Startup of both multimedia sources through OES was checked in the main app, one at 1920 × 1080 and the other at 1080 × 1920.

---

## 4. Pending items and recommended next steps for Codex

### High priority (quality, edge cases, and planned regression tests)
1. **Rotation metadata in videos recorded with a phone camera (`rotation-degrees` / `AV_PKT_DATA_DISPLAYMATRIX`):**
   - `decode.c` / `obs-ffmpeg-source.c` currently assume `rotation = 0` in the OES blit (`u_uv_rect` has no rotation matrix). If a user adds a portrait `.mp4` recorded on a phone that stores `1920×1080` plus `rotation = 90°/270°` metadata, consider reading `AMEDIAFORMAT_KEY_ROTATION` (`"rotation-degrees"`) or `av_display_rotation_get` in `decode.c` and applying the rotation (or falling back to `obs-ffmpeg`/software decoding, or rotating UVs in `kFfOesVS` and swapping `out_w`/`out_h`).
2. **Manual/automated keyboard tests in the Gecko dock and Qt streaming startup:**
   - Reverify focus and text entry in a sample form inside the Gecko dock after the `CustomBrowserDockManager.java` and `QtObsActivity.java` changes, and verify that starting a Qt stream does not shift the dock layout.
3. **Zero-Copy OES edge cases:**
   - Explicitly test real sources: filters on multimedia sources (color correction, Chroma Key, cropping), Stinger sources with alpha (WebM VP9 / MOV with `is_stinger`/`is_linear_alpha` should fall back to the normal async path), manual seeking with the timeline, and RTSP/RTMP network streams.
4. **Technical issue with 9:16 preview when vertical streaming is inactive:**
   - `attach_studio_surface()` in `android/app/src/main/cpp/obs-flutter-engine.cpp:3148` calls only `obs_source_inc_showing(g_editor_source)` (not `obs_source_inc_active`). As a result, opening **Show 9:16 Output** without active vertical streaming can leave a vertical scene whose multimedia source has `close_when_inactive = true` or `restart_on_activate = true` showing black, even though the lower-third/overlay is drawn. When vertical streaming starts, `android-multistream.cpp:1107` calls `obs_source_inc_active` and the video appears normally. Determine whether the 9:16 editor/preview should temporarily enable the source or preload a frame.

### Medium priority (next optimization opportunities below `68 %` CPU)
According to the `t=590 s` profile, decoding and rendering are no longer the main bottlenecks (`mp_media_thread` = `4,0 %`, `obs_graphics_thread` = `7,3 %`). The remaining costs are:
1. **Flutter UI (`1.raster` + `AndroidUI` + `RenderThread`: `~12 %` on Facebook, `~22 %` with chat):** Check whether the Flutter preview and VU meters force a 60/120 Hz screen refresh while OBS delivers 30 FPS.
2. **Gecko during continuous chat (`30,0 %` at 180 s):** The `:gpu` process (`Renderer` `14,2 %`) and `:tab` (`5,0 %`) remain the largest cost with very active chat. Check whether the dock surface size or CSS `will-change`/animations can be limited without harming interactivity.
3. **`audio-io: audio` (`4,7 %`):** Use a profile to determine whether the cost comes from mixing/resampling inactive tracks or from `android-audio-simd.cpp` (ARM NEON).
4. **Git hygiene/build scripts:**
   - Many files are modified or untracked on branch `main` (see `git status --short`). **Do not run `git reset --hard`, `git clean`, or `git push`.** If asked to prepare a commit or PR, first review which files belong to each change and verify `scripts/build-libobs.ps1` / `scripts/build-apk.ps1` to ensure all 49 patches apply end to end.

---

## 5. Quick map of files modified/added in this session

- **Parches and manifiesto OBS**:
  - `patches/obs-studio/0048-android-mediacodec-media-playback.patch`
  - `patches/obs-studio/0049-android-mediacodec-zero-copy-oes.patch`
  - `android/source-manifest.json`
  - Synchronized generated tree: `out/src/obs-studio/{libobs/{obs.h,obs-source.c},plugins/obs-ffmpeg/{cmake/android.cmake,obs-ffmpeg-source.c},shared/media-playback/{CMakeLists.txt,media-playback/{media-playback.h,media.h,decode.h,decode.c,media.c}}}`
- **Android Java / Debug**:
  - `android/app/src/main/java/org/obsandroid/port/CustomBrowserDockManager.java`
  - `android/app/src/main/java/org/obsandroid/port/QtObsActivity.java`
  - `android/app/src/debug/java/org/obsandroid/port/ThermalTelemetryReceiver.java`
  - `android/app/src/debug/AndroidManifest.xml`
- **Flutter**:
  - `flutter_ui/lib/main.dart`
  - `flutter_ui/test/preview_aspect_test.dart`
- **Scripts and evidence of tests**:
  - `scripts/test-thermal-dual-output.py`
  - `out/thermal-session-20261218/` (baseline SW)
  - `out/thermal-session-20261218-retest/` (ByteBuffer `AMediaCodec` real)
  - `out/thermal-session-20261218-oes/` (Zero-Copy OES + digests before/after)

---

## 6. commands verificados en PowerShell 5.1

```powershell
# Ejecutar desde la raíz del repositorio.
adb devices -l
$serial = Read-Host 'Transporte ADB del Samsung'

# 1) Recompilar libobs + obs-ffmpeg (ARM64) y sincronizar jniLibs
$cmake = "$env:LOCALAPPDATA\Android\Sdk\cmake\3.22.1\bin\cmake.exe"
& $cmake --build "out/libobs-arm64" --target libobs obs-ffmpeg --parallel
Copy-Item "out/libobs-arm64/libobs/libobs.so" "out/android/jniLibs/arm64-v8a/libobs.so" -Force
Copy-Item "out/libobs-arm64/plugins/obs-ffmpeg/libobs-ffmpeg.so" "out/android/jniLibs/arm64-v8a/libobs-ffmpeg.so" -Force

# 2) Verificar los 49 parches OBS y 171 entradas del manifiesto (0 drift)
python scripts/verify-patch-manifest.py --local-source upstream/obs-studio --check-local-tree out/src/obs-studio

# 3) Pruebas y análisis de Flutter
Push-Location flutter_ui
dart analyze lib test
flutter test --no-pub -r expanded
Pop-Location

# 4) Compilar APK aislada de pruebas (org.obsandroid.port.egmtest)
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
Push-Location android
.\gradlew.bat :app:assembleDebug -PegmRegressionApp=true
Pop-Location

# 5) Compilar APK principal (org.obsandroid.port) — instalar SOLO si el usuario lo pide
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
Push-Location android
.\gradlew.bat :app:assembleDebug
Pop-Location

# 6) Benchmark térmico aislado de 180 s (chat) o 600 s (Facebook) sobre egmtest
python scripts/test-thermal-dual-output.py --serial $serial --seconds 180 `
  --h-port 19753 --v-port 19754 --chat-port 19755 --tap-after-ready 964,1256 `
  --auto-start-streams --output-dir "out/thermal-session-20261218-next/trial-chat"
```
