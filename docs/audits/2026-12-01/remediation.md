# Correcciones of the audit of the 1 of diciembre of 2026

base: `HEAD 4569f4c` and changes local preexistentes, conservados. the modificaciones of this task are local; no se creó to commit ni se publicó to GitHub.

the 2 Blocker, 17 Major and 6 Nit have correcciones en the árbol current. Esto describe implementation and comprobaciones concretas; no constituye to new audit independent ni to declaración of convergencia EGM. the audit original se conserva as record of the base revisada.

## recording and configuration

| ID | Corrección | check |
| --- | --- | --- |
| B1 | `fe_stop_record_locked` waits the señto the of parada and the inactividad before of export or liberar the output. to timeout conserva the propietarios and the file. `mp4_output_actual_stop` señala the fin after of vaciar/close the escritor. the failures conservan the file private. the names include time monotónico for evitar sobrescrituras between recordings consecutivas. Java checks that the MP4 sean legibles before of publicarlos or recuperarlos. | Samsung: dos recordings consecutivas; tres pistas legibles ya dentro of the callback; `ffprobe` verifies video and dos pistas AAC with packages and duration. FFmpeg decodifica the color esperado. |
| B2 | Se conservan the correcciones local of saved by fields modificados and by mode simple/advanced. the bitrate advanced uses `streamEncoder.json`, without modify the bitrate of recording FFmpeg ni the options simple. Se synchronizes `SimpleOutput.RecTracks`. | Samsung: configuration advanced intacta to the save without changes, close and reabrir; edit pistas simple conserva encoder advanced and bitrate of recording. |

## Major

| ID | Corrección implemented | evidence or límite |
| --- | --- | --- |
| M1 | Qt and Flutter abortan the restart if falla `applyChoice`; reabren the session and cancelan the reserva of change. | Java built. no se forzó to failure of Settings.Global en the app of the user. |
| M2 | Flutter stops streams and recording before of change to Escritorio. Java waits the exportaciones. the errors of change llegan to Dart and the preview remains available. also se confirms if there is streams adicionales or vertical. | Regresión of reservas/exportaciones and rechazo of changes with output enables; without change visual to Qt en the app of the user. |
| M3 | the reapertura reutiliza libobs ya inicializado; no repite startup ni carga of modules. the cierre libera scenes, channels and referencias before of reabrir. | restart real of the engine en the same process, repetido for profiles advanced and simple. |
| M4 | VTS rejects cualquier `Origin` web, exige aprobación en Android for stream tokens, limita tokens to 32 and trabajadores to 4; closes sockets to the parar and allows restart the listener. | Sockets reales en loopback: orígenes HTTPS, localhost and null rechazados; token invalid and plugin anónimo rechazados; quinto client rejected. the aprobación positiva requires interacción manual. |
| M5 | each petición of camera/microphone of to source requires aprobación. Se compares esquema, host and puerto with the page main, also to the confirm. to iframe of other origen no receives acceso. | tests Android of comparación of orígenes; diálogo/permissions of captures pendientes of test manual. |
| M6 | the recording Flutter ofrece MP4/FLV; no ofrece MKV without muxer available. Se deletes the fallback that podíto write FLV under extensión MP4. the configuration MKV independent of Qt se conserva. | analysis Dart and MP4 real. |
| M7 | `android-output-keepalive.h` adds all the outputs activas for recording, streaming and multistream. `stop_all` no apaga the service if queda to recording. | Samsung: `stop_all` during to recording mantiene keepalive active. |
| M8 | `NativeBridge.setAppForeground` comunica `onStart/onStop` of Flutter to the controlador of reposo of libobs. | Java/JNI compilados; without measurement thermal prolongada en second plano. |
| M9 | the decodificador retiene the AImage until completar the copies GPU and coordina su liberación with the lector. Se libera the AHB incluso to the fail the preparación OES. camera, screen and browser completan the copies GPU before of devolver the ImageReader to the productor. | build ARM64. the waits `glFinish` prioriza property correct; requires measure FPS/temperature with captures real. |
| M10 | to fence GL acompañto the textura of libobs to MediaCodec and vuelve to the productor. each consumidor waits to the previous; the productor waits before of reutilizar the textura. also se destruyen the fences of colas liberadas. | recording Surface en Samsung with decodificación of the color of composición esperado. no cubre all the drivers. |
| M11 | NDI conserva receptores with `shared_ptr`, serializa start/actualización/cierre and waits to that the output quede inactive before of descargar the runtime. the stride uses `linesize[0]`. Se complete the contrato begin/end of captures of the output. | build; transmission and recepción with SDK propietario pendientes. |
| M12 | UVC uses `REAPURBNDELAY` and `poll` acotado; drena cancelaciones before of reciclar URBs. start and parada comparten mutex and gate of session. the parada from UI se despacha to to thread. | build; camera/capturadora USB física pendiente. |
| M13 | the PBO BGRA se mapea with lectura and write, without flags of invalidación incompatibles. Se checks the puntero devuelto by map. | Samsung GLES: roundtrip BGRA of pixels exactos. |
| M14 | the pbuffer sRGB only se solicita when also exists soporte of colorspace for EGLImage; of lo contrario se conserva the path lineal. | build and test graphic en Samsung. Falta to device without the extensión. |
| M15 | `ObsHost` shares resolution/cache of URI, publicación MediaStore/SAF, installation of NDI e información thermal with Qt. Flutter dispone of selector SAF for recordings. the replay clips conservan su copies private. | build Java. MediaStore and proveedores SAF no se ejercitaron with files of the user. |
| M16 | GeckoView queda registrado with coordenada, review Mozilla, SHA-256 and MPL-2.0; se empaquetan notices and license. Scene Switcher uses the review of the lock. README explica the acceso internal to Qt and retira instructions of the harness previous. | Metadatos of the POM/AAR local and configuration of empaquetado. |
| M17 | CI uses JDK 21, Flutter fijado, analysis Dart, build real of dependencies/libobs/Qt/JNI/Java and APK; runs tests térmicas, pacing and bitrate. | Flujo preparado; no run en GitHub because no se publicó this task. |

## Nit

| ID | Corrección |
| --- | --- |
| N1 | Se eliminan the escapes of the etiquetas `Pista ${i + 1}`. |
| N2 | Se retiran the controles of monitorización no implemented en Android; the backend informa the limitación and conserva the state disabled. |
| N3 | to failure of waits of fence complete the trabajo GPU before of reciclar the slot and evita that quede ocupado for always. no se inyectó to pérdida real of the contexto GL. |
| N4 | `mImportExec.shutdown()` se runs to the destruir FlutterStudioActivity. |
| N5 | Se deletes the engine demo of fases 2–6 and the tres Activities of captures, streaming and editor that lo usaban. Se eliminan sus paths of the service and the APIs JNI obsoletas. the scripts antiguos informan su retiro; the tests vigentes use the engine real. |
| N6 | Se comparten catálogo of plataformas, marco of hojas and diálogo of name between scenes/collections. Se deletes the block Android duplicado of `SimpleOutput.cpp`. |

## Comprobaciones realizadas

- `python scripts/verify-patch-manifest.py`: **PASS**, 23 parches and 119 inputs. the parche 0023 plays the changes nuevos en the árbol derivado without modify `upstream/` ni the parches anteriores.
- `flutter analyze --no-pub`: **PASS**, without issues.
- build incremental ARM64 of libobs, backend OpenGL, obs-outputs and frontend Qt: **PASS**.
- Java/JNI and APK with `-WithOmt -WithSceneSwitcher`: **PASS**, JDK 21.0.10.
- package separado `org.obsandroid.port.egmtest` instalado en Samsung SM-S931B: **PASS**. no se instaló the actualización of the app main ni se cambiaron sus data.
- MP4: **PASS**, dos files distintos; to video and dos pistas of audio by file, duration and packages válidos; pixel central decodificado `[0, 0, 254]` for the azul of the scene of test.
- Orígenes/autenticación/límite of trabajadores VTS, profiles, reapertura, keepalive, collections, barreras ISO and señales concurrentes: **PASS** en the package aislado.
- `test-graphics-device.ps1`: **PASS**, BGRA dynamic, PNG/sRGB, composición, fundido and crop. the test carga only the modules necessary, uses to directory temporal independent and libera sus sources before of close libobs.
- `test-thermal-policy.ps1`: **PASS**, política thermal, pacing and separación of bitrate configured/network/thermal. Se updates the expectativa antigua of the test of preview to the contrato existing of 30 FPS normal and 15 FPS severo, without change that política of production.
- `git diff --check` and sintaxis PowerShell of the scripts modificados: **PASS**.

evidence local: `out/audit-2026-12-01/`, `out/egm-remediation-2026-11-30/device-regression.json`, `out/egm-remediation-2026-11-30/ffprobe-recordings.json` and `out/phase3/logs/device-graphics-test.log`.

## Límites and propuestas arquitectónicas

no se realizó build limpia, ASan/TSan, streaming public, recepción/envíor NDI real, captures USB, test manual of proveedores SAF/MediaStore ni to session long of camera/browser. the test graphic of consola uses GLES; no equivale to to check visual new of the vista Qt en ANGLE ni of equipos without soporte colorspace.

the separación of bitrate base/network/thermal propuesta en TRIZ yes is implemented and probada. the host shares the operaciones that had divergido and the harness alternativo was deleted. to fast-path RGBA toward MediaCodec, to protocolo of fences native for presentar AHB en Qt and reduce the esperas of captures are trabajos of arquitectura/performance adicionales; no se presentan as implementados ni as mejoras medidas by this corrección.

## Artefacto preparado

APK debug of the package main, with OMT and Advanced Scene Switcher: `out/artifacts/OBS-Android-audit-2026-12-01.apk`.

SHA-256: `ad1e506f36e947e47fb4b9ec26d84fbfcd3870b612caa887daf461383f17c6ae`.

Se comprobó en the ZIP of the APK the presencia of notices/license GeckoView, OMT and Scene Switcher and the ausencia of the tres Activities retiradas. the app of tests aislada was stopped to the terminar; sus results and recordings se conservan en `out/`.
