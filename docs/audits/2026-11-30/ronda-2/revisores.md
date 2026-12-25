# reviewers Goldfish — ronda 2

the tres reviewers se lanzaron with `fork_turns: "none"` and finalizaron sus tasks. Se les entregaron persona official, target complete, estándares and GoldfishContext explícito. Confirmaron lectura complete, only lectura of sources, ausencia of consultas to chats/memory and ausencia of build or tests propias. the ensayos ejecutados by the Elefante se distinguen en the informe consolidado.

## codebase_details — completed

**Lecturas confirmadas:** `agents/codebase_details.md`, target `remediacion.md` complete (68 lines), `criterios.md`, `ronda-2/configuracion.md` and GoldfishContext.

### codebase_details-2-1 — Nit

the evidence original citada for the barrera no contains su result. `remediacion.md:48` remite to `session-gate.log:1`, that contains únicamente the push ADB; the result real lo saves `Invoke-Recorded` en other file from `test-session-gate-device.ps1`. the cita original no allows check PASS/60.000 intentos, without demostrar failure of the code. Propone conservar/enlazar the result efectivo and distinguir execution original of replay. no ejecutó the test. the Elefante comunicó to replay with 2.490 aceptados/57.510 rechazados and file `ronda-2/session-gate-result.log`; the reviewer no trató that message as test independent of the code.

no encontró Blocker/Major confirmed en the paths that inspeccionó. Respaldó estáticamente the publicación of Preview and reset fuera of the mutex (`obs-flutter-engine.cpp:186–240,2119–2198`), barrera ISO, reservas/ack of alternancia, helper merged, change of audio between collections, preservación of the service, pin/fingerprint and documentation Qt/Flutter. no examinó the contrato `groups` that encontró the other reviewer.

Inspeccionó persistencia C++/service/RTMP, preflight and fingerprint, fixture C++/Java, Gradle/CMake, scripts/evidence; paths JNI, Qt/Flutter/host/switch and workers. no ejecutó tests, parches, device, GUI, network, SAF or several encoders, ni certificó ausencia universal of carreras. the límites expresos no se elevaron to failures by yes solos.

## zoom_out — completed

**Lecturas confirmadas:** `agents/zoom_out.md`, target complete (1–68), `zoom-out-standard.md`, `criterios.md`, configuration and GoldfishContext.

### zoom_out-2-1 — Blocker

the saved integrated can consolidar to collection Qt without grupos. Qt excludes grupos of `sources` and the saves en `groups` (`OBSBasic_SceneCollections.cpp:835–854,871–884`); to the cargar concatena arrays (`1269–1274,1348`). Flutter only carga `sources` (`obs-flutter-engine.cpp:731–749`); no encontró manejo alternativo of `groups` en that file ni en studio-ops. Libobs omite `group_item_backup` and descarta items cuyo grupo no exists (`obs-scene.c:1133–1148`; generación of backups `1339,1362–1374`). the saver merged reemplaza `sources` from the scene incomplete (`obs-flutter-engine.cpp:603–635`) and the saved of cierre now lo alcanza after volume/mute (`1792–1808,2075–2076`).

Disparador: collection with grupo saved en Qt → open en Flutter → change volume/mute → close/change mode. can eliminarse of disco the referencia that incorpora the grupo to Programa, although `root.groups` conserve su objeto. is pérdida condicional of composición persistida, no to P0 universal ni to incidente observado by the reviewer.

Propone reutilizar the contrato Qt: cargar `sources + groups` and save grupos separados of `sources`, without UUID duplicados ni grupos antiguos conservados indebidamente. Mantener the helper unique; no create to engine/abstracción general nuevos. Fixture current without grupos (`egm-regression.cpp:60–69`) no cubre that property.

Refutó divergencia `.json`, necesidad of reemplazar the barrera and supuesto of saved duplicado/recursivo: those mecanismos yes corresponden to the code. Inspeccionó alternancia Java/JNI/Qt, parches, persistencia of service, SDK/fingerprint, docs and evidence. no ejecutó GUI/network, drivers, ISO real, SAF ni parches. result: 1 Blocker, 0 Major, 0 Nit.

## design_critic — completed

**Lecturas confirmadas:** `agents/design_critic.md`, target complete, `criterios.md`, configuration/GoldfishContext. Mode REVIEW; only lectura.

### design_critic-2-1 — Major

the callback of error RTMP modifies `g_stream_error` without sincronización (`obs-flutter-engine.cpp:1213–1220`; record `1300`, lectura `1505`, polling JNI `2103–2106`). RTMP emite stop from connect/send (`rtmp-stream.c:1499–1550,721–737`); `obs-output.c:2564–2575` and `callback/signal.c:290–305` llaman directamente to the callback en that thread. this writes the `std::string` without share the mutex that protege the lector of the frontend. to consulta that ya leyó `g_stream_stopping=false` en `1434` can copy `c_str()` while the cadena se reasigna; the atomic later no protege that lectura.

Disparador: error of connection/desconexión with message while Flutter consulta state (`main.dart:245–247`). Impacto: carrera of data C++, text inconsistente or memory invalid; no observó crash. Propone mutex dedicado for all the lecturas/escrituras, or evento pendiente safe to the controlador. no tomar simplemente `g_fe_mutex` en the callback: stop/release can wait callbacks/threads while lo retienen. Fixture of output local without network no ejercita that path. without test of network ni sanitizador.

no reabre deadlock original of Preview ni recursos ISO retirados: confirmó referencia fuerte, reset without mutex controlador and scope during liberación/notificación. the timeouts of stop no prueban UAF: `obs_output_release` waits stopping_event/thread. Qt checks/saves en GUI, contabiliza seis workers before of lanzarlos and rejects callbacks remote to the close; switch exige ack/ESRCH. no eleva límites GUI/SAF/ISO/driver by yes solos.

Inspeccionó gate, ISO/replay, engine/session, Java of ambos modes/host/switch/WebRemote, Qt/parche 0015, libobs output/video/signals, RTMP and fixture/evidence. no cubrió exhaustivamente persistencia, autenticación, reproducibilidad ni all the plugins/productores. result: 1 Major, 0 Blocker, 0 Nit.
