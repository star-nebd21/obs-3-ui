# Informe and Handoff for Gemini · OBS Android (18 of diciembre of 2026)

## Encargo resumido for continue en Gemini

> Continuá the trabajo of OBS Android from the rama `main` ya updated en GitHub. Leé first this document (`docs/HANDOFF-GEMINI-2026-12-18.md`) and [VERIFICACION-MULTIMEDIA-2026-12-18.md](VERIFICACION-MULTIMEDIA-2026-12-18.md). the serie of parches OBS llegó until `0051` (`51` parches and `171` inputs verificadas without drift), the APK main (`org.obsandroid.port`) quedó updated en the Samsung SM-S931B with Zero-Copy OES, rotation of medios vertical, preview 9:16 previous to stream and soporte of alfa WebM VP8/VP9, and superó the test thermal of 10 minutes with doble output simultaneous and Facebook visible en **level thermal 0** (`56,73 %` CPU, `2,11 ms` render medio, `0` cuadros perdidos). Respetá the reglas of security: probar always en `org.obsandroid.port.egmtest`, preservar the APK of referencia and the configurations of the user, and no upload secretos, data personales ni binarios of distribution restringida.

---

## 1. summary ejecutivo of lo completado (parches `0048`–`0051`)

### Trabajo acumulado of the 18/12/2026
1. **Fase 1 and 2 — Decodificación HW and Zero-Copy OES (`0048` and `0049`)**:
   - `AMediaCodec → AImageReader (AHardwareBuffer) → EGLImageKHR → GL_TEXTURE_EXTERNAL_OES` en `shared/media-playback` and `plugins/obs-ffmpeg`, with cropping exacto Codec2 (`AMEDIAFORMAT_KEY_DISPLAY_CROP`), respaldo automatic to ByteBuffer NV12 and FFmpeg SW, Gecko to 30 Hz, pauses en reposo en Flutter and Qt, and corrección of proporción of the lienzo general vertical (`1080×1920`) en Flutter.
2. **Fase 3 — rotation, preview 9:16 inactive, pauses/search and alfa WebM (`0050` and `0051`)**:
   - **Parche `0050` (`0050-android-media-display-rotation-and-inactive-preview.patch`)**:
     - reads the matriz of visualización of FFmpeg (`av_display_rotation_get` / `displaymatrix`) and applies giros of `0°`, `90°`, `180°` and `270°` en the shader OES (`u_turns` en `kFfOesVS`, intercambiando `out_w`/`out_h`) and en the paths asíncronas of OBS.
     - allows that to vista auxiliar (as the preview 9:16 before of start the streaming vertical) muestre the first fotograma of sources local with `restart_on_activate` / `close_when_inactive` without enable Programa ni start audio, and libere the file to the ocultarse.
     - Corrige the search (`seek`) with medios en pauses and the processing of órdenes during the reposo, in addition of preservar the contexto of the source en decodificación complete en cache.
   - **Parche `0051` (`0051-android-webm-alpha-fallback.patch`)**:
     - Conserva the channel alfa of 8 bits en WebM VP8/VP9 using the path native of FFmpeg (decodificando the block `BlockAdditional` ID 1 and emparejándolo víto `AV_CODEC_FLAG_COPY_OPAQUE`) when the build no includes `libvpx`.
   - **automation of tests multimedia**: se toñadieron `scripts/test-media-preview-device.py` and `android/app/src/debug/java/org/obsandroid/port/MediaPreviewReceiver.java`.

---

## 2. state of the device, APK instalada and verificaciones

- **device**: Samsung SM-S931B (ARM64). Elegir to only transporte with `adb devices -l` and `adb -s $serial`.
- **installation main (`org.obsandroid.port`)**:
  - updated in-place with `out/artifacts/OBS-Android-Vertical-OES-Rotacion-20261218-arm64.apk`.
  - **SHA-256 verified directamente en the device (`base.apk`)**: `7DBC3DAF0C72C0897C9F2E6AC71D2682E77A22B28F603EA7F8FEF7DDB5123077`.
  - the 60 libraries native of the variante of test coincidieron with the of the app main.
  - the **17 files of configuration** of the user permanecieron idénticos before and after of the installation and the tests (respaldo local cifrado en `out/thermal-rotacion-20261218/config-before.tar.dpapi` and huellas en `before.json` / `installed.json`).
- **Limpieza**:
  - `org.obsandroid.port.egmtest` was desinstalada after completar the test of 10 minutes.
  - `adb reverse --list` quedó empty.
  - the APK of referencia original `out/artifacts/OBS-Android-Estudio-Vertical-20261218-arm64.apk` (`8F3490F06A7804E438F594D695962B3389A46B4B9EC7AA1CF2DBD7E00BA6A1E8`) sigue intacta.
- **Política of publicación en GitHub**:
  - Se suben únicamente code source, parches, tests and documentation saneada (without número of serie of the teléfono, paths personales, names of scenes, credentials ni APKs local with componentes of distribution restringida).

### Verificaciones automatizadas previous to the cierre
| verification | result |
|---|---|
| Manifiesto of parches (`verify-patch-manifest.py`) | **51 parches OBS and 171 inputs verificadas** (0 drift) |
| analysis and tests Flutter (`dart analyze`, `flutter test`) | **without warnings · 25/25 tests correctas** |
| tests native C++ en host (`session-gate`, `bitrate-policy`, `move-motion`, `uvc-frame-rate`, `preview-pacing`, `audio-buffer-policy`, `source-warmup-policy`) | **all PASS** |
| tests Java en host (`ThermalBudgetTest`, `CadenceTest`, `SourceWorkBudgetTest`, `MobilePluginsTest`, `SecurityAndProtocolTest`) | **all PASS** (`DIRECTOR_MIDI_PASS`, `SRTLA_LOOPBACK_PASS`, `24` simulaciones of cadencia) |
| Suite multimedia en device (`test-media-preview-device.py --rtmp --rtsp`) | **56/56 verificaciones correctas** (rotation 9:16, OES/ByteBuffer/cache, pauses/seek, filters, WebM VP9 alfa `127/255`, RTMP/RTSP, keyboard Flutter, paneles Flutter → Qt and streaming Qt 30 FPS) |

---

## 3. results of the test thermal prolongada of 600 s (10 minutes)

**Condiciones**: copies aislada of the collection and profile en `org.obsandroid.port.egmtest` with cinco vínculos vertical and playback en bucle, ambas outputs RTMP activas simultáneamente toward receptores FFmpeg local (`127.0.0.1` en mode `framecrc`, without record contenido), panel Gecko visible with the page of start of session of Facebook (without start session ni copy cookies), Samsung conectado by USB and app main `org.obsandroid.port` inactive (`orig_main = 0,0 %`).

### 3.1. summary of 600 s (`rotacion-facebook`)
| Métrica | horizontal (`1920×1080`) | vertical (`720×1280`) |
|---|---:|---:|
| Cuadros recibidos en the first 600 s | **18.000** (`1.800/min × 10`) | **18.000** (`1.800/min × 10`) |
| packages totales with cierre (`~601,8 s`) | `18.052` | `18.059` |
| FPS medio / minimum OBS | **30,0 / 30,0 FPS** | **30,0 / 30,0 FPS** |
| Bitrate efectivo medido | `5.714,9 kbps` *(objective 6000)* | `3.285,0 kbps` *(objective 3500)* |
| Separación min / máx between cuadros | `33 ms / 34 ms` | `33 ms / 34 ms` |
| Retrasados / omitidos / descartados / reconexiones | **0 / 0 / 0 / 0** | **0 / 0 / 0 / 0** |

- **Renderizado medio OBS**: **`2,11 ms`** (peak **`2,63 ms`**).
- **CPU average (`test_main` / processes auxiliares Gecko)**: **`56,73 %`** / **`3,40 %`** (en minutes 2–8 stable en `46,5–58,5 %`; en minutes 9–10 hubo to peak targeted of actividad en Gecko `11,9–21,1 %` that elevó `test_main` to `61–76 %` without impactar FPS ni disparar notice thermal).
- **RAM average (`test_main` / Gecko)**: `473,7 MB` / `514,2 MB` (4 processes Gecko máx.).
- **level thermal maximum of Android (`thermal_peak`)**: **`0`** en the 120 muestras (never alcanzó level 1).
- **Panel visible**: `295` of `301` muestras with ambas outputs activas; app en first plano en `118/120` muestras.

### 3.2. Evolución minute to minute (`out/thermal-rotacion-20261218/Por-minuto.csv`)
| Min | Bateríto (°C) | Superficie SKIN (°C) | AP SoC (°C) | level thermal | Cuadros H / V | CPU OBS (%) | CPU Gecko (%) | Render medio (ms) |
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
| **summary** | **37,0 → 37,9 (+0,9)** | **37,9 → 38,0 (+0,1, máx 38,4)** | **42,7 → 42,4 (-0,3, máx 45,1)** | **Máx 0** | **18.000 / 18.000** | **56,73 avg** | **3,40 avg** | **2,11 avg (2,63 peak)** |

### 3.3. Comparativa historical (600 s with doble output and Facebook visible)
| Ensayo | Bateríto start → fin (máx) | SKIN start → fin (máx) | AP start → fin (máx) | `thermal_peak` | `test_main` CPU avg | Render medio / peak |
|---|---|---|---|---:|---:|---:|
| Referencia SW initial (`PLAN-GEMINI-NEON`) | `36,9 → 40,0 °C` (+3,1) | `38,0 → 40,6 °C` (+2,6) | `43,0 → 48,1 °C` (+5,1) | `1` (to 6m58s) | `~133 %` | `6,52 ms` |
| ByteBuffer `AMediaCodec` (`0048`) | `41,3 → 41,5 °C` (42,4) | `41,2 → 41,2 °C` (42,3) | `47,5 → 46,6 °C` (50,7) | `2` | `86,64 %` | `7,52 / 9,84 ms` |
| Zero-Copy OES (`0049`) | `39,4 → 40,7 °C` (40,7) | `40,2 → 40,4 °C` (40,7) | `46,3 → 44,7 °C` (46,8) | `1` | `68,02 %` | `3,19 / 4,96 ms` |
| **OES + rotation + WebM alfa (`0050`–`0051`)** | **`37,0 → 37,9 °C` (37,9)** | **`37,9 → 38,0 °C` (38,4)** | **`42,7 → 42,4 °C` (45,1)** | **`0`** | **`56,73 %`** | **`2,11 / 2,63 ms`** |

> **Límite metodológico importante**: this corrida comenzó with the Samsung more fríor (`37,0 °C` of bateríto frente to `39,4 °C` en `0049` and `41,3 °C` en `0048`), lo that explica parte of the smaller temperature maximum and of the level thermal `0`. in addition, the panel mostró the formulario static of Facebook (with smaller carga continua that to chat en vivo; the peak of Gecko ocurrió only en the minutes 9–10). Aun así, the reducción of **`render_ms` (`2,11 ms`)** and **`test_main` CPU (`56,73 %`)** confirms that the parches `0050` and `0051` no introdujeron regresión some on Zero-Copy OES.

### 3.4. profile of threads en `t=590 s` (`out/thermal-rotacion-20261218/trial-final/threads.txt`)
- `JNISurfaceTextu` (`obs_graphics_thread`): **`6,0 %`**
- Encoders HW (`Thread-31` `5,0 %`, `Thread-7` `2,8 %`, `NDK MediaCodec_` ×3 `6,7 %`): `~14,5 %`
- Flutter UI (`1.raster` `4,1 %`, `AndroidUI` `3,2 %`, `RenderThread` `1,7 %`, `OBS-FlutterCore` `1,4 %`): `~10,4 %`
- `audio-io: audio`: `4,3 %`
- `mp_media_thread` (×2 decodificadores activos H + V): **`1,7 % + 1,8 % = 3,5 %`**
- `rtmp-stream: se` (×2): `0,9 % + 0,9 % = 1,8 %`
- `:gpu` (`Renderer`): `2,4 %` (subió en the minutes 9–10).

---

## 4. Qué queda pendiente for próximas sessions

1. **Ronda thermal with chat en movimiento continuo (`--chat-port`) on `0050`–`0051`**: confirm that the saving thermal and of CPU se mantiene under animación constante en GeckoView with the parches current.
2. **Transición stinger complete with WebM with alfa**: en `0051` se validó the source WebM VP9 with indicador of stinger (`alfa = 127/255`), but falta probar to transición stinger complete of extremo to extremo and su performance sostenido.
3. **Casos borde of matrices of transformación**: quedan fuera of the scope current the matrices of video with espejo/reflejo or ángulos arbitrarios distintos of `0°/90°/180°/270°`, and cameras of network reales (RTSP/RTMP externas).
4. **next focos of efficiency (if se searches download toún more of `56 %` CPU)**:
   - **Flutter UI (`~10,4 %`)**: revisar if the vúmetros and the preview despiertan the rasterizador to 60/120 Hz when OBS entrega to 30 FPS.
   - **Gecko under chat active**: limitar trabajo of `:gpu` (`Renderer`) without afectar interactividad ni keyboard.
   - **`audio-io: audio` (`4,3 %`)**: revisar mezcla/resampling of pistas inactivas and cobertura ARM NEON.
5. **evidence local (fuera of Git)**:
   - Informe interactivo HTML and table by minute: `out/thermal-rotacion-20261218/Informe-Samsung.html`, `out/thermal-rotacion-20261218/Por-minuto.csv` and `out/thermal-rotacion-20261218/validacion.json`.
   - Logs of validation en host: `out/thermal-rotacion-20261218/{host-tests,flutter-analyze,flutter-test,manifest}.log`.
   - evidence of the suite 56/56: `out/handoff-codex-20261218/`.
