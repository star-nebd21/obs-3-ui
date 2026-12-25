# Goldfish Annotated Review Report — ronda 2

**Status: resolved.** the tres correcciones aprobadas se aplicaron and validaron; the review original continues no limpia and falta other ronda EGM for evaluar convergencia.

**date:** 30 of noviembre of 2026, America/Asuncion.\
**Target:** `docs/audits/2026-11-30/remediacion.md`, full file, lines 1–68; copies exacta en `target-revisado.md`.\
**base Git:** `711c1456a24b8e2149ba59f6a4258bc9d97ebf22` more the correcciones local aceptadas.\
**state of the review:** completada and **no limpia** (1 Blocker, 1 Major, 1 Nit); sigue **without convergencia EGM**. the code no se modificó during the execution of the review. En the actualización later of the 30 of noviembre, the user aprobó the tres correcciones; ya are implementadas and the regresión of device passed. makes falta other review EGM for evaluar if the checkpoint converge.

## result of the audit EGM

Tres reviewers nuevos completaron: **3 findings unique: 1 Blocker, 1 Major and 1 Nit**. no hubo reviewers fallidos, reintentos ni findings duplicados. Se conservan the severidades devueltas; the tres se clasifican **PROPOSE FIX**. no there is CONTEST, ESCALATE or DECLINE.

EGM-04 se **reabre for collections with grupos**: the helper unificado funciona, but carga and saves to contrato of collection incomplete. the carrera RTMP is to defecto adicional encontrado now; the callback ya was without sincronización en the HEAD previous, by lo that no se atribuye to the remediación. the findings of deadlock of Preview and drenaje ISO of ronda 1 no se reabren with the evidence inspeccionada.

the ronda 1 teníto problems pendientes to the finish su review and this ronda has Blocker/Major pendientes: **cero rondas consecutivas limpias**. the PASS of the fixtures no sustituyen the result of the review ni cubren all the casos of producto.

## method

Se reutilizó the package official EGM `46933754e63c0424daa9c270d7e0734245d79560` and the configuration of `configuracion.md`. Direct dispatch of `codebase_details`, `design_critic`, `zoom_out` with `fork_turns: "none"`. the tres confirmaron lectura complete of persona, target, estándares and GoldfishContext; sus informes, límites and findings are en `revisores.md`. no se passed the historial of the padre ni se consultó memory for completar the contexto of the document. the exclusión of instructions of the anfitrión no se da by demostrada.

the Elefante contrastó sources, ejecutó the comprobaciones next and conservó fingerprints of **155 files** en `fuentes-inicio.json`; no cambiaron during the review. the informes historical siguen available. the ensayo of grupos se creó fuera of the code of the application and no modifies collections of the user.

## playback of sources

**PASS repetido:** apply secuencialmente the 15 parches with `git apply --check`/`git apply` en other copies local of the OBS fijado. Coincidieron **111/111 hashes LF**, tanto en that copies as en the árbol derivado current. evidence: `reproducibilidad.json`. no se reconstruyeron all the dependencies ni se repitió to build complete of the APK, because the sources permanecieron iguales.

## Regresión repetida en Samsung

**PASS repetido:** `test-egm-device.ps1` by ADB USB, en application aislada `org.obsandroid.port.egmtest`, Samsung SM-S931B API 37 (serial omitted). Run ID **`b043f1a61e8a4452b65bd8f46c2e1022`**, evidence `device-regression.json` and `regresion-repetida.log`.

Se compararon the libraries **JNI, libobs and Qt** between APK of diagnóstico and APK entregado: are idénticas (`binarios-comparados.json`). the test vuelve to check Preview/reset, persistencia of the fixture simple, audio between collections, fields of service, barreras ISO, output local and reserva Java of exportación. no logs camera/microphone ni starts output of network. no includes grupos Qt ni failures RTMP; by ello no contradice the findings of this ronda.

**PASS repetido of barrera:** `test-session-gate-device.ps1`, **2.490 aceptados + 57.510 rechazados = 60.000 intentos**. the evidence efectiva of `Invoke-Recorded` is en `session-gate-result.log`; `session-gate.log` conserva only the output capturada of the wrapper.

## analysis Dart and verification of changes

**PASS:** `flutter analyze --no-pub`, run from the raíz of the port, terminó without problems en 34,3 s (`flutter-analyze.log`). Esto is analysis static, no test visual or of network. `git diff --check` passed with the configuration normal of the repositorio.

## Ensayo adicional of the contrato of grupos

Se compiló to small ejecutable ARM64 against **the libobs current** and se ejecutó en the Samsung, with data sintéticos and tres processes independent: create collection, cargar as Flutter, cargar as control Qt. source reproducible: `group-contract.c`; log íntegro: `group-contract.log`.

```text
GROUP_FIXTURE_CREATED group_reference=present groups_array=1
GROUP_CONTRACT_REPRO group_found=0 resaved_program_items=0 groups_array=1
GROUP_CONTRACT_CONTROL group_found=1 resaved_program_items=2 groups_array=1
```

the carga `sources` deja the scene without grupo and su serialización without items; the carga `sources + groups` conserva the referencia (includes the item of grupo and su backup en the serializado). no se observó to pérdida of collection of the user ni se ejecutó the interface complete: the ensayo confirms the contrato causal of libobs usado by the loaders current. no inicializa charts, captures ni network.

to first ensayo that hacíto dos ciclos en the same process emitió notices of destrucción to the close the harness; se descartó as test and se conserva en `group-contract-attempt1.log`. the result utilizado is the ensayo of tres processes, that toísla carga/saved and no pretende validate shutdown.

## findings priorizados and sugerencias

### EGM-R2-01 — zoom_out-2-1 — Blocker — Se can save to collection without sus grupos Qt

- **Ámbito:** target revisado `remediacion.md:12,38` (EGM-04); `obs-flutter-engine.cpp:603–635,731–749,1792–1808,2075–2076`; `out/src/obs-studio/frontend/widgets/OBSBasic_SceneCollections.cpp:835–854,871–884,1269–1274`; `out/src/obs-studio/libobs/obs-scene.c:1133–1148`.
- **Discrepancia:** Qt saves grupos aparte and concatena ambos arrays to the cargar. Flutter only carga `sources`. Libobs descarta referencias to grupos inexistentes and omite `group_item_backup`; the helper merged vuelve to save that scene incomplete on `sources`.
- **Disparador:** collection Qt with to grupo → open en Flutter → change volume/mute → close or change mode. to operación CRUD that saves the helper also alcanza the same path.
- **Impacto:** desaparición of composición agrupada and possible pérdida persistida of the referencia to the grupo. that the objeto siga en `root.groups` no restaura by yes only su inclusión en Programa. the ensayo minimum confirmó the pérdida of referencia to the cargar/serializar without `groups`; no se hizo to test touch Qt/Flutter.
- **AI Suggestion:** **PROPOSE FIX**.
- **Justificación:** sources and control run concuerdan. the limitación of the loader precede to the remediación, but the new saved to the close amplíto the recorrido en the that can consolidarse the scene incomplete. Reabre the scope of preservación of EGM-04.
- **Proposed Edit — code:** en `load_scene_collection_from_disk`, combine `sources` and `groups` before of the dedup and `obs_load_sources`, respetando UUID e identidad. En `save_scene_collection_merged_locked`, save the grupos current en `groups`, excluded of `sources`, siguiendo the contrato Qt; update/delete inputs antiguas and evitar UUID duplicados. Mantener preservación of filters and the helper unique.
- **Proposed Edit — tests/documentation:** add fixture Qt with grupo, hijos, transformaciones, visibilidad and filter; probar carga Flutter → edición of audio → cierre → recarga using contrato Qt, in addition of eliminación/renombrado of the grupo. update EGM-04 without afirmar cobertura that the fixture simple no has.

### EGM-R2-02 — design_critic-2-1 — Major — Carrera to the publicar errors RTMP

- **Ámbito:** `obs-flutter-engine.cpp:1213–1220,1300,1434,1505,2103–2106`; `rtmp-stream.c:1499–1550,721–737`; `libobs/obs-output.c:2564–2575`; `libobs/callback/signal.c:290–305`.
- **Discrepancia:** stop se emite from connect/send and runs directamente `fe_stream_stop_cb`, that reasigna `g_stream_error` without sincronización. the polling reads/copíto `c_str()` with `g_fe_mutex`, that the callback no shares.
- **Disparador:** failure/desconexión RTMP with message while Flutter consulta state. have leído `g_stream_stopping=false` no impide that the write comience before of copy the text; the store later of the atomic no protege that consulta.
- **Impacto:** carrera of data C++ and possible lectura invalid or text inconsistente. Identificación static; no se reprodujo with network ni sanitizador and no se afirma crash observado.
- **AI Suggestion:** **PROPOSE FIX**.
- **Justificación:** the cadena of llamadas connects the callback of thread of network with the lector of the frontend. the callback ya era equal en HEAD, confirmed by `git show`; is to finding adicional, no to regresión atribuida to the changes of this session.
- **Proposed Edit — code:** encapsular **all** the lecturas, asignaciones and clear of `g_stream_error` with to mutex dedicado or entregar to evento safe to the controlador. copy the text under that mecanismo and soltarlo before of other llamadas libobs. no block `g_fe_mutex` from the callback, because stop/release can wait that thread while ya lo retienen.
- **Proposed Edit — tests/documentation:** ejercitar publicación of error from other thread during polling and stop/reintento; incluir the path of error with to receptor local when corresponda. Mantener separada that evidence of autenticación or transmission public.

### EGM-R2-03 — codebase_details-2-1 — Nit — Log original of barrera incomplete

- **Ámbito:** target revisado `remediacion.md:48`; `docs/audits/2026-11-30/session-gate.log:1`; `scripts/test-session-gate-device.ps1` e `Invoke-Recorded`.
- **Discrepancia:** the cita of evidence original contains only the push and no allows check PASS/60.000 intentos. the result real se logs en other file. no is failure funcional of the barrera.
- **AI Suggestion:** **PROPOSE FIX**.
- **Justificación:** the cita original is incomplete; the replay of ronda 2 yes conserva the result en `session-gate-result.log`, with 60.000 intentos comprobables.
- **Proposed Edit:** distinguir execution original of replay and enlazar the log efectivo; no sustituir retrospectivamente the números of to execution by the of other. the evidence new ya se guardó en the directory of this ronda.

## Confirmaciones and límites

the reviewers respaldaron the eliminación of the lock of the controlador en render, the reset fuera of that lock, the scope complete of stop ISO, the usage of saved unique without bloqueo recursivo, channels globales by collection, conservación of the service, SDK/fingerprint and documentation of ambos modes. that cobertura no invalida the reapertura específica of grupos.

no se consideran bugs nuevos by yes solos the límites expresos of SAF, ISO with several encoders, restauración ante failure of driver, GUI complete, network public, duration or several fabricantes. Tampoco se reabre UAF of stop only by to timeout: release waits stopping_event/thread en libobs. no se exige other engine ni to rediseñor general for resolver the findings.

## Remediación later to the review

after the review, the user indicó that se aplicaran the tres correcciones. the ronda sigue registrada as **no limpia** and no se declara convergencia without to review later.

- **EGM-R2-01 (Blocker): corregido.** the loader concatena `sources` and `groups` before of cargar and deduplica UUID/names, the saved reemplaza ambas lists by separado and excludes grupos of `sources`. also se filtran grupos of the lists of scenes conmutables and se retienen filters of plugin no cargados. the regresión creates grupos, changes name and transformaciones, verifies visibilidad/bloqueo of hijos, evita duplicados, deletes grupos without resurrección and valida the saved to the stop the engine. evidence: `device-regression-fixed.json`, run ID `6d016f67dfbf44c3a96b24e09ea4c794`.
- **EGM-R2-02 (Major): corregido.** all the lecturas, escrituras and borrados of `g_stream_error` use to mutex dedicado; the callback no adquiere `g_fe_mutex`. the test llama to the callback of parada of production with errors of longitudes distintas from to thread escritor, while consulta the state from JNI: 6.000 publicaciones and 500 lecturas, PASS. evidence en the same JSON. no se usó server RTMP real ni ThreadSanitizer.
- **EGM-R2-03 (Nit): corregido documentalmente.** Se enlazan by separado the logs efectivos of the execution original and of the replay, conservando sus conteos (3.564/56.436 and 2.490/57.510); no se intercambian data between corridas.

Se reconstruyó the APK debug habitual with OMT and Advanced Scene Switcher; su identificador is `org.obsandroid.port`. SHA-256 and command constan en `../artefacto.json`; build en `final-gradle-build.log`. the application of regresión uses `org.obsandroid.port.egmtest`, no starts output of network, and no se instaló the APK habitual on the application of usage diario.

**review EGM next:** pendiente. the PASS of the fixture and the APK updated resuelven the propuestas of this ronda en the árbol local, but no convierten retrospectivamente the review en limpia ni demuestran convergencia.
