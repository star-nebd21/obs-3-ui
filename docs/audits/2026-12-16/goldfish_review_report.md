# audit EGM of the ciclos of OBS en Android

16 of diciembre of 2026 · Proyecto `2f9b492` with changes local, included the parche 0041 · OBS base `0c790bd0151fb9f574867e025ecf57e6eedc58e2`.

**Decisión recomendada.** Conservar the relojes of video and audio. adjust first the production of images of each source to the demanda real of the consumidores. En to streaming to 30 FPS with to camera that is entregando 60, the first ensayo is pedir 30 to the sensor if the resto of consumidores lo allows. if ya entrega 30, this change no aporta saving. for escritorio shared or juegos interesa in addition corregir cómo se eligen images of the screen.

**result.** there is dos bloqueos condicionales en the manejo of errors of the codificador and several risks of cadencia. no se have played the bloqueos en to teléfono. no there is evidence sufficient for atribuir to reducción of temperature to the APK current. the review no modifies the programa.

## Qué reloj makes each trabajo

the paths of libobs and frontend se refieren to `out/src/obs-studio/`. the files Java are under `android/app/src/main/java/org/obsandroid/port/` and the files JNI under `android/app/src/main/cpp/`.

| Trabajo | Qué determina su ritmo | Implicación for the teléfono |
| --- | --- | --- |
| Composición and output | `obs.c:727` calcula the interval with the numerador and denominador of FPS. `obs-video.c:860–916,1202–1281,1338–1389` programa the entregas and contabiliza retrasos. | to 30 FPS there is 33,33 ms between images, to 60 there is 16,67 ms. the thread waits until the plazo. no there is to frequency fija of CPU of PC that sustituir. |
| sources and mezclas | `obs-video.c:40–96,971–987` recorre sources and vistas. `obs-source.c:1406–1479` processes transiciones, medios, activaciones, filters and callbacks. | download the preview no deletes the composición of to streaming enables. to source hides can necesitar process su desactivación. |
| captures | Camera2, proyección and screen virtual web entregan images according to sus propios eventos. `android-sources.cpp:967–987` enters en the contexto chart and copies the image aceptada to to textura. | the trabajo evitable empieza before of the composición. to input of 60 can generate until 60 copias by second although the mezcla consuma 30 images distintas as maximum. |
| Presentación local | `obs-display.c:257–276`, `obs-video.c:1246–1256` and `StudioIdle.java:12–69` limitan the presentaciones. | Qt reduce the monitor to 6–15 FPS after 12 s without interacción en directo, with excepciones. the monitor and the streaming can have ritmos distintos. |
| audio | `media-io/audio-io.h:31` and `audio-io.c:205–235` procesan 1024 muestras by channel by block. | to 48 kHz are 21,33 ms by block. Mantener this reloj independent of the refresco of screen. |
| system and temperature | `ThermalController.java:22–34,87–130` consulta the pronóstico each 15 s and waits 20 s of enfriamiento for relajar límites. `obs-android-performance.c:71–102` comunica duration and objective of the thread chart with ADPF optional. | ADPF is disabled by default en `GraphicsPerformanceSettings.java:10–17` and se suspende with level internal ≥ 2, included Eco. Probarlo by separado if there is margen. |

the OBS original ya uses plazos of output (`git show HEAD:libobs/obs-video.c` en the copies of OBS, lines 1112–1170). Android adds reposo and límites. with the application en second plano, without screen ni output, the bucle todavíto processes the sources and duerme 100 ms by vuelta. En first plano without output can wait to the límite of preview. with output, mantiene the reloj of video. Véase `obs-video.c:1210–1230,1295–1338`.

the [sincronizador of screen of Android](https://developer.android.com/reference/android/view/Choreographer) sirve for programar trabajo visible. the [frequency solicitada to to superficie](https://developer.android.com/media/optimize/performance/frame-rate) is to preferencia that the system can ignorar. use the refresco of the screen as reloj maestro introduciríto dependency of the panel incluso to the transmit en second plano. Mantener the reloj monotónico of output also allows 29,97 and 59,94 FPS.

## evidence reproducible

run `node docs/audits/2026-12-16/cadencia.mjs` from the proyecto. the [modelo](cadencia.mjs) plays the aritmética of the filters with eventos regulares during 60 s. Se supone Eco apagado, to source, without retrasos, with the first evento aceptado and the reloj web en milisegundos enteros. the alternativa mantiene plazos anclados to the origen with the cociente exacto of FPS. the values are images aceptadas by second before of componer. no miden energíto, FPS codificados ni the frequency real of to screen virtual.

| path | Entregas by second | objective | filter current | Plazos acumulados |
| --- | ---: | ---: | ---: | ---: |
| screen | 60 | 30 | 30 | 30 |
| screen | 90 | 60 | 45 | 60 |
| screen | 120 | 60 | 60 | 60 |
| screen | 60 | 24 | 20 | 24 |
| screen | 60 | 30000/1001 | 30 | 29,97 |
| Web opaca by HardwareBuffer | 60 | 30 | 20 | 30 |
| Web opaca by HardwareBuffer | 60 | 60 | 40 | 60 |
| Web opaca by HardwareBuffer | 120 | 30 | 26,67 | 30 |

with 90 entregas by second llegan images each 11,11 ms. the umbral current for 60 FPS is 15,5 ms. to the restart the cuenta en each aceptación, passes to image each 22,22 ms. the modelo alternativo reparte dos aceptaciones each tres eventos. **Recuperar fluidez can increase the carga.** for ahorrar conviene delete entregas excedentes en origen and measure aparte the corrección of cadencia. the modelo no test changes of frequency, pausas, bloqueo of GPU ni images finales of contenido static.

## findings and acciones

### Bloqueos condicionales that conviene resolver before of modify the cola GPU

1. **engine-1. the thread of codificación can esperarse to yes same.** if falla `eglSwapBuffers`, `android-encoders.cpp:589–592,1219–1221` devuelve error. the thread restablece su evento of inactividad before of codificar and lo señala to the final en `obs-video-gpu-encode.c:62,171,202,228`. En medio, `obs-encoder.c:1372–1399,418–419` can enter en `full_stop` and `stop_gpu_encode`. if the path GPU continues available, `obs.c:3272` waits the evento that the propio thread must señalar. Delegar the parada, conservar the referencias until devolver the textura and probar to falla inducida to the stream and record simultáneamente.
2. **engine-2. to inicialización GPU fallida can dejar to codificador active without recursos.** En `obs-video-gpu-encode.c:253–297` can fail the first reserva or the creación of the thread. `obs.c:3231–3255` libera recursos and devuelve false without increase the contador. `obs-encoder.c:380–409` ignora the result and marca active. if se retira that connection, `obs.c:3263–3272` descuenta to high inexistente and can pass to evento nulo to `util/threading-posix.c:76–81`. Propagar the error and deshacer only the altas completadas. verify that to second start funciona. the respaldo by duplicación of the parche 0041 cubre the crecimiento later, no this inicialización.

the base original contains ambas secuencias of gestión of connections. no there is evidence of that the latest setting haya introducido these failures ni of that expliquen the calor.

### findings mayores en the adaptación mobile

| Referencia | finding and efecto | setting and test |
| --- | --- | --- |
| captures-1 | `ScreenController.java:176–203` restarts the plazo en the latest aceptación and `obs-jni.cpp:59–69` trunca the cociente. `BrowserSourceManager.java:359–398` and `ThermalBudget.java:50–52` redondean and reinician the waits web. to latest image temprana can perderse if no there is more eventos. | use plazos acumulados en nanosegundos. Conservar as maximum to actualización pendiente and liberarla to the sustituirla or close. Rearmar after pauses without ráfagas. Probar animación that termina en to image fija. |
| captures-2 | `CameraController.java:200–207,506–530,597–608,655–705` allows pedir 60 independientemente of the output. the filter to 5 FPS only opera en reposo. `android-sources.cpp:848–919,967–987` allows reemplazar the textura before of dibujarla. | compare 60 and 30 with output to 30. configure to frequency compatible by camera according to the consumidor more exigente. Respetar exposición manual, seguimiento, recording independent and elecciones explícitas. count captures, copias and cuadros distintos usados. |
| captures-3 | if falla the importación of the web opaca, `android-browser.cpp:1228–1233` disables the textura and devuelve −2. `GpuImageLease.java:65–67` rejects the entrega. Se marca the change, but `BrowserSourceManager.java:398,473–475` sigue bloqueando PixelCopy while esté enables the path of HardwareBuffer. | after failure persistent, change of path of forma controlada and evitar recrear inmediatamente the fallida. Probar with to page static, audio and to falla inducida. |
| engine-3 | the miniatura of Programa remote solicita RGBA 480 × 270 to each cuadro while is conectada. copies each 160 ms and se disconnects after 2,5 s without petición. the escalado ya ocurrió. Véanse `WebRemoteServer.java:461,678–700`, `obs-session.cpp:255–309`, `media-io/video-io.c:148–159`. | use `obs_add_raw_video_callback2` with divisor adecuado and revisar the filter of 160 ms for evitar to second reducción. Disminuye escalados of CPU. the acceso GPU to CPU of the mezcla sigue active. only applies to the use the miniatura. |
| Ritmo-1 | after of suspender inputs en second plano, to start remote can produce the first cuadros before of recuperar voice or camera. `CaptureService.java:51–76,97–136,209–220,543–546` and `frontend/utility/android-tools.cpp:1566–1571,1612–1617,6675–6692` reaccionan to the output started. `OBSBasic_Recording.cpp:142–155,187–197` shows the orden. | Preparar the inputs solicitadas before of start, with waits acotada and notice if no are available. Probar with audio and movimiento continuos after of 10 s en second plano. |
| Ritmo-2 | the Programa external is other `obs_display` en `obs-session.cpp:1036–1059`. shares límite with the teléfono and no cuenta by yes only as output en `CaptureService.java:86–90` and `obs.c:3285–3299`. could caer to 5 FPS en reposo or to 6–15 during streaming. | Darle cadencia propia and tenerlo en cuenta to the decidir if can descansar the inputs and until cuándo duerme the compositor. Probar connect and disconnect with and without streaming. |
| Ritmo-3 | `obs-android.c:11–16` changes the límite, but no interrumpe the waits en `obs-video.c:1295–1326` ni invalida the plazo previous of `obs-display.c:257–276`. to toque or start can wait lo that reste of the periodo of 200 ms to 5 FPS. | Despertar the thread to the increase the demanda en reposo e invalidar plazos obsoletos. measure from the acción until the first image new. |

**Ritmo-4, scope and measurement.** the temporizador of 12 s se connects en `QtObsActivity.java:959–979,1062–1073`. Flutter and Compose notifican first plano without enable that same temporizador. En reposo `obs-video.c:1326–1333` can publicar the FPS nominales aun when se presenta to 5. add contadores by superficie before of compare interfaces. the mode Eco also changes camera and screen, of mode that alternarlo during to test mezclaríto several efectos.

**engine-4, RAM.** by mezcla NV12 to 1080p, the seis ranuras of CPU reservan some 17,8 MiB nominales (`obs.c:43`, `media-io/video-io.c:224–236,262`, `video-frame.c:223`). Estudiar su reserva to the first usage, midiendo the latency of the first cuadro. with codificación RGBA, estudiar if the second par and/UV of 2,97 MiB can omitirse usando the par normal when also there is captures without codificar (`obs.c:179–211`, `obs-video.c:593–628`). Mantener P010, señalización of capacidades and property of texturas. the importes are tamaños of data, no savings demostrados en memory residente.

**Propuesta descartada.** Saltar to mezcla without codificador local can romper the output vertical. `android-multistream.cpp:670–695` consumes the textura main. also there is transiciones, filters and callbacks that dependen of the ciclo of sources. Exigir to mapa of consumidores before of suspender mezclas complete.

## Qué se midió and qué falta

En `out/performance-checks/vertical-20261215-145538/report.json` and `summary.json` there is 90 muestras of the versión previous `0.6.0+eco-depth10-20261215`. the minimum reportado was 30 FPS. the mean of the muestras of time of render was 1,30 ms and the maximum of those medias was 3,55 ms. Hubo dos codificadores of superficie and cero cuadros of video codificados by CPU. the bateríto passed of 35,4 to 38,4 °C during the test with carga USB. the memory PSS maximum was 610 MiB. the 90 muestras indicaban to límite of preview of 30 FPS.

the test toñadió to captures of check of 320 × 180 (`android/app/src/debug/cpp/performance-probe.cpp:153–200`). the contador final was 2776 cuadros without codificar. Eso enables trabajo of descarga incluso with MediaCodec by superficie. the time of render no measures the usage of toda the GPU ni includes all the threads. this execution no valida the mode monitor new ni sirve for calcular cuántos grados ahorrará.

**Reproducibilidad.** Se aplicaron the 41 parches en to copies separada of the commit fijado. the 130 files of the manifiesto coinciden allí. to the compare with `out/src/obs-studio` normalizando CRLF, 111 coinciden and 19 difieren. the bucle of video, the cola GPU and the criterion of preview yes coinciden. between the diferencias are the monitor AAudio en `libobs/cmake/os-android.cmake` frente to the monitor nulo of the conjunto of parches, the detección P010 en `libobs-opengl/gl-subsystem.c` and functions of Qt. the binario local and the extraído of the APK comparten the identificador `30c305b4f08fd40df2d90e4328747a84c2f93548` and the extraído requires `libaaudio.so`. Alinear first the sources if se comparan dos compilaciones. the verificador of parches by yes only no demuestra identidad with the árbol local.

**Ensayo recomendado.** Mantener the same teléfono, brightness, scene, resolution, bitrate, connection, temperature initial and state of carga. use to receptor RTMP local, log the video and repetir en orden alternado with intervalos of enfriamiento. Separar to test of camera to 30 and 60 with output to 30, other of screen with movimiento to 90 and objective 60, and to third with miniatura remote enabled and disabled. log during to the less 15 minutes by variante the time of CPU by thread, carga global of GPU identificada as tal, PSS, state thermal, temperature of bateríto and energíto if is available. count images unique recibidas, copias by source, presentaciones, pérdidas, desfase audiovisual and latency to the reactivar. disable the sonda of pixels for measure usage habitual. Repetir with the sonda for check contenido. Aceptar each setting only if improves the métrica buscada without degradar the output.

**method.** to ronda EGM adaptada to the audit of software existing with the [estándar of the proyecto](../2026-11-30/criterios.md) and the [informe of saving](../../AHORRO-EN-DIRECTO-2026-12-16.md). Tres reviewers without historial of the conversación completaron the lecturas of implementation, arquitectura of captures and política thermal. Se contrastaron sus findings with the sources. no se declara convergencia. ADB no detectó to teléfono. no se instaló ni modificó the application.
