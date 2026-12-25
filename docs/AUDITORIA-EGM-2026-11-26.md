# audit technical EGM v2 — Post-Remediación and Optimizaciones Avanzadas

- **date:** 26–27 of noviembre of 2026
- **Commit auditado:** `0664118` (`main`, 11 parches OBS + 111 inputs verificadas en `android/source-manifest.json`)
- **scope:** audit integral of 5 perspectivas (*Codebase Details*, *Hostile Design*, *Zoom-Out Architecture*, *Comprehension & UX/Docs*, *Inventive Catalyst / TRIZ*) after the remediación complete of EGM #1 (`0178efa`) and the optimizaciones avanzadas (`0664118`).

---

## 1. summary Ejecutivo and Métricas of the Repositorio (`HEAD 0664118`)

| layer | files | lines totales | Mayores modules |
| --- | ---: | ---: | --- |
| frontend Qt Android (`out/src/obs-studio/frontend/utility/android-tools.cpp`) | 1 | **11.251** | Monolito UI + paneles + Director Deck + WebRTC + ISO/Replay |
| layer native C++ (`android/app/src/main/cpp/`) | 39 | **15.991** | `obs-session.cpp` (1.666), `android-sources.cpp` (1.644), `android-multistream.cpp` (1.483), `android-graphics.cpp` (1.283), `android-srt.cpp` (1.191), `android-iso-replay.cpp` (988), `android-encoders.cpp` (948), `android-browser.cpp` (825) |
| layer Android Java (`android/app/src/main/java/org/obsandroid/port/`) | 28 | **13.833** | `LiveGraphicsManager.java` (3.129), `QtObsActivity.java` (1.459), `PtzControlManager.java` (1.027), `BrowserSourceManager.java` (818), `VtuberSourceManager.java` (815), `WebRemoteServer.java` (661) |
| documentation (`docs/*.md`) | 21 | — | includes fases historical 1–12, arquitectura, licenses, performance |

### state respecto to EGM #1

| Categoríto | EGM #1 (pre-`0178efa`) | EGM #2 (`0664118`) | Balance |
| --- | :---: | :---: | --- |
| **P0 Críticos** | 12 | **2** (regresiones acotadas of the changes nuevos) | −83 % |
| **P1 Altos (Estabilidad / security / Docs)** | 18 | **6** | −67 % |
| **P2 Medios (Arquitectura / UX / Accesibilidad)** | 14 | **8** | Deuda estructural and pulido touch |
| **Avances TRIZ of próxima generación** | — | **6** | Hoja of path v3 (GPU total and reloj unique) |

> [!NOTE]
> **Verificados as cerrados of EGM #1:** UAF/carreras JNI en `obs-session.cpp` and `android-session-gate.h`, ciclo of vida `CaptureService` + `WakeLock`, validation Zip-Slip/Zip-Bomb/ELF en `PluginInstaller`, aislamiento `WebRemoteServer` loopback + token efímero by session, endurecimiento WebView (`MIXED_CONTENT_NEVER_ALLOW`, `setAllowFileAccess(false)`, `onPermissionRequest`), `AndroidRgbaFrame` en `android-graphics.cpp`, PBO doble asíncrono en `android-bg-removal-filter.cpp`, mutex by instancia en `android-ndi.cpp`, `tex_cache` acotado en `android-encoders.cpp`, redacción of secretos en respaldos, and sincronización to/V en `android-iso-replay.cpp`.

---

## 2. findings Críticos (P0 — Resolver before of production)

### P0-1. captures by referencia of lambdas of the stack en threads desacoplados (`OpenBackupRestoreDialog`)
- **Ubicación:** `out/src/obs-studio/frontend/utility/android-tools.cpp:5631-5645, 5658-5681, 5697-5759`
- **Causa raíz:** the 3 `std::thread(...).detach()` (create respaldo, export `.zip`, restore) capturan `&setBusy` and `&refreshBackups` **by referencia** from the frame of the stack of `OpenBackupRestoreDialog`, and in addition `refreshBackups` captures `[&]` (referencias implícitas to `list`, `backupRoot`, `btnRestore`). although se deshabilita `btnClose`, the botón físico/gesto **Atrás** of Android (or the cierre of the ventana main) dispara `QDialog::reject()`, saliendo of `dlg.exec()` and destruyendo the variables local while the thread of trabajo or the evento `Qt::QueuedConnection` sigue pendiente → **Use-After-Free / Undefined Behavior**.
- **Remediación:**
  1. Reemplazar the captures `&setBusy` / `&refreshBackups` by lambdas with captures **exclusivamente by value** usando `QPointer<QListWidget>`, `QPointer<QPushButton>`, `QPointer<QLabel>` and `QString backupRoot`.
  2. Instalar to `eventFilter` or subclase minimum of `QDialog` that ignore `QEvent::Close` and `Key_Escape` while `isBusy == true` (or wait the finalización before of aceptar the cierre).

### P0-2. Fuga of handle `AMediaCodec` and contador of presupuesto en failures of `start_codec()`
- **Ubicación:** `android/app/src/main/cpp/android-encoders.cpp:465-522`
- **Causa raíz:** En the path fallback by buffer (`start_codec()`), the lines `465-469` incrementan `active_codec_counts[codec_name]` and marcan `budget_reserved = true`. if luego falla the validation of formato (`color_format != 19 && color_format != 21`, `:492-495`), `AMediaCodec_configure` (`:521`) or `AMediaCodec_start` (`:522`), the function retorna `fail(...)` **without invocar `reset_codec()`**. the códec created queda huérfano until the destructor and the cupo of concurrencia queda retenido artificialmente if the codificador se reconfigura or retries.
- **Remediación:** Invocar `reset_codec()` before of retornar `fail(...)` en the 3 ramas of error of `start_codec()` (exactamente as ya makes `start_codec_surface()`).

---

## 3. findings Altos (P1 — Estabilidad, Concurrencia, security and documentation)

### P1-1. Condiciones of carrera en `BrowserSourceManager.java` (zero-copy multi-thread)
- **Ubicación:** `android/app/src/main/java/org/obsandroid/port/BrowserSourceManager.java:78-83, 98, 240, 251-278`
- **Causa raíz:**
  1. `surfaceZeroCopy` (`:98`) is to `boolean` no `volatile`, written en the thread Main (`ensurePresentation`) and leído without sincronización from `captureHandlerFor(id)` (`:251`).
  2. `activeVisibleBrowserCount()` (`:78-83`) itera on `sInstances.values()` (to `HashMap` mutado en the thread Main by `createOrUpdate`/`destroy`) directamente from the thread of captures (`:256`), exponiendo `ConcurrentModificationException` to the add or delete invitados while other invitado is en vivo.
- **Remediación:** Declarar `volatile boolean surfaceZeroCopy;` and migrar `sInstances` to `ConcurrentHashMap<Long, BrowserInstance>` (or mantener to `AtomicInteger sVisibleCount`).

### P1-2. Limpieza incomplete of recursos GL and cache `EGLImageKHR` en `android-browser.cpp`
- **Ubicación:** `android/app/src/main/cpp/android-browser.cpp:209, 674-699`
- **Causa raíz:**
  1. `android_browser_shutdown()` (`:674-699`) runs `g_instances.clear()` and destruye `g_browser_oes.prog`/`vao` without liberar `hw.clear_pending()` ni `hw.destroy_gl_resources()` of instancias that toún vivan en the mapa.
  2. `BrowserHwState::img_cache` (`:209`) allows until 9 inputs (`> 8`) without etiqueta of generación (`reader_gen`), while that `ImageReader` uses `maxImages = 3`. if `ImageReader` se recrea (p. ej. to the volver of `interact()` or change transparency) conservando dimensiones iguales, the `AHardwareBuffer` anteriores quedan retenidos en `img_cache` until rebasar the umbral.
- **Remediación:** Drenar `clear_pending()` + `destroy_gl_resources()` on to copies of `g_instances` dentro of `android_browser_shutdown()`, reduce the tope of `img_cache` to `4` and purgarlo to the receive `setVisible(false)` or changes of mode.

### P1-3. Bloqueo of the thread GUI to the stop ISO and falta of drenaje en threads desacoplados to the close OBS
- **Ubicación:** `android/app/src/main/cpp/android-iso-replay.cpp:767-790`, `out/src/obs-studio/frontend/utility/android-tools.cpp:5631, 5658, 5697, 7801, 8057, 9320`
- **Causa raíz:**
  1. although the botón `Detener ISO` runs `StopIsoRecordingNow()` en to `std::thread`, `obs_android_iso_stop()` mantiene tomado `g_iso_mutex` during the drenaje paralelo (`hasta 1,2 s`). during that ventana, the `QTimer` of 1 s llama `obs_android_iso_get_stats()` en the thread GUI of Qt and queda blocked esperando the same `g_iso_mutex`.
  2. the 6 `std::thread(...).detach()` en `android-tools.cpp` no are contabilizados en to barrera of cierre (`std::atomic<int>` / `OBS_FRONTEND_EVENT_EXIT`), by lo that close the app en medio of to saved of replay or detención ISO can correr against `libobs` en process of apagado.
- **Remediación:** En `obs_android_iso_stop()`, move `g_iso_tracks` to to vector local under `g_iso_mutex` and soltar the mutex **before** of `release_iso_tracks_parallel()` (usando to `std::atomic<bool> g_iso_stopping` for that `get_stats` responda to the instante without block). add to contador atómico of trabajadores activos with guard against `androidFrontendClosing`.

### P1-4. Gobernador thermal of bitrate: latency initial and efecto of compresión en Tier 3
- **Ubicación:** `android/app/src/main/cpp/android-encoders.cpp:277-301, 603`
- **Causa raíz:** to the start to codificador when the device ya is en Tier 2 or Tier 3, `start_codec_surface()` configures the bitrate complete and no applies the factor thermal until the frame 60 (~2 s). in addition, recortar únicamente bitrate to the 65 % en 1080p during Tier 3 degrada the nitidez (macroblocking) with saving energético limitado, ya that the potencia of the SoC depende principalmente of the tasa of pixels (`W × H × FPS`).
- **Remediación:** Evaluar the tier thermal to the configure `start_codec_surface()` and reportar the bitrate efectivo en `obs_android_encoder_stats()`; planificar escalado of tasa of pixels (60→30 FPS or downscale en Tier 3) en Sprint 6 (ver TRIZ #6).

### P1-5. Exposición of tokens en UI and warnings faltantes en flujos sensibles
- **Ubicación:** `BrowserSourceManager.java:683`, `WebRemoteServer.java:173-279`, `android-tools.cpp:5690-5693`
- **Causa raíz:**
  1. `BrowserSourceManager.interact()` (`:683`) shows the URL complete (`inst.url`) en the title of the ventana, exponiendo keys of sala/tokens en screen (contradiciendo the política of privacy of the resto of the module).
  2. `WebRemoteServer.showQrDialog()` generates to QR with `http://127.0.0.1:4455/#token=...` without advertir to the user when no there is Wi-Fi/LAN active, no informa that the transporte LAN is HTTP en text plano, ni confirms with to Toast to the pulsar «disable LAN».
  3. `OpenBackupRestoreDialog` redacta keys RTMP/SRT/PTZ to the export (`:5598-5604`), but to the **restore** (`:5690-5693`) no advierte that sobrescribirá the keys current with values vacíos.
- **Remediación:** show only `Uri.parse(inst.url).getHost()` with `TruncateAt.END` en `interact()`; detectar `127.0.0.1` en `WebRemoteServer` for show warning of Wi-Fi + notice of network confiable HTTP + Toast to the disable LAN; advertir explícitamente en the confirmación of restore that the keys of streaming/SRT/PTZ deberán volver to ingresarse.

### P1-6. Contradicciones and desactualizaciones en documentation of the repositorio
- **Ubicación:** `docs/ARQUITECTURA.md:34-93`, `docs/DEPENDENCIAS.md:10-86`, `README.md:15, 23-24, 47, 66-67`, `docs/LICENCIAS.md:7, 16-35`, `docs/VERIFICACION-FASE1.md:54`
- **findings verificados:**
  1. `docs/ARQUITECTURA.md:79-93` conserva to section titulada *«integration Android propuesta, todavíto no implemented»* en time futuro, contradiciendo the lines `3-30` of the same document.
  2. `docs/DEPENDENCIAS.md` sigue en state pre-Fase 2 (afirma that no there is `targetSdk`, ni `dependencies-lock.json`, ni Qt Android, and expone the path local `C:\Users\derli\AppData\Local\Android\Sdk`).
  3. `README.md:47` todavíto afirma that *«browser and VTuber use entregas acotadas and conservan the copias CPU necessary»*, contradiciendo `README.md:15` (that to su vez must aclarar that the zero-copy `HardwareBuffer` applies to sources of browser opacas / **invitados individuales**, while that **Sala automatic** conserva transparency alfa by `PixelCopy`).
  4. `README.md:23-24` ubica the filter Quitar Fondo IA dentro of the submenú *tools → audio and color* (when is to filter of source of video) and vincula the gobernador thermal to the diálogo of Diagnóstico (where toún no se shows).
  5. `docs/LICENCIAS.md` omite `obs-advanced-masks v1.6.1`, `obs-stroke-glow-shadow v1.6.1` and `androidx.webkit:webkit:1.14.0`, presentes en `dependencies-lock.json` and `build.gradle.kts`.

---

## 4. Arquitectura Zoom-Out, Mantenibilidad and UX/Accesibilidad (P2)

### 4.1 Deuda estructural and duplicación of code
1. **Triplicación of the pipeline GLES `OesBlit` (~250 lines × 3):** `eglGetNativeClientBufferANDROID` / `eglCreateImageKHR` / `GL_TEXTURE_EXTERNAL_OES` is duplicado casi idénticamente en `android-sources.cpp`, `android-browser.cpp` and `android-hw-video.cpp`, ejecutando in addition ~13 consultas síncronas `glGet*`/`glIsEnabled` by source and fotograma.
2. **Duplicación of `AttachCurrentThread` (39 ocurrencias en 8 files C++):** only `android-browser.cpp` encapsula `JniAttachGuard`; the other 7 files repiten the boilerplate of attach/detach JNI.
3. **Monolitos of difficult mantenimiento:** `android-tools.cpp` alcanzó **11.251 lines** and `LiveGraphicsManager.java` **3.129 lines**. divide `android-tools.cpp` en 5–6 unidades (`android-tools-webrtc.cpp`, `android-tools-director.cpp`, `android-tools-iso-replay.cpp`, `android-tools-graphics.cpp`, `android-tools-mobile-ui.cpp`, `android-tools-core.cpp`) aceleraríto compilaciones incrementales and reduceíto the superficie of conflictos en futuros parches OBS.
4. **Superficies of control superpuestas:** currently coexisten 5 formas distintas of change scenes en vivo (`Modo Interfaz Móvil`, `Director Deck`, `Botón Flotante`, `Control Remoto Web` and `Modo Directo Seguro`). Conviene posicionar **Director Deck** as panel main of production touch en vivo and unificar the acceso fast from the barra mobile.

### 4.2 Pulido of UX, Textos en Español and Accesibilidad touch
1. **Tildes and símbolos faltantes:** Diálogo SRT (`android-tools.cpp:5140-5298`: `moviles`, `conexion`, `telefono`, `Contrasena`, `parametros`), barra mobile/docks (`android-tools.cpp:9986-11097`: `Movil`, `Menu`, `clasico`, `%1C` without `°`), `WebRemoteServer.java:415` (`Token invalido`), `QtObsActivity.java:281,308,635` (`moviles`, `Grabacion`).
2. **Jerga of ingenieríto expuesta to the user:** delete `≥48dp` of the titles visibles of the Director Deck (`:9102, 9447`), `GPU zero-copy` (`:8745`), `Puente JNI` (`:7150`), `libndi.so sender / NDIlib_send_*` (`:9426`) and `dlopen()` (`QtObsActivity.java:1015`).
3. **states visuales and retroalimentación incomplete:**
   - En **Director Deck** (`:9124, 9248-9255`), `btnMic` aparece en verde as `MIC ACTIVO` although no exista none source `android_microphone` en the collection.
   - En **titles Avanzados** (`:9064-9066`), after `autoHideSec` the botón changes to azul `#2563eb` en lugar of the verde `#16a34a` original, and the 3 spinboxes (`In / Out / Auto`) carecen of etiquetas individuales and `setSpecialValueText("Manual")`.
   - En **ISO**, the encabezado always dice *«files MP4 independent»* although esté marcado *mode Mosaico 2×2*, no shows contador `X/4`, and `btnStop` remains enabled estando stopped.
   - Faltan **states vacíos** and deshabilitación of botones without selection en `Director Deck`, `ISO`, `Instant Replay`, `Títulos Avanzados`, `Respaldo/Restaurar` and `Audio Pro`.
4. **Geometríto of diálogos and blancos touch (<48dp):**
   - `QtObsActivity.showQrDialog()` (`:1271-1334`) no uses `ScrollView`, by lo that the QR of `240dp` se recorta en teléfonos en orientación horizontal.
   - 8 diálogos (`SRT`, `HDMI`, `PTZ`, `ISO`, `Replay`, `WebRTC`, `Títulos`, `Director Deck`) use tamaños fijos `520×560` without acotar to `screen()->availableGeometry().size()`.
   - Controles of barra mobile (`28–30px`) and barra of docks web (`20×22px`) are demasiado pequeños for operación touch confiable en vivo; botones `🎨` and `↻` e images QR carecen of tooltips/`contentDescription`.

---

## 5. Catalizador Inventivo (TRIZ) — 6 Saltos of Arquitectura for v3

| # | Contradicción current | solution inventiva (TRIZ) | Impacto esperado |
| :---: | --- | --- | --- |
| **1** | **Zero-Copy GPU vs. transparency Alfa** (`LiveGraphicsManager` renderiza en CPU Skia + 2 copias RGBA; `BrowserSourceManager` cae to `PixelCopy` with `transparent=true`). | Renderizar `LiveGraphicsManager` en GPU with `HardwareRenderer` + `RenderNode` (API 29+) toward `ImageReader(HardwareBuffer)` with alfa; add `u_preserve_alpha` to `kBrowserOesFS`; for VTuber WebGL2, empaquetar RGB+Alfa side by side en `HardwareBuffer` without `glReadPixels`. | 0 bytes/s of copies CPU en charts 30 FPS and overlays transparentes. |
| **2** | **Doble conversión of color en `encode_texture2`** (`RGBA → NV12` en libobs → `NV12 → RGB` en shader → `RGB → NV12` en ISP MediaCodec + 2× `eglMakeCurrent`/frame). | pass RGBA directo to the `ANativeWindow` of MediaCodec en mode Surface and mantener the contexto EGL *sticky* en the thread dedicado of the codificador. | −2 pasadas of shader full-res by codificador/frame and smaller pérdida cromática 4:2:0. |
| **3** | **Readbacks CPU forzados by WebRemote and Quitar Fondo IA** (`obs_add_raw_video_callback` enables readback 30–60 FPS by 6 s for to vista of 5 FPS; MediaPipe corre en CPU without `Delegate.GPU` with 4 copias). | Reemplazar `obs_add_raw_video_callback` by captures PBO 5 FPS under demanda en `obs_add_main_render_callback` toward `DirectByteBuffer` reutilizable; enable `Delegate.GPU` + `DirectByteBuffer` ping-pong (or `AHardwareBuffer`) en `BgSegmenterManager`. | −85 % of readbacks GPU en WebRemote and descarga of CPU en segmentación IA. |
| **4** | **Triplicación `OesBlit` and SRT/UVC en CPU** (3 copias of `EGLImageKHR` + 13 `glGet*`/frame; SRT decodifica en 4 threads FFmpeg CPU; UVC converts NV12→I420 en CPU). | Unificar en `AndroidAhbTextureSink` with `reader_gen` and without `glGet*`; reutilizar decodificador `AMediaCodec` → `AImageReader` for SRT H.264/HEVC; entregar `VIDEO_FORMAT_NV12` directo en `android-uvc.cpp`. | same sink zero-copy for camera, screen, browser, video HW and SRT; cero `sws_scale` en UVC NV12. |
| **5** | **Multiplicación of `VirtualDisplay` and audio Base64 en WebRTC** (4 invitados = 4 `VirtualDisplay` + 12 superficies + 50 allocs Base64/s by invitado en `PageAudioBridge`). | mode **Atlas 2×2** en 1 only `VirtualDisplay` with sub-sources UV en `android-browser.cpp`; migrar `PageAudioBridge` of Base64 `@JavascriptInterface` to `WebViewCompat` binario `TYPE_ARRAY_BUFFER`. | −75 % of carga SurfaceFlinger/VRAM en llamadas of 4 invitados and cero GC en audio web. |
| **6** | **Emergencia thermal Tier 3 and 5 dominios of reloj to/V** (recortar only bitrate en 1080p generates artefactos; `android-hw-video` slow-mo and `android-srt` use `os_gettime_ns()` desacoplado of PTS). | Gobernador thermal by **tasa of pixels** (Tier 2: Bokeh 1/4 res + screen 720p; Tier 3: decimación 60→30 FPS or downscale IDR en stream); unificar `AndroidSyncClock` with anclaje PTS/PLL and `AudioTimestamp` en audio of screen. | Streams estables under calor extremo and lip-sync <15 ms incluso en Replay 0.5× and SRT. |

---

## 6. state of Remediación (Sprints 5 and 6 Aplicados)

- **Sprint 5 — closed to the 100 %:**
  - **P0-1 (closed):** `OpenBackupRestoreDialog` migrado to lambdas with captures exclusiva by value (`QPointer`, `QString`) + `BusyCloseGuard` bloqueando cierre/Atrás while corre the respaldo/restauración.
  - **P0-2 (closed):** `start_codec()` en `android-encoders.cpp` invoca `reset_codec()` en the 3 paths of error (`color_format`, `configure`, `start`).
  - **P1-1 (closed):** `BrowserSourceManager` migrado to `ConcurrentHashMap` and `volatile boolean surfaceZeroCopy`.
  - **P1-2 (closed):** `android_browser_shutdown()` drena `clear_pending()` and `destroy_gl_resources()` of all the instancias before of delete the programa OES; `img_cache` acotado to `<= 4`.
  - **P1-3 (closed):** `obs_android_iso_stop()` suelta `g_iso_mutex` before of the drenaje paralelo usando `g_iso_stopping` no bloqueante; all the threads detached of `android-tools.cpp` respetan `androidFrontendClosing`.
  - **P1-4 (Parcial / Mejorado):** Factor thermal initial aplicado to the arrancar `start_codec_surface()` and reportado en `obs_android_encoder_stats()`.
  - **P1-5 (closed):** title of `BrowserSourceManager.interact()` shows only the host (without tokens) + botón Atrás; `WebRemoteServer` advierte falta of Wi-Fi (`127.0.0.1`), notice HTTP local and Toast to the disable LAN; restore respaldo advierte explícitamente on keys redactadas.
  - **P1-6 (closed):** `README.md`, `docs/ARQUITECTURA.md`, `docs/DEPENDENCIAS.md` and `docs/LICENCIAS.md` alineados with the state real current.
- **Sprint 6 — Victorias rápidas TRIZ + Pulido UX/A11y APLICADOS:**
  - **TRIZ #3/#4:** `android-uvc.cpp` entrega `VIDEO_FORMAT_NV12` directo to `libobs` (cero `sws_scale` CPU), `BgSegmenterManager` habilita `Delegate.GPU` with fallback automatic CPU, and `obs-session.cpp` limita the copias of vista WebRemote to ~6 FPS and 2,5 s of inactividad.
  - **UX/A11y:** Corregidas tildes en SRT/mobile/WebRemote/QtObsActivity, deleted jerga technical (`≥48dp`, `GPU zero-copy`, `Puente JNI`, `dlopen()`), botón of microphone real en Director Deck (`SIN MICRÓFONO` if no there is source), QR horizontal with `ScrollView` en `QtObsActivity`, tamaños acotados to screen en 8 diálogos, botones touch more grandes en docks web and barra mobile, contadores/states vacíos en ISO, Replay, audio Pro, Respaldo and Director Deck.
- **Sprint 7 — Hoja of path futura (v3):**
  - Extraer `AndroidAhbTextureSink` + `JniAttachGuard` shared, divide `android-tools.cpp` en modules temáticos, GPU `HardwareRenderer` for `LiveGraphicsManager`, `encode_texture2` RGBA directo + EGL sticky, Atlas WebRTC 2×2 + audio binario `WebMessage`, and `AndroidSyncClock` + gobernador thermal by tasa of pixels en Tier 3.

## review later — 30 of noviembre of 2026

this informe conserva the diagnóstico and the cierres historical of the days 26–27. the ronda of the 30 of noviembre reabrió específicamente the garantíto of the P1-3: move recursos ISO fuera of the mutex and check `androidFrontendClosing` no esperaba the duration complete of the worker. the remediación later adds to barrera of operaciones ISO/replay and protege the alternancia of interfaces with trabajos pendientes. also corrige persistencia and documentation after the incorporación of the frontend Flutter predeterminado. Ver [audit](audits/2026-11-30/goldfish_review_report.md) and [changes and tests](audits/2026-11-30/remediacion.md); those results no se atribuyen retrospectivamente to this date.
