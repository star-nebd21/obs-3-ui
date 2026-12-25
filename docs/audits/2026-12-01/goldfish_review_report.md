# Goldfish Annotated Review Report — OBS Android (proyecto complete)

**date:** 1 of diciembre of 2026.\
**base auditada:** `HEAD 4569f4c` + árbol of trabajo with changes local (parches `0017`–`0022` without commit, `GraphicsDriverSelector.java`, `set-android-renderer.ps1`).\
**Estándar:** [`../2026-11-30/criterios.md`](../2026-11-30/criterios.md).\
**result:** **no limpio**. there is 2 Blocker, 17 Major and 6 Nit verificados. no there is convergencia EGM.

**Seguimiento later:** [correcciones local, tests and límites](remediation.md). the result previous corresponde to the base auditada and se conserva as record historical.

## method

- Hubo cuatro reviewers Goldfish independent, of only lectura and without acceso to the historial of the padre: `codebase_details`, `design_critic`, `zoom_out` e `inventive_catalyst`. all terminaron su informe.
- the Elefante (orquestador) volvió to read en the code each finding that se conserva aquí. Se descartaron or rebajaron the findings cuya cadena causal no resistió that lectura (ver the section *Rebajados / refutados*).
- **Comprobaciones ejecutadas:**
  - `python scripts/verify-patch-manifest.py`: **PASS**, 22 parches and 115 inputs.
  - `flutter analyze --no-pub`: **PASS**, `No issues found!`.
  - Se compiló the APK `-WithOmt -WithSceneSwitcher` and se instaló en to Samsung SM-S931B. Se verificó the brightness of the preview Qt en Vulkan (ANGLE) and en GLES.
- **Límites:**
  - no se compiló from cero ni se ejecutaron sanitizers.
  - no se reprodujeron en the device the carreras inferidas (recording, UVC, NDI and encoder).
  - the reviewers no pudieron listar directories. the correspondencia between the parches `0017`–`0022` and the árbol the confirmó the orquestador with `verify-patch-manifest.py`.

## Blockers

### EGM-B1 — Flutter publica and deletes the recording before of that the muxer MP4 termine
- **code:** `obs-flutter-engine.cpp:1312-1335` (`fe_stop_record_locked`); `plugins/obs-outputs/mp4-output.c:457-460,533-534`; `ObsHost.java:371-391,456-490`.
- **Cadena causal:**
  1. `obs_output_stop()` only fija `stop_ts`.
  2. the cierre real (`mp4_output_actual_stop`, that writes the `moov`) ocurre after, when llegan packages with `dts ≥ stop_ts`.
  3. without wait the señto the `stop`, `fe_stop_record_locked` llama to `obs_android_on_recording_finished()`.
  4. `ObsHost` copies the file to MediaStore. if the cantidad of bytes copiados coincide with `src.length()`, runs `src.delete()`.
- **Impacto:** the MP4 publicado can quedar without `moov`. in addition, the muxer can terminar of write on to inodo ya desvinculado, with lo that se pierde the recording. the risk aparece en each «stop recording» en Flutter.
- **Propuesta:** connect the señto the `stop` of `g_rec_out` (or wait fuera of `g_fe_mutex` to that `!obs_output_active`) and export only after. add to regresión that pare the recording and valide the MP4 with `ffprobe`.

### EGM-B2 — to the close Flutter, se sobrescribe the configuration of output of Qt en `basic.ini`
- **code:** `obs-flutter-engine.cpp:499-521` (lectura), `569-599` (write) and `2256` (se llama always en `flutterStopEngine`).
- **Cadena causal:**
  1. the lectura uses only `[SimpleOutput]` and `[AdvOut] RecTracks`.
  2. the write copies those values on `[AdvOut] Encoder/RecFilePath/RecFormat2/FFVBitrate` and `[SimpleOutput] RecEncoder`, without have en cuenta `[Output] Mode`.
- **Impacto:** if to user configuró output advanced en Qt, enters to Flutter and vuelve to Qt, pierde encoder, path, formato and bitrate of recording although no haya edited nada. the pistas of Qt en mode simple (`[SimpleOutput] RecTracks`) tampoco se sincronizan.
- **Propuesta:** persistir only the fields that se editaron (with to flag of changes) and respetar `[Output] Mode`. no write `basic.ini` to the close without changes.

## Major

| ID | finding | evidence verified | Propuesta |
| --- | --- | --- | --- |
| M1 | if `applyChoice()` falla, the app equal mata and restarts the process. | `QtObsActivity.java:1270-1283`; `FlutterStudioActivity.java:793-813` | validate and apply the driver before of `beginUiSwitch()`, or abortar and reabrir the gate. |
| M2 | the diálogo «stop e ir to Escritorio» no stops nada, desmonta the preview and the error se descarta. | `main.dart:466-501`; `obs_bridge.dart:840-844` | stop outputs and wait the state; if falla, volver to adjuntar the preview. |
| M3 | `flutterStopEngine` no llama to `obs_shutdown()`. if se reabre the app en the same process, `obs_startup()` falla. | `obs-flutter-engine.cpp:2162,2177,2263-2264` | make to shutdown complete, or permitir reentrar if `obs_initialized()`. |
| M4 | `VtsApiServer` no valida `Origin` and entrega tokens without aprobación. Cualquier page en the teléfono can controlar the avatar. Pool of threads without límite. | `VtsApiServer.java:61,121-142,202-205` | reject `Origin` web, pedir aprobación en the UI, acotar the pool and the tokens. |
| M5 | WebView concede camera and microphone without preguntar to orígenes `vdo.ninja`/`jitsi`/localhost, also dentro of iframes of overlays of terceros. | `BrowserSourceManager.java:533-559` | Opt-in by source and validate against the frame main. |
| M6 | Se elige MKV, but se records MP4 with `mp4_output`. | `obs-flutter-engine.cpp:1473-1474,1507` | Implementar `.mkv` with `ffmpeg_muxer` or quitar the option. |
| M7 | `stop_all` disables the keepalive although the recording siga enables, and `refresh_broadcast_keepalive` no considera `g_rec_out`. | `obs-flutter-studio-ops.cpp:96-108,461` | to agregador unique as `SyncBroadcastKeepalive` of Qt. |
| M8 | Flutter never informa the state of second plano: `obs_android_set_app_foreground` only se llama from Qt. the reposo `android_bg_idle` no actúto en the mode by default. | none llamada en `java/` ni en `cpp/` of the app; `obs-android.c:9`; `obs-video.c:1165,1233` | Exponerlo en `NativeBridge` and llamarlo en `onStart`/`onStop`. |
| M9 | `AImage_delete` se runs inmediatamente after adquirir the AHB. the productor can reescribir the buffer while GL lo muestrea. in addition, se filters the AHB if falla `ensure_hw_oes_ready()`. | `android-hw-video.cpp:534-537,591,688`; same patrón en `CameraController`/`BrowserSourceManager` | Retener the `AImage` until the blit, as makes `ScreenController`, and liberar the AHB fuera of the `if`. |
| M10 | no there is fence GPU between the contexto of libobs and `encoder.egl_ctx`: only se makes `gs_flush()`. | `obs-video.c:507-509`; `android-encoders.cpp:749-777` | `glFenceSync` en the productor and `glWaitSync` en the encoder. |
| M11 | NDI: `android_ndi_shutdown` makes `dlclose` after of to `obs_output_stop` asíncrono. copies punteros crudos fuera of the mutex and uses to stride fijo `width*4`. | `android-ndi.cpp:732,764-775,816-835` | wait to that the output quede inactive, use `shared_ptr` and `linesize[0]`. |
| M12 | UVC: `REAPURB` bloqueante without timeout, and `stop` llega from `onReceive`, with risk of ANR. `startUvcCapture` no is atómico with `stop_all`. | `android-uvc.cpp:435,496-505,512-529` | `poll` with `REAPURBNDELAY`, reap after `DISCARDURB` and to only mutex. |
| M13 | `gs_texture_unmap` reads to PBO that se mapeó without `GL_MAP_READ_BIT` (intercambio BGRA), lo that is UB en GLES 3.2. | `gl-texture2d.c:201,235-237` | use swizzle of textura or mapear with lectura and write. |
| M14 | if the device no has `EGL_EXT_image_gl_colorspace`, the pbuffer sigue en sRGB and the AHB en UNORM. Reaparece the oscurecimiento of the preview Qt corregido hoy. | `gl-android-egl.c:145-162,312-317,505-520` | use to pbuffer lineal when `!image_gl_colorspace_supported`. |
| M15 | `ObsHost` (host en Flutter) se desvió of `QtObsActivity`: `pickNdiLibrary` empty, `resolveContentUri` is to stub, no there is exportación SAF ni `thermal_headroom`. | `ObsHost.java:305-343,371-410,521-531` | to unique host shared by the dos modes. |
| M16 | licenses and documentation: GeckoView (MPL-2.0) no figura en no document ni lockfile (0 coincidencias). Advanced Scene Switcher falta en the lock. `README` dice that `.QtObsActivity` se can launch, but no is exportada. | `build.gradle.kts:63`; `docs/LICENCIAS.md`; `dependencies-lock.json`; `README.md:16,47` | log the dependencies and licenses and corregir the README. |
| M17 | the CI uses JDK 17 (the documentation pide 21) and only corre `gradlew help`. no compila Java/C++ ni corre `flutter analyze`. | `.github/workflows/android-ci.yml:31-33` | Alinear the JDK and add `flutter analyze` and build Java. |

## Nit

| ID | finding | evidence |
| --- | --- | --- |
| N1 | the etiquetas muestran literalmente `Pista ${i + 1}` by the `$` escapado. | `main.dart:3732`; `studio_pro_widgets.dart:879` |
| N2 | the control of monitorización has 3 states although Android uses `null-audio-monitoring`; «only monitor» salta to 2. | `studio_pro_widgets.dart:843`; `obs-flutter-engine.cpp:1756` |
| N3 | if `glClientWaitSync` devuelve `GL_WAIT_FAILED`, the slot never se libera and the source RGBA se congela. | `android-rgba-frame.cpp:204-206` |
| N4 | `mImportExec` no se apaga en `onDestroy`. | `FlutterStudioActivity.java:56,1180-1182` |
| N5 | Harness legado of Fases 2–6 (some 500 lines) and 3 probes of debug obsoletas; `test-capture-device.ps1` sigue citado en the README. | `obs-session.cpp:1297-1815`; `android/app/src/debug/` |
| N6 | Duplicaciones en Dart (`_kQuickPlatforms`, marcos of hojas, diálogos of name) and to `#ifdef __ANDROID__` duplicado en `SimpleOutput.cpp`. | Ver the informe of `zoom_out` |

## Contradicciones estructurales (TRIZ, `inventive_catalyst`)

1. **Zero-copy vs. contrato NV12:** the pipeline makes RGBA → NV12 → RGB (shader of the encoder) → YUV (MediaCodec). Conviene to fast-path RGBA toward the Surface of the encoder, with fence.
2. **Aislamiento by process vs. to only plano of control:** dos hosts Java and tres motores C++ (Qt, Flutter and the harness legado). Conviene to `ObsHost` unique and delete the harness.
3. **Optimización GPU vs. sincronización:** the preview Qt entrega the AHB without fence to the consumidor, and `AndroidRgbaFrame` makes `memcpy` under the same mutex that the thread chart. Conviene use slots with state and to native fence fd.
4. **saving thermal vs. bitrate dynamic:** the factor thermal multiplica on the bitrate ya reducido by congestión (`android-encoders.cpp:284-303`). Conviene separar base, network and factor thermal.

## Rebajados / refutados

- **Interbloqueo `g_fe_mutex` and `obs_reset_video`:** refutado. the preview uses `atomic_load` and the reset libera the mutex.
- **Omitir `gs_enter_context`/`gs_begin_frame` en `obs-video.c`:** correct. `device_begin_frame` no makes nada en `libobs-opengl`.
- **`COPY_TYPE_ARB`:** correct. the unique par of formatos distintos possible is `SRGB8_A8` ↔ `RGBA8`, that is compatible, and exists fallback by FBO.
- **`cur_render_target` persistent:** correct en the caso nominal, because each textura has su propio FBO. the borde of to failure of `glFramebufferTexture2D` queda as risk smaller.
- **`gl_hot_success` and errors GL «pegajosos»:** rebajado to observación. Depende of that ocurra before to error GL real. Se recomienda verify `ptr` of `glMapBufferRange` en lugar of `gl_success()`.
- **UAF en `usbfs` after `DISCARDURB`:** rebajado. usbfs copies the data to the user en the reap, así that se conserva only the risk of bloqueo (M12).
- **`WRITE_SECURE_SETTINGS` and componentes exportados:** without superficie IPC. only `LauncherActivity` is exportada and the selector valida and revierte.
- **Grupos Qt, error RTMP and `ModeSwitchActivity` with waits fija:** siguen corregidos, as se verificó en the ronda 3 of the 30/11.

## Prioridad sugerida

1. **B1** (pérdida of recordings) and **B2** (configuration of Qt pisada).
2. **M1, M2, M6 and M7:** failures visibles for the user with arreglos acotados.
3. **M4 and M5:** fronteras of confianza.
4. **M8–M14:** robustez native and GPU.
5. **M15–M17:** deuda of paridad, licenses and CI.
