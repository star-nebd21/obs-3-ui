# Informes of reviewers — ronda 1

the next records conservan the findings and severidades devueltos by the reviewers. the consolidación and the decisiones of the Elefante are en `goldfish_review_report.md`. each subagente se lanzó with `fork_turns: "none"`, without transmit the conversación of the padre; se le indicó no consultar memory ni chats and no modify files ni build.

## codebase_details — completed

Confirmó lectura complete of `agents/codebase_details.md`, `contexto.md` (1–60) and `criterios.md`.

### codebase_details-1 — Blocker

change of video can block engine and render with preview Estudio active. `obs-flutter-engine.cpp:2006,2058` retiene `g_fe_mutex` during `obs_reset_video`; `libobs/obs.c:1546,750` waits the thread of video; that thread runs the callback `obs-flutter-engine.cpp:203` that waits `g_fe_mutex` en `:2120`. Recorrido real: mode Estudio → settings → change resolution/FPS → save without streaming/recording. the settings suspenden docks, no preview (`main.dart:250,591,2852`). Propone snapshot of render with duration asegurada and reconfigurar fuera of the mutex. no played en device.

### codebase_details-2 — Major

Receta of reconstrucción omite Flutter required. `README.md:30–42`, `docs/DEPENDENCIAS.md:5–17,47–56` enumeran requisitos without Flutter; `build-apk.ps1:112–143` needs su SDK if falta the AAR, declarado en `build.gradle.kts:83` and `settings.gradle.kts:9`. `pubspec.yaml:21–22` restringe Dart but no fija Flutter. Propone documentar and verify to review concreta of the SDK and tratar the AAR as generado. no ejecutó build limpio.

### codebase_details-3 — Major

Arquitectura marcada current describe exclusivamente Qt, while `LauncherActivity.java:20–25` selects Flutter by default. Referencias: `README.md:7,47`, `ARQUITECTURA.md:3–8,30`, `AndroidManifest.xml:36–44`, `FlutterStudioActivity.java:85–130`, `obs-flutter-engine.cpp:1884–1953`, `ModeSwitchActivity.java:39–53`. Flutter arranca libobs directamente with plugins seleccionados; alternar interfaces restarts the process. Propone documentar propietarios by mode, disponibilidad and mecanismo real. the audit historical no acredita alineación later to Flutter. no implica failure of all the functions enumeradas.

### Candidatos refutados and scope

- the cierre normal no is the disparador demostrado of the deadlock: Java desadjunta preview before of stop the engine. the path valid is change settings of video.
- 111/111 hashes LF of the manifiesto coinciden with the árbol derivado; paths of the parches and manifiesto also coinciden. no aplicó the serie from cero.
- `EngineRuntime` no acredita serialización of Flutter: Flutter has executors propios.
- Inspeccionó documentation, scripts of preparación/build/verification, locks, Gradle/manifest/pubspec, Java of launcher/change of mode/Flutter/host, C++ Flutter/JNI and recorridos Dart. Contrastó locks with `libobs/obs-display.c`, `obs-video.c`, `obs.c` derivados.
- no cubrió exhaustivamente captures, HTTP/WebView, codecs, ISO/replay, all the widgets ni device/network.

## zoom_out — completed

Confirmó lectura complete of `agents/zoom_out.md`, `contexto.md` (1–60), `criterios.md` and `resources/document_standards/zoom-out-standard.md`.

### zoom_out-1 — Major

Dos paths of saved Flutter pierden changes of scene. `set_source_visible` (`obs-flutter-engine.cpp:1665–1678`) changes visibilidad and marca dirty; to the close (`:1962–1964`) se llama `save_scene_collection_non_destructive` (`:514–552`), that only generates `sources[]` if no had file. Recorrido: collection existing → hide source (`main.dart:1965–1974`) → volver to Qt (`FlutterStudioActivity.java:622–644`). no se serializa the change. to operación CRUD later can salvarlo incidentalmente using `obs_flutter_save_collection_merged` (`:2163–2257`). Propone reutilizar that saved, with variante internal that no vuelva to adquirir the mutex and preservando filters no cargados. audio advanced no global shares the risk; volume/mute no marcan dirty. no observó execution.

### zoom_out-2 — Major

change collection conserva audio global previous. `reset_non_global_scenes_locked` (`:2420–2462`) conserva channels 1–6; `load_scene_collection_from_disk` (`:608–627`) omite reemplazarlos if ya exist. Recorrido to → B with devices/mutes different (`:2487–2502`). B uses audio of to; to saved complete later (`:2180–2189`) contamina B en disco. Propone liberar/restore channels by collection, reutilizando `obs_set_output_source` and the contrato Qt (`OBSBasic_SceneCollections.cpp:1559–1580,1007–1019`). Contaminación persistent requires saved later; no se ejecutó streaming.

### zoom_out-3 — Major

change of Flutter to Qt destruye settings of the service shared. Lectura `:434–449` imports server/key/name; write `:499–511` creates `service.json` new with `type=rtmp_custom`, `use_auth=false`; cierre `:1979` the llama incondicionalmente from Java `:644`. also change tema (`:1653–1658`) lo dispara. Pierde credentials and options adicionales of to profile Qt although no se edite streaming. Propone preservar objeto/tipo and update only fields modificados; reutilizar contrato of `OBSBasic_Service.cpp:24–40,65–75`. Impacto condicionado to settings adicionales; no demuestra failure for only server/key.

### Candidatos refutados and scope

- Doble extensión `.json`: refutado; the Qt fijado devuelve `filename()` with extensión (`models/SceneCollection.cpp:28–31`) and lo saves en `OBSBasic_SceneCollections.cpp:780–781`.
- Flutter ausente of the build: refutado; `build-apk.ps1:112–147` reconstruye AAR. Esto no certifica SDK fijado ni build limpio.
- 111/111 hashes LF of the manifiesto coinciden; no aplicó parches en other árbol.
- Dos compositores by have dos interfaces: no demostrado. the divergencias concretas no justifican to engine new ni gran refactor.
- Observó in addition deriva documental Qt/Flutter, coincidente with codebase_details-3.
- Inspeccionó docs, locks/manifiesto, preparación/build/Gradle, Dart/Java/C++ Flutter and Qt, `OBSApp.cpp`, `android-tools.cpp`, modelo of collections and widgets Qt of service/collections.
- no cubrió build, device/network, playback separada of parches, audit complete workers/JNI, security remote, captures ni plugins.

## design_critic — completed

Confirmó lectura complete of `agents/design_critic.md`, `contexto.md` (1–60) and `criterios.md`.

### design_critic-1 — Blocker

Interbloqueo to the apply video with Preview Studio active. Coincide independientemente with codebase_details-1: `obs-flutter-engine.cpp:2006,2042–2058,198–204,2118–2122` and `libobs/obs.c:739–750,1534–1546`. the callback se invoca from render en `obs-display.c:280–286`. the engine retiene mutex and waits to the thread that needs that mutex. Propone snapshot stable and reconfiguración/drenaje without retener mutex of the controlador. no observado en device.

### design_critic-2 — Blocker

the cierre no waits pistas ISO retiradas by the worker. `android-iso-replay.cpp:769–790` moves pistas and encoder to local and drena without mutex; shutdown `:550–563` only drena globals and no waits those trabajos. the worker Qt `android-tools.cpp:7910–7926` revisa `androidFrontendClosing` before/after, without proteger the duration; cierre `:5909–5916` llama preparación and continues toward shutdown. risk of acceso to libobs destruido and file incomplete to the stop ISO and close inmediatamente. `AUDITORIA-EGM-2026-11-26.md:138` declara that cierre resuelto. the worker is preservado en patch0012:462–477 and preparación before of obs_shutdown en patch0002:13–22. Propone log trabajos en curso, impedir nuevos to the close and wait su finalización before of destruir libobs. no afirma crash observado.

### design_critic-3 — Major

Qt → Flutter termina process without wait outputs/exportaciones. `QtObsActivity.java:1239–1258`, `ObsHost.java:123–130`, `ModeSwitchActivity.java:39–53`: botón without condición solicita change; the process separado mata PID previous after 120 ms without acuse of cierre of outputs ni exportaciones. SAF se exports en `QtObsActivity.java:672–710`. risk of interrumpir streaming or recording/exportación en curso. Botones preservados en patch0014:16–22,39–45 and `android-tools.cpp:4418–4424,11359–11365`. Propone block change while there is operaciones or cierre coordinado with confirmación internal of finalización. Dañor concreto depende of formato/almacenamiento/momento; no todo change pierde files.

### Candidatos refutados and scope

- Liberar referencia initial of scene no demuestra destrucción: canvas PROGRAM includes SCENE_REF (`obs.h:2642–2646`, `obs-canvas.c:329–332`).
- Liberar output after of stop no test liberación prematura: destructor waits stopping_event e thread of captures (`obs-output.c:292–304`).
- no encontró llamador inequívoco of `EngineRuntime.releaseIfIdle` that provoque cierre during Flutter/Qt.
- `flutterStopEngine` no llama `obs_shutdown`, but no completó to disparador inequívoco of producto for error of reapertura en same process; no se elevó.
- Inspeccionó gate/JNI/session/Flutter, captures/service, ISO/replay, Java Qt/host/change of mode, parte WebRemote, manifest, audit historical, parches and protocolos libobs correspondientes.
- no cubrió completamente BrowserSourceManager, PluginInstaller, codecs, confianza of files ni reconstrucción integral of the generado; other cierres historical no quedan aprobados by this review.
