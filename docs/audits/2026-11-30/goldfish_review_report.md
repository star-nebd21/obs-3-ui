# Goldfish Annotated Review Report — OBS Android

**date:** 30 of noviembre of 2026, America/Asuncion.\
**Target:** `docs/audits/2026-11-30/contexto.md`, full file, lines 1–60.\
**HEAD auditado:** `711c1456a24b8e2149ba59f6a4258bc9d97ebf22`.\
**Status: resolved.** the user aceptó implementar the ocho correcciones. changes aplicados and comprobaciones en [remediacion.md](remediacion.md). the ronda initial se conserva en `goldfish_review_report-ronda1.md`. the [ronda 2](ronda-2/goldfish_review_report.md) is completada with 1 Blocker, 1 Major and 1 Nit pendientes; no there is convergencia EGM.

## result and scope

the tres reviewers devolvieron nueve findings formales: to same interbloqueo apareció en dos revisiones independent. the consolidación deja **8 findings unique: 2 Blocker and 6 Major**. all se clasifican as **PROPOSE FIX**; no there is CONTEST, ESCALATE ni DECLINE. Se conservan the severidades recibidas; Blocker is the clasificación EGM definida en `criterios.md`, no to equivalencia automatic with P0 of production.

the defectos se sustentan en lecturas of the code and sus recorridos; no se observaron crashes, pérdidas of files ni deadlocks en device en this ronda. the cierres anteriores se contrastaron where the scope lo permitió. no must interpretarse as audit exhaustiva of all the functions or certificación for production.

## method and trazabilidad

- package official: `https://github.com/google/elephant-goldfish-model`, review `46933754e63c0424daa9c270d7e0734245d79560`, descargado to `out/audit-egm-tool-2026-11-30/` without installation global.
- Flujo: `skills/egm-review-loop/SKILL.md`, resolution using `skills/egm-resolve/SKILL.md` and guíto `docs/codex.md`. Se eligió to ronda configured for the port existing; no se ejecutó the pipeline complete of cinco etapas of to especificación new.
- Direct dispatch of `codebase_details`, `design_critic`, `zoom_out`, all with `fork_turns: "none"`, without pass the transcript of the padre. Se suministraron persona official, target, estándares and list explícita of sources. the tres confirmaron sus lecturas and devolvieron informe final: **completed**; none se cuenta as review empty or no run.
- Estándar common: `criterios.md`; Zoom Out also leyó the estándar official `resources/document_standards/zoom-out-standard.md`. the lecturas and límites of each uno are en `revisores.md`.
- the aislamiento se refiere to the historial of turnos of the padre. no se realizó to test that demostrara exclusión of instructions of the anfitrión or memory configured. to the reviewers se les indicó no consultarlas and confirmaron no consultar memory/chats. the filesystem sigue shared.
- the Elefante verificó recorridos, descartó the cierre normal as disparador of the interbloqueo and ejecutó comprobaciones separadas of sources and Dart. no modificó code of application ni documents anteriores.

## check of sources parcheadas

**PASS:** se creó to copies independent from the checkout upstream local fijado en `0c790bd0151fb9f574867e025ecf57e6eedc58e2`, en `out/egm-2026-11-30/repro-06fd0cc4/`. Se ejecutó `git apply --check` and `git apply` secuencial for the **14 parches**. the **111 inputs SHA-256 normalizadas to LF** of `android/source-manifest.json` coincidieron with the copies reconstruida and with the árbol local `out/src/obs-studio`.

evidence íntegra: `reproducibilidad.json`. Esto verifies playback of the files declarados, no build of dependencies, APK limpio ni identidad of all the binarios local. no se ejecutó the clon remote complete of `verify-patch-manifest.py`: se comprobó the same contrato of application and hashes usando the source local fijada, conservando intacto the árbol of trabajo current.

## analysis static of Flutter

**PASS:** `flutter analyze --no-pub`, run en `flutter_ui`, terminó with code 0: `No issues found! (ran in 9.0s)`. evidence: `flutter-analyze.log`. Se utilizaron the dependencies local existing; no demuestra resolution limpia of packages, corrección of JNI/C++, funcionamiento visual ni ausencia of carreras.

## build, device and network

no se compiló to APK, no se instaló ni lanzó the app, no se interactuó with to device and no se inició none transmission. the informes historical conservan su date and scope; no se reutilizan as validation of the HEAD current. HTTP/WebView, plugins, codecs and captures no recibieron cobertura exhaustiva.

## findings priorizados and propuestas of the Elefante

### EGM-01 — Blocker — change video can interbloquear the engine with Preview Estudio active

- **reviewers / IDs:** `codebase_details-1`, `design_critic-1` (duplicado consolidado).
- **Ubicación:** `android/app/src/main/cpp/obs-flutter-engine.cpp:198–204,2006,2042–2058,2118–2122`; `flutter_ui/lib/main.dart:250–259,591–612,2847–2853`; `out/src/obs-studio/libobs/obs.c:739–750,1534–1546`.
- **Discrepancia and motivo:** the saved mantiene `g_fe_mutex` and llama `obs_reset_video`, that waits with `pthread_join` to the thread of video. the callback of Preview intenta tomar that same mutex. engine and video can esperarse mutuamente. open settings suspende docks, but conserva the preview.
- **Disparador / impacto:** enable Estudio, open settings and save other resolution/FPS without outputs main activas. if coincide with the callback, se bloquean render and next operaciones of the engine. no se observó en device.
- **AI Suggestion:** **PROPOSE FIX**. the cadena of waits se encuentra en the sources current and was detectada by dos reviewers.
- **Proposed Edit — code:** `obs-flutter-engine.cpp`: publicar state/referencia of Preview with duration asegurada for that render no tome `g_fe_mutex`; separar preparación of the change and waits/restart of video, without retener the mutex during the drenaje. Conservar serialización of solicitudes and check the result of `obs_reset_video`. Desadjuntar/recrear displays as parte of the protocolo when corresponda.
- **Proposed Edit — target:** add to `contexto.md`, after of the afirmaciones: «Pendiente EGM-01: the restart of video of Flutter toún mantiene to mutex that can necesitar the callback of Preview; the ausencia of bloqueos no is acreditada for that recorrido».
- **validation of cierre:** test of intercalado controlado between callback and reconfiguración; en device, alternar resolution/FPS repetidamente with Estudio active, check respuesta, render and recuperación of superficies. verify also rechazo/diferimiento correct during outputs activas.

### EGM-02 — Blocker — the cierre no drena the recursos ISO that ya retiró to worker

- **reviewer / ID:** `design_critic-2`.
- **Ubicación:** `android/app/src/main/cpp/android-iso-replay.cpp:550–563,769–790`; `out/src/obs-studio/frontend/utility/android-tools.cpp:5909–5916,7910–7926`; preservado en parches `0002:13–22` and `0012:462–477`.
- **Discrepancia and motivo:** stop moves pistas/encoder to variables local and libera `g_iso_mutex` before of drenarlos. Shutdown encuentra globals vacíos and no waits to the worker. `g_iso_stopping` only informa estadísticas; the bool `androidFrontendClosing` before/after no asegura duration of libobs.
- **Disparador / impacto:** stop ISO and close OBS during the finalización. the cierre can llegar to `obs_shutdown` while other thread sigue usando outputs, views or encoders; risk of accesos inválidos and files incompletos. Carrera static, without crash observado.
- **AI Suggestion:** **PROPOSE FIX**. the cierre declarado en `docs/AUDITORIA-EGM-2026-11-26.md:138` no acredita this barrera.
- **Proposed Edit — code:** introducir seguimiento and drenaje of trabajos ISO en curso, including recursos retirados of globals, and reject nuevos trabajos to the comenzar cierre. wait before of destruir libobs without mantener mutexes necessary by the worker. Preservar the change Qt en the serie of parches and update manifiesto if se modifies the derivado.
- **Proposed Edit — documentation:** anotar the reapertura of the cierre P1-3 historical with referencia to this informe; no delete the result previous ni presentarlo as failure observado en that date. add to target: «Pendiente EGM-02: the cierre must wait also trabajos ISO that ya trasladaron recursos to variables local».
- **validation of cierre:** forzar to pauses of the worker after of the swap and check that shutdown waits su output; probar stop/close with 1 and 4 pistas, verify finalización of files and ausencia of accesos after destrucción.

### EGM-03 — Major — change Qt → Flutter can interrumpir outputs and exportaciones

- **reviewer / ID:** `design_critic-3`.
- **Ubicación:** `QtObsActivity.java:1239–1258,672–710`, `ObsHost.java:123–130`, `ModeSwitchActivity.java:39–53`, under `android/app/src/main/java/org/obsandroid/port/`; botones en `patches/obs-studio/0014-android-flutter-mode-button.patch:16–22,39–45`.
- **Discrepancia and motivo:** the botón of mode is available during actividad of production; the process separado mata the PID previous after 120 ms, without receive acuse of finalización of outputs ni exportaciones. `Activity.finish()` no aporta that garantíto.
- **Disparador / impacto:** change during streaming, recording, detención slow or exportación SAF. can cut streaming or finish prematuramente files; dañor condicionado to the formato, almacenamiento and momento. no se demuestra that todo change pierda data.
- **AI Suggestion:** **PROPOSE FIX**.
- **Proposed Edit — code:** impedir the change while haya outputs/finalizaciones/exportaciones activas, or coordinar su detención and wait confirmación internal before of enable the restart. no use to retraso fijo as check of cierre. Mantener intacta the selection of mode if the change no se can completar.
- **Proposed Edit — target:** documentar that alternar modes restarts the process and requires to state of reposo confirmed; vincular EGM-03 while no exista the protocolo.
- **validation of cierre:** intentar change en streaming and en recording/exportación slow; check that se blocks with state claro or that waits the finalización. verify files exportados and reapertura of the mode elegido.

### EGM-04 — Major — the visibilidad and other changes can perderse to the volver to Qt

- **reviewer / ID:** `zoom_out-1`.
- **Ubicación:** `obs-flutter-engine.cpp:514–552,1665–1678,1683–1718,1962–1964,2163–2257`; recorrido UI en `flutter_ui/lib/main.dart:1965–1974` and `FlutterStudioActivity.java:622–644`.
- **Discrepancia and motivo:** visibilidad marca dirty, but the saved of cierre reutiliza `sources[]` of the file existing without actualizarlo. the saved complete/merged exists and lo uses CRUD, but no this recorrido. volume/mute no marcan dirty; audio advanced no global tampoco queda serializado by the path parcial.
- **Disparador / impacto:** collection existing → hide source → volver to Qt without to CRUD later. Se carga the visibilidad previous. to saved complete later can hide the defecto to the persistirlo incidentalmente.
- **AI Suggestion:** **PROPOSE FIX**.
- **Proposed Edit — code:** unificar the saved en the mecanismo merged existing, using helper internal compatible with mutex ya adquirido and wrapper public. Preservar filters of plugins no cargados and marcar/save also mutaciones of audio. Evitar llamar to the wrapper that volveríto to block `g_fe_mutex` from the cierre.
- **Proposed Edit — target:** log that the persistencia complete of mutaciones without CRUD later is pendiente of EGM-04.
- **validation of cierre:** hide source and change mute/volume/audio advanced, change mode and recargar without operaciones intermedias; compare JSON and state efectivo. Incluir filters Qt no available en Flutter for verify preservación.

### EGM-05 — Major — change collection mantiene the audio of the collection previous

- **reviewer / ID:** `zoom_out-2`.
- **Ubicación:** `obs-flutter-engine.cpp:608–627,2180–2189,2420–2462,2487–2502`.
- **Discrepancia and motivo:** reset conserva channels 1–6 and the loader omite cargar the channel of the new collection if encuentra uno existing.
- **Disparador / impacto:** to and B have distinct device/mute/filters globales; cargar to and change to B deja the audio of to. can quedar active to microphone no previsto by B; to saved later can sobrescribir the audio of B en disco. no se hizo streaming.
- **AI Suggestion:** **PROPOSE FIX**.
- **Proposed Edit — code:** apply property by collection to the channels globales: liberar the anteriores and restore the of the collection entrante, including channels ausentes. Reutilizar APIs/cargador existing and the contrato Qt en `OBSBasic_SceneCollections.cpp:1007–1019,1559–1580`; coordinar productores Android when cambie device.
- **Proposed Edit — target:** advertir of the scope pendiente of the aislamiento of audio between collections, with EGM-05.
- **validation of cierre:** to/B with devices and mute opuestos, luego to collection without microphone; check the channels efectivos, volver to open and asegurar that save B no incorpora configuration of to.

### EGM-06 — Major — Flutter regenera the service and deletes options of autenticación

- **reviewer / ID:** `zoom_out-3`.
- **Ubicación:** `obs-flutter-engine.cpp:434–449,499–511,1653–1658,1979`; cierre Java `FlutterStudioActivity.java:644`.
- **Discrepancia and motivo:** the lector only saves server/key/name; the escritor reemplaza the objeto by `type=rtmp_custom`, `use_auth=false` and to subconjunto of settings. Se runs incluso to the change tema or volver to Qt without edit streaming.
- **Disparador / impacto:** use profile Qt with autenticación u options adicionales, enter to Flutter and regresar. Se pierde configuration shared; for only server/key without autenticación no se acredita failure of connection.
- **AI Suggestion:** **PROPOSE FIX**.
- **Proposed Edit — code:** conservar objeto and tipo originales, update únicamente fields editados and no reescribir the service to the close without changes. Respetar contrato of data of `OBSBasic_Service.cpp:24–40,65–75`, without dependency of Flutter on Qt.
- **Proposed Edit — target:** declarar pendiente the preservación of the service complete en EGM-06; no describir the write current as compatibilidad complete.
- **validation of cierre:** profile of test with credentials sintéticas and fields adicionales; alternar modes and change tema, check preservación byte to byte or semántica. Probar edición explícita of server/key without perder the demás fields.

### EGM-07 — Major — the requisitos of reconstrucción omiten the SDK Flutter

- **reviewer / ID:** `codebase_details-2`.
- **Ubicación:** `README.md:30–42`, `docs/DEPENDENCIAS.md:5–17,47–56`, `scripts/build-apk.ps1:112–143`, `android/app/build.gradle.kts:83`, `android/settings.gradle.kts:9`, `flutter_ui/pubspec.yaml:21–22`.
- **Discrepancia and motivo:** APK depende of the AAR Flutter, but the requisitos enumerados omiten su SDK. without AAR previous the script falla if no encuentra Flutter. the review of the SDK no is fijada/verified; restricción Dart no equivale to pin of Flutter.
- **Impacto / límite:** the receta documental no basta from limpio; to artefacto local can ocultarlo. the reconstrucción of sources OBS yes passed, but no se ejecutó to build limpio of the APK.
- **AI Suggestion:** **PROPOSE FIX**.
- **Proposed Edit — code/documentation:** fijar and verify to review compatible of Flutter, documentar su resolution/preparación e incluirla en the preflight. Marcar the AAR as generado. update README and dependencies, without inferir that Flutter is ausente of `build-apk.ps1`, where yes se construye.
- **Proposed Edit — target:** add Flutter to the dependencies that must verificarse and delimitar the check current to sources OBS/analysis Dart.
- **validation of cierre:** reconstrucción en directories aislados without AAR previous with SDK fijado; error temprano and comprensible if falta/incompatibilidad. no delete the AAR ni caches current of the user for realizarla.

### EGM-08 — Major — the arquitectura current documentada omite the frontend predeterminado

- **reviewer / ID:** `codebase_details-3`; observación coincidente of `zoom_out`.
- **Ubicación:** `README.md:7,47`, `docs/ARQUITECTURA.md:3–8,30`, `docs/PLATAFORMAS-MOVILES.md:3,23`; `LauncherActivity.java:20–25`, `FlutterStudioActivity.java:85–130`, `obs-flutter-engine.cpp:1884–1953`, `ModeSwitchActivity.java:39–53`.
- **Discrepancia and motivo:** documentation current presenta Qt as propietario main, while the arranque predeterminado is Flutter directo on libobs with selection of plugins. the alternancia mata/restarts process; no is the reapertura en caliente descrita without límites.
- **Impacto / límite:** inducción to error on disponibilidad, propietarios and ciclo of vida. no equivale to afirmar that all the functions of README fallan.
- **AI Suggestion:** **PROPOSE FIX**.
- **Proposed Edit — documentation:** describir `LauncherActivity → FlutterStudioActivity o QtObsActivity`, propietario and plugins by mode, persistencia shared and restart of process to the alternar. Delimitar the garantíto of cierre/reapertura to paths verificadas and enlazar the risks abiertos of this ronda. Conservar fases and audit anteriores as historical.
- **Proposed Edit — target:** expand the mapa of propietarios by frontend and dejar explícito that equivalencia funcional and cierre safe between modes require validation separada.
- **validation of cierre:** contrastar the diagrams and each afirmación of disponibilidad with launcher, loaders, callbacks and controles reales; documentar by separado cualquier test later.

## Candidatos descartados and cierres anteriores

- **Doble `.json`: descartado.** the Qt fijado saves filename with extensión (`frontend/models/SceneCollection.cpp:28–31`, `OBSBasic_SceneCollections.cpp:780–781`).
- **Flutter never built by the script: descartado.** yes exists build condicional of AAR; the problem is the requisito/pin/documentation.
- **Cierre normal as disparador demostrado of EGM-01: descartado.** Java desadjunta the preview before of the stop; the recorrido confirmed is save settings of video with Estudio adjunto.
- **`obs_scene_release` implica destrucción inmediata: descartado.** the canvas conserva referencia of scene.
- **Release of recording implica liberación before of parar: no demostrado.** the destructor of output waits finalización e thread of captures.
- **`flutterStopEngine` without `obs_shutdown` test failure of reapertura of the producto: no elevado.** no se estableció to disparador inequívoco dentro of the same process; the change normal restarts the process.
- **Dos interfaces implican dos compositores: no demostrado.** Se reutiliza libobs; no se propone other engine ni to gran refactor without necesidad medida.
- the Elefante observó `reset_codec` en errors of configure/start/formato (`android-encoders.cpp:498–534`), `ConcurrentHashMap` and `volatile surfaceZeroCopy` en BrowserSourceManager, and limpieza of instancias en `android-browser.cpp:675–700`. Esto respalda the presencia of those remediaciones anteriores; no certifica exhaustivamente all sus paths ni all the cierres of v2. the cierre ISO/worker se reabre específicamente as EGM-02.

## Orden of remediación aceptado

1. EGM-01 and EGM-02: resolver bloqueos/vida of recursos and check intercalados controlados before of afirmar cierre safe.
2. EGM-03: proteger alternancia of interface during production/finalización.
3. EGM-04, EGM-05 and EGM-06: preservar configuration and collections with tests on data sintéticos and recorridos of ida/vuelta.
4. EGM-07 and EGM-08: completar contrato of build and documentation of the state final, usando results of verification reales.

**resolution:** the ocho propuestas se aceptaron using «applies the CORRECCIONES» and se implementaron en code and documentation. the evidence and the límites are en `remediacion.md`. Se conserva the contenido of the findings as diagnóstico of the ronda initial; no describe the state later to the correcciones. the next ronda se ejecutó by petición of the user and su result is en `ronda-2/goldfish_review_report.md`.
