# Handoff for Codex · OBS Android (18 of diciembre of 2026)

> **record historical.** Consultá the [informe for Gemini](HANDOFF-GEMINI-2026-12-18.md) for the installation more reciente and the results of the test later. the [verificaciones of playback and paneles](VERIFICACION-MULTIMEDIA-2026-12-18.md) corresponden to the parches 0050 and 0051.

## Encargo resumido for paste en Codex

> Continuá the trabajo local of OBS Android en Windows (`%USERPROFILE%\Downloads\obs port`). Leé first this document (`docs/HANDOFF-CODEX-2026-12-18.md`) and `docs/PLAN-GEMINI-NEON-2026-12-18.md`. En the session previous se completaron the optimización thermal complete (ByteBuffer `AMediaCodec` + Zero-Copy `AMediaCodec → AImageReader / AHardwareBuffer → EGLImageKHR → GL_TEXTURE_EXTERNAL_OES`, Gecko to 30 Hz, pauses en second plano en Flutter and Qt), the corrección of the bug of sources multimedia congeladas after the fotograma 0, and the corrección of proporción of the lienzo general vertical (`1080×1920`) en Flutter. Todo is built, verified en isolated tests of 180 s and 600 s, sincronizado en parches (`0048` and `0049`, `49` parches / `171` inputs without drift) e instalado en `org.obsandroid.port` with aprobación of the user. Revisá the section of pendientes (casos borde of rotation OES, preview vertical with `close_when_inactive`, verification of keyboard/streaming Qt and posibles savings adicionales en Flutter/audio) before of tocar code. Respetá the reglas of security (tests only en `org.obsandroid.port.egmtest`, without `git reset --hard`, without `git clean`, without `push` and without sobrescribir the APK of referencia).

---

## 1. current status of the workspace and of the device

- **Workspace**: `%USERPROFILE%\Downloads\obs port` (Windows PowerShell 5.1, rama `main`).
- **device físico of tests**. Samsung SM-S931B (ARM64). Elegir to only transporte en `adb devices -l` and use `adb -s $serial` en each command.
- **application main instalada (`org.obsandroid.port`)**:
  - updated in-place with aprobación explícita of the user to the build **Zero-Copy OES** (`OBS-Android-Estudio-Vertical-Thermal-OES-20261218-arm64.apk`).
  - Se verificaron 14 files of configuration comparando the huellas SHA-256 before and after of the installation.
  - `org.obsandroid.port.egmtest` was desinstalada and `adb -s $serial reverse --list` quedó empty.
- **APKs en `out/artifacts/` (18/12/2026)**:

| file | purpose / package | Tamañor | SHA-256 |
|---|---|---:|---|
| `OBS-Android-Estudio-Vertical-20261218-arm64.apk` | **Referencia original (no sobrescribir ni delete)** (`org.obsandroid.port`) | 263.968.399 B | `8F3490F06A7804E438F594D695962B3389A46B4B9EC7AA1CF2DBD7E00BA6A1E8` |
| `OBS-Android-Estudio-Vertical-Thermal-20261218-arm64.apk` | Hito intermedio: ByteBuffer `AMediaCodec` + fix BSF + fix lienzo vertical Flutter (`org.obsandroid.port`) | 273.041.353 B | `75A0F0E163E051A85E835AA745B139EA3C623318B05D8E18BD19898C99C9C950` |
| `OBS-Android-Estudio-Vertical-Thermal-OES-20261218-arm64.apk` | **latest build instalada en the teléfono**: Zero-Copy OES + cropping exacto Codec2 + mejoras anteriores (`org.obsandroid.port`) | 223.497.432 B | `107329B8FD4EAE9EB52EDCD883A9601E90E69A5E6FE95B3B65130300FBF80D03` |
| `OBS-Android-Thermal-OES-egmtest-20261218-arm64.apk` | Variante aislada usada en the benchmarks OES (`org.obsandroid.port.egmtest`) | 223.497.412 B | `0634590AEA906B52D7FE727F9279FCBEE65169E00790552B3D664A3EAC21B364` |
| `OBS-Android-Thermal-Opt-egmtest-20261218-arm64.apk` | Variante aislada previous (ByteBuffer, `org.obsandroid.port.egmtest`) | 263.981.771 B | `161669E49132B0A6874FC6067418681E6CF600530B25EE3644CA007BD2DD38E6` |

- **state of parches OBS (`out/src/obs-studio`)**:
  - `python scripts/verify-patch-manifest.py --local-source upstream/obs-studio --check-local-tree out/src/obs-studio` → **`Verified 49 OBS patches and 171 manifest entries.`** (0 drift).
- **note of entorno Windows / Gradle**:
  - the JDK by default of the system is Java 25, incompatible with Gradle 8.13 (`FAILURE: 25.0.2`). for build Gradle use always `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"`.
  - `cmake.exe` no is en `PATH`; use `$env:LOCALAPPDATA\Android\Sdk\cmake\3.22.1\bin\cmake.exe` against the directory of build `out/libobs-arm64`.
  - En PowerShell 5.1 evitar `python -c` with comillas anidadas or redirección `>` of binarios (converts stdout binario to UTF-16LE).

---

## 2. Qué se implementó and corrigió en this session

### 2.1. Fix of proporción of the lienzo general vertical en Flutter (`1080×1920`)
- **problem reportado by the user**: to the change the lienzo general (`baseW × baseH`) to vertical (`1080×1920`) en Flutter (no the plugin vertical 9:16), all the scenes and recursos se veían aplastados ~3,16× horizontalmente.
- **Causa raíz**: `obs-session.cpp` (`draw_external_program`) and `obs-flutter-engine.cpp` (`draw_flutter_studio_preview`) hacían pillarbox of `baseW×baseH` dentro of to `SurfaceTexture` fijo horizontal (`1280×720` / `960×540`), and the widget `Texture` of Flutter estiraba that buffer dentro of to `AspectRatio(baseW / baseH)`.
- **changes**:
  - `flutter_ui/lib/main.dart`: se agregó `previewTextureSizeForCanvas(baseW, baseH, maxEdge: ...)` (devuelve `720×1280` / `540×960` when the lienzo general is vertical), detach/re-attach safe to the change `baseW×baseH` en caliente, and height proporcional for the tarjeta of preview vertical (`LayoutBuilder`, tope `34 %` of screen).
  - `flutter_ui/test/preview_aspect_test.dart`: tests unitarias toñadidas.
  - **validation**: `dart analyze lib test` without warnings and `flutter test --no-pub -r expanded` (`25/25` OK). the AAR `flutter_release:1.0` ya quedó recompilado e integrated en the APK.

### 2.2. Harness reproducible of telemetríto and benchmarks térmicos aislados
- `android/app/src/debug/java/org/obsandroid/port/ThermalTelemetryReceiver.java` and record en `android/app/src/debug/AndroidManifest.xml`: receptor only en build debug/regression that muestrea each 2 s métricas compactas of OBS (`flutterGetStateCompact()`, `vertical.stats`) and allows start/stop ambas outputs loopback (`start_both` / `stop_both`) without exponer secretos ni configuration complete.
- `scripts/test-thermal-dual-output.py`: runs tests reproducibles en `org.obsandroid.port.egmtest` with receptores FFmpeg local `127.0.0.1` (`-f framecrc`, without record medios), server local of chat animado (`--chat-port`), muestreo HAL real of `dumpsys thermalservice` / `dumpsys battery` each 5 s, desglose of threads by process/TID and crop thermal of security.

### 2.3. Optimización thermal Fase 1: HW Decode `AMediaCodec` (ByteBuffer) + Gecko 30 Hz + reposo + Qt foreground
- `patches/obs-studio/0048-android-mediacodec-media-playback.patch` (on `shared/media-playback/media-playback/{decode.h,decode.c,media.c}`):
  - Decodificación HW NDK `AMediaCodec` for H.264/HEVC 8-bit 4:2:0 with conversión AVCC/HVCC → Annex-B (`h264_mp4toannexb` / `hevc_mp4toannexb`), `AMEDIAFORMAT_KEY_FRAME_RATE`, fallback automatic to FFmpeg SW ante formatos no soportados or atascos (`>45` packages without output) and pauses en second plano for files local en bucle when the app is hides and without outputs activas.
  - **Fix crítico of the bug of video static after fotograma 0**: `av_bsf_send_packet(bsf, d->pkt)` empty `d->pkt` (`size = 0`), lo that devolvíto `0` to `mp_decode_next`, activaba `d->eof = true` and causaba EOS prematuro (`buffers after EOS ignored (33333 us)`). Se corrigió guardando `orig_pkt_size` and pasando to copies referenciada with `av_packet_ref(d->android_bsf_pkt, d->pkt)`. in addition, en `mp_decode_flush` se recrea limpiamente `AMediaCodec` + `AVBSFContext` when `d->android_mc_used == true` (evitando atascos to the restart bucles of 30 s).
- `android/app/src/main/java/org/obsandroid/port/CustomBrowserDockManager.java`: fija `layout.frame_rate = 30` en GeckoView and adds `hasVisibleDock()` without bloqueos.
- `android/app/src/main/java/org/obsandroid/port/QtObsActivity.java`: adds llamadas to `NativeBridge.setAppForeground(true/false)` en `onResume()` / `onPause()` for that the mode reposo funcione also en Qt.

### 2.4. Optimización thermal Fase 2: Zero-Copy `AMediaCodec → AImageReader (AHardwareBuffer) → EGLImageKHR → GL_TEXTURE_EXTERNAL_OES`
- `patches/obs-studio/0049-android-mediacodec-zero-copy-oes.patch` + `android/source-manifest.json` (`49` parches OBS, `171` inputs):
  - **`libobs/obs.h` and `libobs/obs-source.c`**: exports en Android `obs_source_get_async_width`, `obs_source_get_async_height` and `obs_source_render_async_video_default` for that `ffmpeg_source` delegue without changes cualquier source no-OES (stingers, track mattes, `linear_alpha`, WebM/VP9, fallback SW).
  - **`shared/media-playback/CMakeLists.txt` and `media-playback/{media-playback.h,media.h,decode.h,decode.c,media.c}`**:
    - Enlaza `mediandk` and `android`.
    - Estructura ref-counted `mp_android_reader_ref` + `mp_android_oes_frame` with `atomic_int` that garantiza that `AImage_delete` always corre **before** of `AImageReader_delete` en bucles, seeks and cierre.
    - Jerarquíto automatic of 3 levels:
      1. **Tier 1 (Zero-Copy OES)**: `AImageReader_newWithUsage(w, h, AIMAGE_FORMAT_PRIVATE, AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE, 5, &reader)` + `AMediaCodec_configure(..., win, NULL, 0)` (without forzar `COLOR_FormatYUV420SemiPlanar`). Entrega `AHardwareBuffer` víto callback `v_oes_cb` en `mp_media_next_video` to the timestamp exacto of `mp_media_sleep` with cero copies en CPU.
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

all the corridas of ByteBuffer (`out/thermal-session-20261218-retest/`) and Zero-Copy OES (`out/thermal-session-20261218-oes/`) se hicieron with `org.obsandroid.port` stopped (`orig_main = 0.0 %`) and playback real verified to 30 FPS continuos en ambos lienzos.

### 3.1. Ensayo of **180 s with chat animado** (Gecko visible)
| Métrica | SW base (`trial-C`) | ByteBuffer `AMediaCodec` (`D2-real`) | **Zero-Copy OES (`D2-oes`)** | Delta OES vs ByteBuffer |
|---|---:|---:|---:|---:|
| `test_main` CPU avg | `150,47 %` | `90,81 %` | **`88,34 %`** *(stable `73–86 %`)* | `-2,5 pts` (`-41,3 %` vs SW) |
| `test_gecko` CPU avg | `34,24 %` | `36,71 %` | **`30,02 %`** | `-6,7 pts` |
| `render_ms` avg / peak | `6,04 / 7,78 ms` | `4,22 / 5,48 ms` | **`2,27 / 3,22 ms`** | **`-46,2 %` avg / `-41,2 %` peak** |
| RAM `test_main` RSS avg | `716,5 MB` | `465,5 MB` | **`315,9 MB`** | **`-149,6 MB` (`-32,1 %`)** |
| BAT / SKIN / AP delta | `+2,3 / +2,2 / +4,0 °C` | `+1,3 / +1,1 / +1,9 °C` | **`+1,4 / +1,1 / +0,1 °C`** | AP `44,5 → 44,6 °C` |
| `thermal_peak` | `1` | `2` | **`0`** | without throttling |
| RTMP H / V / Drops | `30 FPS`, `0` | `30 FPS`, `0` | **`30,0 FPS`, `0` drops**, `max_gap 34 ms` | `20` inicios/ciclos OES, `0` errors |

### 3.2. Ensayo of **600 s (10 min) with panel Facebook**
| Métrica | SW base *(ref.)* | ByteBuffer `AMediaCodec` (`E-real`) | **Zero-Copy OES (`E-oes`)** | Delta OES vs ByteBuffer |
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

### 3.3. profile of threads en `t=590 s` (600 s Facebook, `trial-E-600s-facebook-oes/threads.txt`)
- `JNISurfaceTextu` (`obs_graphics_thread`): **`18,6 % → 7,3 %`** (`-60,8 %`).
- `mp_media_thread` (×2 decodificadores activos H + V): **`11,2 % (5,6 + 5,6) → 4,0 % (2,0 + 2,0)`** (`-64,3 %`).
- Encoders HW (`Thread-7` 5,1 % + `Thread-5` 3,8 % + `NDK MediaCodec_` ×2 6,5 %): `~15,4 %`.
- Flutter UI (`1.raster` 6,1 % + `1.raster` 1,2 % + `AndroidUI` 2,6 % + `OBS-FlutterCore` 2,0 %): `~11,9 %`.
- `audio-io: audio`: `4,7 %`.
- `rtmp-stream: se`: `~2,0 %`.
- Contadores of salud logcat en 600 s: **`48` ciclos `ZERO-COPY OES active`**, **`0` `buffers after EOS ignored`**, **`0` `audio is lagging`**, **`0` `falling back to SW`**.

### 3.4. Verificaciones visuales and of regresión completadas
- **Visual H (`1920×1080`) and V (`1080×1920`)**: orientación correct (without inversión vertical), cropping exacto without franjas verdes/negras, colors BT.709 fieles, movimiento fluido en bucles of 30 s, moscas and transición `Desvanecimiento` correctas.
- Se verificaron scenes vinculadas and the mode Estudio with tres scenes horizontal and sus changes vertical.
- **Reposo en second plano**: **`4,42 %`** CPU en `egmtest`.
- **change Flutter → Qt (`QtObsActivity`)**: ambos videos (`1920×1080` and `1080×1920`) renderizaron en Zero-Copy OES after the change of `EGLContext` without errors ni cierres.
- En the app main se comprobó the arranque of the dos sources multimedia en OES, to of 1920 × 1080 and other of 1080 × 1920.

---

## 4. Pendientes and próximos steps recomendados for Codex

### Prioridad high (calidad / casos borde / regresiones pendientes of the plan)
1. **Metadatos of rotation en videos recorded with camera of teléfono (`rotation-degrees` / `AV_PKT_DATA_DISPLAYMATRIX`)**:
   - currently `decode.c` / `obs-ffmpeg-source.c` asumen `rotation = 0` en the blit OES (`u_uv_rect` without matriz of rotation). if the user adds to `.mp4` recorded vertical with to celular that stores `1920×1080` + metadato `rotation = 90°/270°`, conviene read `AMEDIAFORMAT_KEY_ROTATION` (`"rotation-degrees"`) or `av_display_rotation_get` en `decode.c` and apply the rotation (or caer to `obs-ffmpeg`/SW or rotate UV en `kFfOesVS` intercambiando `out_w`/`out_h`).
2. **tests manuales/automatizadas of keyboard en panel Gecko and arranque of streaming from Qt**:
   - Quedaron pendientes of re-verify after the changes of `CustomBrowserDockManager.java` and `QtObsActivity.java`: foco and write en fields of formulario ficticios dentro of the dock Gecko, and verify that empezar streaming from Qt no desplaza the disposición of paneles.
3. **Casos borde of Zero-Copy OES**:
   - verify explícitamente with sources reales: filters on source multimedia (Corrección of color, Chroma Key, cropping), stinger with channel alfa (WebM VP9 / MOV with `is_stinger`/`is_linear_alpha` → must seguir cayendo to path async normal), `seek` manual with barra of time, and streams of network RTSP/RTMP.
4. **finding technical en preview 9:16 without streaming vertical enables**:
   - `attach_studio_surface()` en `android/app/src/main/cpp/obs-flutter-engine.cpp:3148` only llama `obs_source_inc_showing(g_editor_source)` (no `obs_source_inc_active`). by eso, to the open `Ver salida 9:16` when **no** se is emitiendo en vertical, to scene vertical cuya source multimedia tenga `close_when_inactive = true` or `restart_on_activate = true` aparece negra although the mosca/overlay yes se dibuje; en cuanto starts the streaming vertical (`android-multistream.cpp:1107` llama `obs_source_inc_active`), the video aparece normal. Evaluar if the editor/preview 9:16 must enable temporalmente the source or pre-cargar to fotograma.

### Prioridad mean (next focos if se searches reduce more of `68 %` CPU)
according to the profile `t=590 s`, the decodificadores and the render ya no are the cuello of botella main (`mp_media_thread` = `4,0 %`, `obs_graphics_thread` = `7,3 %`). Lo that queda arriba is:
1. **Flutter UI (`1.raster` + `AndroidUI` + `RenderThread`: `~12 %` en Facebook, `~22 %` with chat)**: revisar if the preview Flutter and the vúmetros fuerzan 60/120 Hz of refresco en screen when OBS entrega to 30 FPS.
2. **Gecko under chat continuo (`30,0 %` en 180 s)**: the process `:gpu` (`Renderer` `14,2 %`) + `:tab` (`5,0 %`) siguen siendo the greater costo with chat very active; revisar if the tamañor of superficie of the dock or `will-change`/animaciones CSS se can acotar without romper interactividad.
3. **`audio-io: audio` (`4,7 %`)**: confirm with profile if the coste viene of mezcla/resampling of pistas inactivas or of `android-audio-simd.cpp` (ARM NEON).
4. **Higiene of Git / scripts of build**:
   - there is numerosos files modificados/without seguimiento acumulados en the rama `main` (ver `git status --short`). **no make `git reset --hard`, `git clean` ni `git push`**; if the user pide preparar commit or PR, revisar first qué files pertenecen to each change and verify `scripts/build-libobs.ps1` / `scripts/build-apk.ps1` for that apliquen the 49 parches of extremo to extremo.

---

## 5. Mapa fast of files modificados/nuevos en this session

- **Parches and manifiesto OBS**:
  - `patches/obs-studio/0048-android-mediacodec-media-playback.patch`
  - `patches/obs-studio/0049-android-mediacodec-zero-copy-oes.patch`
  - `android/source-manifest.json`
  - Árbol generado sincronizado: `out/src/obs-studio/{libobs/{obs.h,obs-source.c},plugins/obs-ffmpeg/{cmake/android.cmake,obs-ffmpeg-source.c},shared/media-playback/{CMakeLists.txt,media-playback/{media-playback.h,media.h,decode.h,decode.c,media.c}}}`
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
