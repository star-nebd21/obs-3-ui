# Correcciones EGM — 30 of noviembre of 2026

the user aceptó the ocho propuestas of the ronda 1 using «applies the CORRECCIONES». Se aplicaron to code and documentation on HEAD `711c1456a24b8e2149ba59f6a4258bc9d97ebf22`, as changes local without commit. `goldfish_review_report-ronda1.md` conserva the diagnóstico previous to the changes. the resolution of these propuestas no equivale to convergencia EGM ni to to new aprobación by Goldfish.

## changes aplicados

| finding | Corrección |
| --- | --- |
| EGM-01 | Preview mantiene to referencia fuerte publicada atómicamente; render deja of adquirir `g_fe_mutex`. Start/stop/reconfiguración se serializan with mutex of ciclo of vida. the restart waits fuera of the mutex of the controlador, checks errors e intenta restore the video previous; no saves settings fallidos ni allows changes of video with outputs activas. |
| EGM-02 | the barrera reutilizable `AndroidSessionGate` admite instancias independent. ISO/replay protege toda the duration of sus operaciones, included the recursos local retirados of globals; shutdown closes admisión and waits before of destruir recursos. |
| EGM-03 | Se comprueban outputs libobs, operaciones ISO/replay and exports Java. Qt verifies/saves/blocks UI en su thread and contabiliza sus seis tipos of workers detached from the momento of programarlos. the change se rejects with notice while there is trabajo. the process `:switch` exige confirmación of preparación and checks the muerte of the process previous; se retiró the supuesto of cierre basado en 120/220 ms. |
| EGM-04 | Se sustituyó the saved parcial of cierre by the helper merged shared, without bloqueo recursivo. volume/mute and selection of scenes marcan changes. the filters no available se conservan to sola vez, also en audio global. |
| EGM-05 | change collection libera the channels globales 1–6 and carga the of the collection entrante. save deletes keys of channels ausentes; to collection saved without microphone no receives to microphone of fallback. |
| EGM-06 | the service se carga and updates conservando tipo, autenticación and fields no editados. if server/key no cambiaron, the file no se reescribe. the settings of autenticación preservados also se entregan to the service RTMP created by Flutter. no se probó autenticación against to server real. |
| EGM-07 | Flutter `3.44.4`, review `ad70ec4617166f1c38e5d2bfd388af71fda14f06`, Dart `3.12.2`, fijados en the lock. the preflight exige that SDK incluso with AAR previous. Se compares fingerprint of sources/assets/pubspec/locks en lugar of timestamps; to cache without fingerprint se reconstruye. |
| EGM-08 | README, Arquitectura, dependencies and Plataformas mobile describen Flutter predeterminado, Qt alternativo, propietarios by mode, selection of plugins and restart of process. the audit historical se conserva with note of review later. |

the changes Qt se preservan en `patches/obs-studio/0015-android-egm-ui-switch-drain.patch` and en the hash updated of `android/source-manifest.json`. `upstream/obs-studio` remains without modificaciones.

## Correcciones of the ronda 2

after of to new review EGM (no limpia), se aceptaron and aplicaron sus tres findings. the resolution is local to the code/documentation; no equivale to convergencia of Goldfish ni to to ronda limpia.

| finding | Corrección later |
| --- | --- |
| EGM-R2-01 — contrato of grupos Qt | the loader Flutter combines `sources` and `groups`, deduplica objetos by UUID/name and carga the referencias of grupo. the saved conserva the dos lists separadas, sustituye grupos obsoletos and evita guardarlos also as sources normales. Grupos no aparecen as scenes conmutables. Se conservan filters of plugins no cargados en grupos and sources. |
| EGM-R2-02 — error RTMP without sincronización | to mutex dedicado protege each lectura, write and deleted of `g_stream_error`; the callback of RTMP no toma `g_fe_mutex`. the regresión publica from the callback of parada real with 6.000 messages of longitudes variables while JNI consulta the state 500 veces. no se probó to server RTMP real ni ThreadSanitizer. |
| EGM-R2-03 — cita of barrera incomplete | Se enlazan the logs efectivos of the execution initial and repetida by separado, manteniendo sus conteos reales. |

evidence of device: `ronda-2/device-regression-fixed.json`, PASS en Samsung SM-S931B, API 37, run ID `6d016f67dfbf44c3a96b24e09ea4c794`. the test valida renombrado, transformaciones and flags of hijos, deduplicación, eliminación without resurrección, saved to the stop the engine, persistencia of volume/mute and the publicación concurrente of the error. the caso of grupos uses to collection sintética and no toca data of the user.

## build

- frontend Qt: target `obs-studio` compiló/enlazó with CMake/NDK. Se emitieron siete warnings of inicialización added en sections ajenas to the corrección; no errors. evidence: `qt-build.log`.
- APK of regresión: application separada `org.obsandroid.port.egmtest`, C++/JNI/Java reales, build debug. Se instaló and lanzó en Samsung SM-S931B by USB, Android API **37** (observado with ADB; compile/target SDK of the proyecto sigue en 36).
- APK final updated after R2: `build-apk.ps1 -FlutterPath C:/dev/flutter -WithOmt -WithSceneSwitcher`, ID `org.obsandroid.port`. build exitosa; evidence `ronda-2/final-gradle-build.log` and `artefacto.json`. Se conservan OMT and Advanced Scene Switcher en the empaquetado. no se instaló on the application habitual.

Artefacto updated: `artifacts/egm-2026-11-30/obs-android-egm-arm64-debug.apk`; SHA-256 `FEB1F03CA7CAADA1D2F8CD93D8E1F31F6C6E2888E373EA699BEB5F0437D8EA70`.

## Regresión en device

**PASS**, run ID `c23facc587af44d9b5d8b13d66644de5`; result complete en `device-regression.json`.

the application of diagnóstico uses to process `:egmtest` and to folder new with data sintéticos. no logs hosts of camera/microphone ni starts outputs of network. Su ImageReader consumes realmente the cuadros of Preview; the operaciones se ejecutan against the libobs and JNI compilados of the proyecto.

Se comprobó:

1. Callback of Preview paused of forma controlada while comienza the restart of video; the callback continues and the restart termina. after se completaron seis changes adicionales of FPS with preview adjunto.
2. Carga to → B with devices/mute different, seguida of C without audio global. B gets su propio audio and C remains without channels; save C no incorpora the microphone previous.
3. hide source and change volume/mute, seguido directamente of the cierre of engine without CRUD intermedio: the changes llegan to the JSON. the filter of plugin no cargado conserva su sentinel and no se duplica after guardados repetidos.
4. change tema and close without changes of streaming conserva `service.json` byte to byte. edit explícitamente the key sintética conserva autenticación, password and fields adicionales.
5. change of interface and reconfiguración of video rechazados during to output local of video without network. the check of reposo yes admite the session inactive.
6. Stop ISO paused after of retirar globals: shutdown waits the operación, the check of change of mode the detecta and the consultas ISO later to the cierre se rechazan. this test controla duration of the operación with pistas vacías; no valida finalización of 1/4 recordings ISO reales.
7. the reserva Java of change of mode se rejects while is contabilizada to exportación and vuelve to admitirse when termina.

the instrumentación of barreras is limitada to the build Debug (`OBS_ANDROID_EGM_TEST`); the paths of production are the mismas that ejercita the test. the application of diagnóstico can retirarse after of capture the evidence; no uses the collections of the application habitual.

## other comprobaciones

- **PASS** `test-session-gate-device.ps1`: the execution original registró 3.564 aceptados and 56.436 rechazados en `session-gate-original-result.log`; the replay R2 registró 2.490 and 57.510, respectivamente, en `ronda-2/session-gate-result.log`. `session-gate.log` conserva the output of the wrapper, no the result efectivo.
- **PASS** application limpia of **15 parches** to the commit OBS fijado, en copies independent local; **111/111 hashes LF** coinciden tanto en the reconstrucción as en `out/src/obs-studio` (`reproducibilidad-15.json`). `prepare-source.ps1` acepta the árbol preparado. this check no reconstruye all the dependencies from cero.
- **PASS** `flutter analyze --no-pub`: without problems. no se modificó Dart during the remediación.
- **PASS** SDK ausente or review distinct se rechazan en preflight (`flutter-preflight.log`). the SDK fijado se aceptó en all the compilaciones.
- **PASS** parseo of scripts PowerShell modificados and `git diff --check` with the configuration normal of the repositorio.

## playback

```powershell
& ./scripts/test-session-gate-device.ps1 -Serial '<serial USB>'
& ./scripts/test-egm-device.ps1 -Serial '<serial USB>' -FlutterPath '<raíz del SDK Flutter fijado>'
# El script anterior genera/instala solo org.obsandroid.port.egmtest.
# Generar después el APK habitual, pues comparten la ruta de salida Gradle:
& ./scripts/build-apk.ps1 -FlutterPath '<raíz del SDK Flutter fijado>' -WithOmt -WithSceneSwitcher
```

## Límites and next checkpoint

no se hizo transmission to servers públicos, test of reconexión/autenticación real, session long, test with several fabricantes ni review touch. no se ejecutó the change complete Qt ↔ Flutter from sus screens: se compilaron ambas paths and se probaron barreras native/Java of reposo with fixtures. Tampoco se validó the copies SAF real ni finalización ISO with múltiples codificadores. the test of restauración of the video ante to failure real of EGL/driver queda pendiente.

to the close the remediación initial, the ocho changes aceptados were implementados and the comprobaciones anteriores had pasado. Todavíto no se had run to new ronda EGM; no se declaró convergencia.

## Seguimiento of the ronda 2

the review later yes se ejecutó by petición of the user and **no quedó limpia**: 1 Blocker (contrato incomplete of grupos Qt to the cargar/save en Flutter), 1 Major (carrera preexistente of publicación of error RTMP) and 1 Nit (cita incomplete of the log original of barrera). Se reabrió específicamente EGM-04 for grupos. after the aprobación later, the tres correcciones se aplicaron and validaron; the changes, límites and evidence of device se registran en [the informe updated of ronda 2](ronda-2/goldfish_review_report.md). the review historical sigue no limpia and no se declara convergencia until other ronda EGM.
