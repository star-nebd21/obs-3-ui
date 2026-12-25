# performance, recursos and ciclo of vida — 25/11/2026

port experimental OBS Android ARM64. this informe describe this intervención; the informes by fase conservan su evidence historical. build, instalar, observar the Programa, decodificar to transmission and probar duration are comprobaciones distintas.

## changes implementados

### Cierre and entregas native

- `android-session-gate.h` rejects callbacks nuevos and waits the entregas en curso before of destruir sources. Cubre camera, screen, audio, browser, VTuber, charts and segmentación.
- the frontend prepara the cierre before of `ClearSceneData`; the Activity also closes the input of callbacks before of finish. the outputs auxiliares se detienen while video/audio of OBS siguen available.
- the consultas remote use respuestas with vida shared and waits acotada, evitando referencias to variables of pila pendientes of to llamada bloqueante to the thread Qt during the output.
- to creación MediaCodec fallida libera su reserva of concurrencia before of permitir to reintento.

### Codificadores shared and lienzo vertical

- Multistream and the outputs vertical reutilizan H.264 for the same `video_t`, resolution, FPS, formato, espacio/rango of color and bitrate. AAC shares the mezcla stereo of 48 kHz to 128 kbps.
- the record conserva referencias débiles: no mantiene vivo to codificador after of liberar sus consumidores. to destino with bitrate distinct receives other instancia.
- Se consultan códecs hardware Surface for the configuration solicitada and se checks the límite of instancias publicado by Android. is to límite orientativo: the creación real todavíto can fail by recursos available.
- to output vertical that connects or reconecta conserva su lienzo. start other with tamañor, scene or encuadre incompatibles se rejects before of liberar or modify the lienzo shared.

### browser and VTuber

- `AndroidRgbaFrame` limita the entrega to tres buffers. the CPU writes only buffers libres and the fences GPU evitan reutilizarlos while siguen en usage.
- browser: `PixelCopy` conserva video and transparency; the Bitmap se copies to to AHardwareBuffer, that se imports as textura. Se eliminaron the ByteBuffer Java intermedio, the entrega asíncrona of video OBS and the recorrido CPU for divide alfa. exists respaldo of carga of textura when falla the importación.
- the captures of ventana no incluyó correctamente the canvas WebGL of the VTuber en the test. Se sustituyó that path by lectura using PBO/fence en WebGL2 and messages binarios `ArrayBuffer` of AndroidX WebKit 1.14.0, limitados to the origen loopback and to the frame main.
- VTuber mantiene to sola entrega pendiente until receive respuesta of Java. the volteo of rows se combines with the copies native; the corrección of alfa se realiza en shader. if WebMessage no is available se conserva the transporte HTTP local previous; WebGL1 conserva lectura síncrona.
- PNGTuber entrega directamente su Bitmap to the same cola. to the hide the avatar se suspenden sus captures, seguimiento and page; to the volver se respeta the FPS solicitado and the límite thermal.

Esto **no converts the browser ni VTuber WebGL en to path totalmente without copias CPU**. WebGL todavíto needs lectura of pixels; PBO reduce the esperas and the puente binario evita the envíor HTTP en WebViews compatibles. the sources multimedia FFmpeg/VLC/NDI conservan sus paths respectivas; no se convierten automáticamente to the tipo of source of video hardware.

### audio of each page

option **capture audio of this page (Web audio)**, disabled by default for conservar the behavior of the sources existing. Mezcla the items HTML5/WebRTC accesibles of the document en to unique flujo PCM stereo by source, with volume, mute and filters OBS independent.

- no pide MediaProjection ni captures the audio of other applications.
- the medios of other origen need permission CORS; the iframes of other origen and the grafos Web audio that the page controla by su cuenta no se capturan automáticamente.
- to item that ya has dueñor Web audio se conserva. no se toma control of to recurso extranjero without CORS because eso silenciaríto su playback normal.
- the inyección repetida no duplica the grafo and the changes of URL reutilizan the nodo of the item and retiran the listeners anteriores.
- Evitar mezclar the same señto the also using audio internal for no duplicarla.

### Bitrate AAC configurable en RTMP

the screen **transmit from libobs** allows elegir AAC LC stereo to 48 kHz between 128 and 320 kbps, en steps of 32, and recuerda the selection. before of start, Android consulta if algún codificador acepta the formato solicitado; if none lo anuncia, shows to error and allows escoger to tasa smaller. the configuration llega to the encoder MediaCodec AAC en kbps.

this improves cubre the output RTMP main of that screen. no changes the outputs SRT, multistream ni vertical, that conservan sus propios encoders and values. the interface compila, but no se probó to streaming física with tasas superiores to 128 kbps en the Samsung; the soporte real depende of the codificador and of the service receptor.

### captures of camera according to visibilidad

the sources Camera2 and UVC now solicitan open the device to the mostrarse en Programa/preview and solicitan detenerlo when dejan of estar visibles. if other scene enables sigue mostrando to of those sources, the camera se conserva. the microphones and the audio of screen mantienen captures independent.

the APK ARM64 compiló with this change. Falta check en the device the changes of scene, sources shared between Programa/preview, permissions of camera and reapertura after of ocultarla; until that test, the saving of bateríto/temperature is to expectativa basada en apagar the productor, no to measurement.

### output NDI from tools

- **tools → output NDI en network…** transmite the Programa using to output native of OBS, with video RGBA and audio stereo flotante planar. the diálogo allows definir the name anunciado and stop the output.
- requires import to library `libndi.so` for Android ARM64 that incluya the functions of envíor `NDIlib_send_*`; the runtime receptor by yes only no habilita the streaming. video/audio use the formatos and the stride planar documentados by the SDK of NDI ([tipos of frames](https://docs.ndi.video/all/developing-with-ndi/sdk/frame-types), [NDI Send](https://docs.ndi.video/all/developing-with-ndi/sdk/ndi-send)).
- the menú and the diálogo quedaron visibles en the Samsung, and the APK compiló and se instaló. no se inició to streaming NDI en network: the runtime with functions sender no was available en the device, así that the detección by receptores and the recepción of audio/video siguen pendientes of validation real.

### temperature, calidad and diagnóstico

- Pronóstico thermal to 10 seconds consultado each 15 seconds, junto to the state Android and saving of bateríto. the recuperación waits 20 seconds for evitar oscilaciones.
- Se limita first trabajo auxiliar: vistas, browser, render/tracking of the VTuber. the settings of FPS and resolution of transmission/recording se conservan.
- the asistente test the Programa real during 2 seconds of calentamiento and 12 of medida by candidato. Exige fotogramas codificados and FPS of the engine to the less to the 95 % of the objective, until 1 % of retrasos and state thermal inferior to severo. to configuration that no starts or no sostiene the contenido ya no se acepta by be the latest alternativa. this test initial no sustituye to session long.
- the capacidades ausentes no se rellenan suponiendo soporte H.264 1080p60/Surface.
- **tools → Diagnóstico of performance** shows render, codificadores hardware/CPU, retrasos, temperature and memory, and allows copy to summary without keys of transmission.
- the barra shows utilización GPU when the controlador the expone; the time of render se identifica as time, no as percentage GPU.

## Comprobaciones local

| check | result/evidence |
|---|---|
| engine/frontend C++ and APK JNI/Java | Compilaciones correctas; `out/performance-checks/native-build.log`, `final-apk-build.log` and `out/android/logs/assemble-debug.log` |
| Política thermal and pacing of vistas | `THERMAL_POLICY_PASS`, `PREVIEW_PACING_PASS`; includes pronóstico desconocido, anticipación, state real more caliente and saving of bateríto |
| audio of the browser | `BROWSER_AUDIO_PASS`: PCM16, channels stereo, límites of origen, reinyección and change of medio |
| Sintaxis JavaScript and controlador Python | checked with Node and `compile()` |
| playback of sources OBS | `prepare-source.ps1` verifies manifest; `0001` + `0002` aplican from to copies limpia of upstream en `out/performance-repro` |
| package | ZIP íntegro, signature of depuración v2 valid, 29 libraries ARM64 with segmentos LOAD of to the less 16 KB; `apk-integrity.json`, `apk-signature.log`, `elf-alignment.json` |

## tests breves en Samsung SM-S931B

Android API 37, Adreno 830, connection USB. the destinos were exclusivamente the receptor local using `adb reverse tcp:1935 tcp:1935`; no se inició to streaming public.

- **Patrón RGBA and audio:** rojo opaco, rojo semitransparente on azul and zona transparente llegaron to the Programa. pixels observados aproximados: `(250,1,0)`, `(182,1,182)` and `(0,0,249)`. the tono of the page alcanzó su medidor alrededor of −12,25 dB; the recepción H.264/AAC se decodificó without errors.
- **usage shared:** dos RTMP and MP4 with to codificador H.264 Surface; to the stop the first, the second and the recording continuaron. to third destino to 2000 kbps usó to second instancia; to the detenerlo se volvió to to.
- **Visibilidad and tamañor:** changes 640×360/1280×720 and hide/show conservaron the composición; during the ocultación the patrón desapareció and after regresó. no hubo respaldo of carga CPU ni descartes by buffers ocupados en those tests.
- **VTuber:** avatar procedural 3D visible en the Programa using the puente binario; evidence `vtuber-bridge-program.jpg`. no is to new validation of files Live2D or VRM externos ni of the seguimiento físico of the cara.
- **vertical:** dos RTMP horizontal, dos vertical 720×1280 and recording horizontal with dos codificadores H.264. Se rechazó to third lienzo vertical incompatible 1080×1920. Cinco files recibidos/recorded se decodificaron without errors; engine to 30 FPS during 18 seconds. evidence: `out/performance-checks/vertical-20261125-102544/`.

## duration, recuperación and cierre

the test controlada of 1800 seconds se runs on the scene existing **Camara +biblia**. Su configuration current contains multimedia FFmpeg, camera Android and to source UVC; the device USB no was conectado. Se conservó the Programa/preview previous for restaurarlo to the finish. there is dos RTMP local and MP4 simultaneous; the receptor closes the connections to the second 60 for check reconexión and continuidad of the recording.

the test completó 1800 seconds: 30.000 FPS mínimos, to codificador hardware, cero codificación of video by CPU and temperature of bateríto of 42,7 to 44,9 °C with the teléfono conectado to carga. the control local interrumpió ambos destinos to the 60 seconds; se observaron reconexión and recording continua. FFmpeg decodificó completamente the MP4 (54.188 cuadros, 1806,2 s) and the cuatro segmentos RTMP; audio and video estuvieron sincronizados, without errors of decodificación. state thermal maximum Android: 3. no atribuir the aumento of temperature exclusivamente to OBS ni inferir to improves frente to to line base inexistente. evidence: `out/performance-checks/real-20261125-102859/`.

the tests of cierre using file → exit passed tres ciclos with captures remote concurrentes. for the cierre from Recientes se corrigieron dos carreras: the thread of `AudioRecord` ya no makes `join()` while retiene the bloqueo that needs su limpieza, and `CaptureService` stops microphone and captures of screen/audio before of that Qt cierre OBS. the service rejects nuevas órdenes of captures when empezó the cierre, for that to orden pendiente no arranque AudioRecord after destruirse the scenes.

En the Samsung SM-S931B, tres cierres controlados from Recientes terminaron without the message `FORTIFY: pthread_mutex_lock called on a destroyed mutex`. En each cierre se detuvieron the productores before of that Qt terminara of vaciar the scenes; dos pasadas tenían microphone and audio of screen activos, and other teníto the microphone active. the process terminó en the tres casos. this check cubre those dos configurations en to device; conviene repetir with camera, USB and more devices before of considerar closed todo the ciclo of vida. the records historical of the regresión permanecen en `out/performance-checks/recents-runtime2.log` and `out/performance-checks/recents-runtime.log`.

## Artefactos and playback

- APK of the test of duration: `artifacts/performance/obs-android-performance-endurance-arm64-debug.apk`, SHA256 `0c05a26ec30452dc57cfaf36a7cb961b76ebe5fedb453a1fc4a53aa27cfca80c`.
- APK updated with output NDI and cierre sorted of microphone/audio of screen: `artifacts/performance/obs-android-performance-arm64-debug.apk`; su SHA256 se logs en `out/performance-checks/apk-integrity.json`. Instalada en the Samsung. the streaming NDI real sigue without validarse because falta the runtime NDI sender ARM64 en the device.
- are compilaciones of depuración; the tamañor and SHA of each to are registrados en `out/performance-checks/apk-integrity.json`. no se publicaron ni se cambió the almacén of signature.

```powershell
& .\scripts\prepare-source.ps1
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe --build out/libobs-arm64 --target obs-studio obs-android-media-probe --parallel 6
& .\scripts\build-apk.ps1
& .\scripts\test-thermal-policy.ps1
node android/native-tests/browser-audio-test.cjs
python scripts/test-performance-device.py --serial '<serial ADB>' --mode smoke --seconds 20
python scripts/test-performance-device.py --serial '<serial ADB>' --mode real --seconds 1800 --interrupt-at 60
```

Instalar and open the APK debug before of run the controlador. the teléfono must estar unlocked; the tests no sortean the bloqueo ni permissions Android. the controlador no instala ni stops to streaming existing; the test rejects outputs ya activas. Su profile of validation current waits 1920×1080 to 30 FPS. `npm ci --prefix scripts/rtmp-receiver --ignore-scripts` prepara the receptor. the test local se stops if Android informa state thermal crítico.

the condiciones of USB/carga and ambiente impiden atribuir to percentage of improves thermal to these changes. no se have repetido servers públicos RTMPS/SRT, changes Wi-Fi/data mobile, MediaProjection prolongada, USB físico ni other fabricantes.

## Referencias primarias

- [Concurrencia MediaCodec: límite orientativo](https://developer.android.com/reference/android/media/MediaCodecInfo.CodecCapabilities#getMaxSupportedInstances()).
- [API thermal Android](https://developer.android.com/games/optimize/adpf/thermal).
- [WebMessageCompat and ArrayBuffer](https://developer.android.com/reference/androidx/webkit/WebMessageCompat).
- [Web audio and restricciones CORS](https://www.w3.org/TR/webaudio/).
