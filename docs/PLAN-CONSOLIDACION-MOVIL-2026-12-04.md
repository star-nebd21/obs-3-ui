# verification and plan of consolidación mobile

date: 4 of diciembre of 2026. state of the review initial. the implementation and sus tests se registran en [Consolidación mobile](VERIFICACION-CONSOLIDACION-MOVIL-2026-12-04.md).

the application has to base of production amplia, but the comparación previous no demuestra superioridad general frente to other apps. Se comprobaron functions, controles and diferencias concretas; the facilidad of usage, estabilidad comparativa and autonomíto need tests with condiciones equivalentes.

## scope of this review

- package revisado: únicamente the main, `org.obsandroid.port`, en Samsung SM-S931B. no se instaló ni actualizó other app.
- the SHA256 of the APK instalado coincide with the APK of the proyecto: `6d53401b47890821d9b9d5e1f1f58d6acbb5fdc42470d0998ae247bd3bdfc691`.
- Se inspeccionó code of Qt, Flutter, Compose, JNI, changes of interface and configuration of streaming.
- Se recorrió **Qt → Compose → Flutter → Qt** using the controles of the application, without start transmission ni recording.
- Se probó to incremento of cropping of **0 → 1 → 0 px** en Qt and Compose on screen, and en Flutter on camera. the camera se desbloqueó temporalmente for the test and volvió to quedar bloqueada.
- before of the recorrido between interfaces se guardó to copies local private of the collections. Se compararon after identidades of sources, items, settings and filters.
- Se repitieron tests automatic existing of cropping, recursos, audio, política thermal and cierre of callbacks.
- Se consultó documentation official of the productos comparados. no se ejecutó to benchmark of PRISM, Streamlabs or Larix en the teléfono.

the evidence is en `out/product-review-2026-12-04/`. the captures and the respaldo private can contener información of the user; no forman parte of to package public.

## 1. Potencia of production and comparación with other apps

**result: base confirmada; liderazgo general no demostrado.**

the proyecto uses libobs real and ofrece scenes, sources, properties, filters, mezcla of audio, Programa/preview, recording and multistream. there is tools adicionales en Qt. the presencia of to module or to menú no equivale to have validado toda su function en to streaming real.

the comparación needs these correcciones:

| Producto | Lo respaldado by su documentation official | Lo that no podemos concluir todavíto |
| --- | --- | --- |
| PRISM mobile | scenes with overlays, captures of screen, audio internal/microphone and avatares; publica límites by tipo of source and modalidad | that nuestro editor sea always more capaz or more sencillo for the same trabajo |
| Streamlabs mobile | scenes, screen and camera simultáneas en Android, chat, alertas, multistream and services of continuidad of streaming | that nuestro multistream local equivalga to sus services of network or integration of cuentas |
| Larix Broadcaster | SRT, RTMPS, several destinos, bitrate adaptativo and controles of captures; in addition documenta other protocolos and functions premium | that nuestra transmission tenga equal robustez, latency or cobertura of protocolos |

Referencias verificadas: [PRISM: sources and límites](https://guide.prismlive.com/mobile/guides/widgets-and-effects/others/source-usage-limit-guide), [PRISM: Screencast](https://guide.prismlive.com/mobile/guides/features/screencast/using-screencast), [Streamlabs mobile](https://streamlabs.com/mobile-app), [Larix Android](https://softvelum.com/larix/android/). the functions of each competidor se contrastaron with su propia documentation, without use comparaciones comerciales of terceros as test.

**Trabajo propuesto:** inventario of functions with cuatro states: available en the interface, checked en device, checked en output received and pendiente. log by separado input/output of each protocolo, dependency external and límite by device.

**Cierre:** each function anunciada has to path accesible and evidence identificable, or to indicación explícita of sus requisitos and state experimental.

## 2. Facilidad of usage touch

**result: the dificultades exist and se observaron en the teléfono.**

| finding | evidence | Consecuencia |
| --- | --- | --- |
| the cropping responde en the tres interfaces | captures and XML of the recorrido 0 → 1 → 0; siete tests Flutter repetidas | the control basic funciona en this escenario; faltan bordes restantes, deslizamientos rápidos, sources giradas/reflejadas and reinicios en the tres interfaces |
| Qt centra the panel of cropping en this teléfono | `qt-crop.png` | the `move()` previsto en code no garantiza colocarlo to to lado; tapa parte importante of the preview |
| Compose cubre casi toda the preview en horizontal | `compose-crop.png` | Se modifies the margen with poca referencia visual of the composición |
| Flutter obliga to desplazar the panel for alcanzar all the bordes | `flutter-camera-crop.png` | En horizontal only se ve to parte of the editor; the tamañor must adaptarse to the espacio real |
| Siguen existiendo controles pequeños | Barra Qt and `_toolBtn` Flutter; `SmallChip` Compose | the new cropping no resuelve the resto of the editor touch |

En the captures Qt, the botón of acceso to Recortar has to rectángulo of 125×60 pixels. with the densidad Android informada of 480 dpi, su height visible equivale approximately to 20 dp. Esto measures su rectángulo visible/accesible, no demuestra by yes only toda the área efectiva of toque. the scales Qt se calcula en `QtObsActivity.java` for acomodar the escritorio, by lo that to minimum en unidades Qt no garantiza the same minimum en dp Android.

the referencia of diseñor will be to objective of toque of **48×48 dp Android**, included the controles custom; measure the área efectiva, no only the icono. [Guíto official of accesibilidad](https://developer.android.com/guide/topics/ui/accessibility/apps#large-controls).

**Trabajo propuesto, prioridad P0:**

1. Editor lateral en horizontal and panel inferior en vertical, reservando to preview visible and without superponer controles on ella. if falta espacio, show to borde selected by vez.
2. adjust the scales touch of Qt without expand todo the escritorio indiscriminadamente. expand the áreas of toque of the acciones main en Flutter and Compose.
3. Mantener always accesibles Listo, Volver to the initial and the value of the borde active. Unificar selection, bloqueo and names of the acciones.
4. check semántica/accesibilidad: the panel Qt era visible en the captures, but no aparecíto complete en the árbol UIAutomator; Flutter also produjo to captures of jerarquíto fallida by falta of reposo.

**Cierre:** select, move, adjust, block, recortar, restore and sort with the dedos en the tres interfaces; objectives of toque medidos; without controles esenciales fuera of screen with 320 dp of wide, horizontal and vertical, and source of the system to 100% and 130%. the preview must seguir mostrando the source during the edición.

## 3. Coherencia between Qt, Flutter and Compose

**result: there is diferencias of functions and of behavior.**

### Diferencias comprobadas

- **Orden visual of layers:** Qt and Compose muestran arriba Chat, camera and screen; Flutter shows first image and luego screen and camera. Compose invierte explícitamente the orden received of the engine en `ComposeStudioActivity.kt`; Flutter recorre `_state.sources` directamente. no se observó that this diferencia cambiara by yes sola the composición, but yes changes the interpretación of the list.
- **Transición selected:** Qt volvió to show Desvanecimiento; Flutter mostraba Stinger, ambos to 300 ms. the engine mobile carga `android-flutter-transitions.json` en `obs-flutter-engine.cpp`; no shares íntegramente the selection of the frontend Qt.
- **collections:** Qt and Flutter ofrecen gestión; en the contrato/UI Compose inspeccionado no there is gestión equivalente of collections.
- **Controles VTuber:** Flutter ofrece gestos, expresiones and encuadre; no there is to panel equivalente en the contrato Compose inspeccionado. Esto no significa that to source VTuber no pueda renderizarse en Compose.
- **audio advanced:** Flutter has to editor explícito of monitorización, sincroníto and pistas; Compose presenta to mezclador more reducido en the code revisado.
- **tools profesionales:** SRT of output, NDI of output, ISO/Replay, PTZ and Director Deck have accesos específicos en Qt, without accesos equivalentes en the paneles mobile revisados.
- **Deshacer:** se encontró the integration Qt; no se encontró to historial general equivalente expuesto by Flutter/Compose. Volver to the initial of the cropping is to restauración local of the editor.

### Matriz initial of accesos

this table describe paths of interface/code, no certifica all the functions en device.

| function | Qt | Flutter | Compose |
| --- | --- | --- | --- |
| scenes, sources, properties and filters | yes | yes | yes |
| move and scale using gestos | yes | yes | yes |
| cropping touch | yes, probado brevemente | yes, probado brevemente | yes, probado brevemente |
| Programa/preview and recording | yes | yes | yes |
| Mezclador basic | yes | yes | yes |
| Gestión of collections | yes | yes | without acceso equivalente localizado |
| Panel of gestos/expresiones VTuber | yes | yes | without panel equivalente localizado |
| Multistream RTMP and vertical | yes | yes | yes |
| charts en vivo | yes | yes | yes |
| tools Qt específicas mencionadas arriba | yes | without accesos equivalentes localizados | without accesos equivalentes localizados |

**Trabajo propuesto, prioridad P0/P1:** acordar to contrato common of scenes, selection, orden, transformaciones, transiciones and saved. Corregir first the orden visual and the persistencia of transición. add after collections, audio advanced and to historial of deshacer common. Exponer the tools avanzadas according to the capacidades reales, without change of interface automáticamente during to streaming.

**Cierre:** the same conjunto of scenes and acciones produces the same orden, selection of transición and result after of pass between interfaces. each tool has acceso equivalente or to explicación clara of dónde is available.

## 4. first usage and preparación of to streaming

**result: the flujo mobile is principalmente manual and there is problems reales of permissions.**

the presets of Flutter and Compose contain servers and fields of key RTMP/RTMPS. no se localizó to flujo native equivalente of start of session OAuth en those frontends. the paneles web existing are other forma of acceso; no must confundirse with integration native of cuentas.

during the change between interfaces apareció the solicitud MediaProjection of Android. En horizontal, en this Samsung/API, cancel and next aparecieron casi fuera of the área visible. the captures of screen en Flutter quedó temporalmente without dimensiones and the editor informó that was esperándolas. camera yes permitió the test. the user completó after the permission to the volver to Qt. no se atribuye the diseñor of the diálogo of the system exclusivamente to the code of OBS; must verificarse and resolverse the recorrido of the application that lo invoca.

**Trabajo propuesto, prioridad P0 for permissions and P1 for preparación:**

1. show by source the states: without permission, esperando consentimiento, enables, stopped and error. Ofrecer to acción for resume en lugar of wait indefinidamente.
2. Solicitar the captures when the user the active; explicar cuándo change of interface requires to consentimiento new. Probar aceptar, cancel, revocar and regresar to the app en ambas orientaciones.
3. Preparar profiles initial camera and screen + camera with settings basados en the capacidades of the teléfono, empezando by 720p30 as candidato of test, no as promesa universal.
4. Unificar the secuencia of preparación: sources → destino → check → start explícito. Preservar the flujo RTMP manual; evaluar the connection of cuentas as to etapa later with requisitos of each plataforma.

**Cierre:** completar ambos profiles from to configuration empty without search menús of escritorio; cancel permissions no deja controles esperando without explicación; never se starts to output to the save or elegir to destino.

## 5. Estabilidad, performance, temperature and bateríto

**result: there is evidence positiva, but no alcanza for compare productos ni certificar all the cargas current.**

### Comprobaciones repetidas en this review

| check | result | scope real |
| --- | --- | --- |
| `flutter test ... touch_crop_editor_test.dart` | PASS, 7 tests | Widgets, límites, steps, orden of escrituras and cierre; puente simulado |
| `scripts/test-source-performance.ps1` | PASS | Políticas of trabajo by source, buffers of audio and precarga, ejecutadas en the host |
| `scripts/test-thermal-policy.ps1` | PASS | Políticas térmicas, ritmo of preview and bitrate, ejecutadas en the host |
| `scripts/test-session-gate-device.ps1` | PASS | Ejecutable ARM64 independent; drenaje of callbacks and rechazo of entregas tardías; no test complete of the cierre of the app |
| cropping 0 → 1 → 0 en tres interfaces | PASS, caso breve | Qt/Compose on screen and Flutter on camera; controles by ADB |
| Qt → Compose → Flutter → Qt | Recorrido completado | to ciclo with intervención of the user for the permission of captures; no test prolongada |
| Comparación of collections after the recorrido | Identidades, settings of sources and filters conservados | collection main of 14 sources, 5 scenes and 9 items; second collection also conservada |

the comparación detectó to diferencia en `pos_rel` of the item camera, pese to volver to the same cropping. the fields absolutos `pos`, scales, bloqueo and the cuatro márgenes quedaron iguales to the respaldo. for example, `pos_rel.y` passed of approximately −0,07962805 to −0,07916665. no se presenta as to restauración binaria exacta. Revisar the conversión between coordenadas relativas and absolutas and evitar that to command of only cropping vuelva to apply toda the transformación.

### evidence historical that sigue siendo útil

- to build of the 25 of noviembre completó 1800 s with minimum reportado of 30 FPS, recording and dos RTMP local, interrupción of the receptor and decodificación of files. the temperature of bateríto passed of 42,7 to 44,9 °C while cargaba and the state thermal maximum was 3. is to result of aquella build and of that escenario.
- the 3 of diciembre hubo tests breves of 25–35 s, included render, audio and entrega local; no sustituyen the test long of the APK current.
- the values of RAM vistos during the changes of interface are muestras aisladas with distintas vistas and states of captures. no demuestran by yes solos to ventaja of Compose, Flutter or Qt.

Referencias local: [performance of the 25 of noviembre](VERIFICACION-RENDIMIENTO-2026-11-25.md) and [validation of the 3 of diciembre](VERIFICACION-MEJORAS-JUEGOS-2026-12-03.md).

### Trabajo propuesto, prioridad P1

1. Repetir with the APK current sessions of 60 minutes by profile: camera, screen + camera and composición with browser/charts. measure fotogramas recibidos and decodificados, no only the contador of the engine.
2. Separar network local using USB of Wi-Fi real, RTMPS with TLS and SRT Caller/Listener. Probar desconexión of the receptor, pérdida of Wi-Fi and change Wi-Fi/data as escenarios distintos.
3. Probar camera frontal/trasera, USB real, audio internal, microphone and Bluetooth; permissions revocados; second plano; giro; cierre and reapertura. Repetir en other fabricante before of generalizar.
4. log FPS, retrasos of render/codificación, frames descartados, PSS/heap, sincroníto to/V, temperature and state thermal. for bateríto, measure without cargar, with brightness and network fijados.
5. Revisar the idempotencia of the commands: recortar and restore no must alterar posición, scales ni other properties. add tests of the engine for this condición and for camera reflejada and sources with bounds.

**criteria propuestos:** for to profile of 30 FPS, to the less the 99% of the objective medio received, as maximum 1% of frames descartados by render/codificación, sincroníto to/V dentro of ±100 ms, recuperación dentro of 15 s after of restablecer the network and recordings complete decodificables. no cierre inesperado ni state thermal crítico. to tendencia of memory superior to the 10% between the minute 5 and the final se investiga; no se etiqueta automáticamente as fuga. adjust these umbrales if the protocolo or escenario requires other definición and log the motivo before of probar.

## 6. Comparación medible and preparación of to versión stable

**result: todavíto no exists to comparación controlada between apps.**

**Trabajo propuesto, prioridad P2, after of close the puntos P0:**

- compare first to profile common of camera to the same resolution, FPS, bitrate, audio, destino and network. compare juegos only between apps/modalidades that soporten the same carga; Larix Broadcaster and Larix Screencaster no are the same modalidad.
- Mantener teléfono, brightness, orientación, state initial of bateríto and temperature. rotate the orden of the apps and repetir tres veces; proponer 10 minutes of calentamiento and 45 of measurement by pasada.
- Separar the services of nube, bonding and protección of the lado of the server of the functions local of the teléfono. no count reconexión RTMP as equivalente to mantener to streaming remote during to crop.
- measure facilidad using tasks iguales: time for preparar camera, screen + camera and to composición; errors of toque, steps and ayuda necessary. the inspección of documentation no reemplaza this ensayo.
- Identificar each entrega with versión, date and review visibles. the APK current sigue usando `versionCode=1` and `versionName=0.0.1-dev`, that no distinguen the entregas to the user.
- Mantener as destino of installation the package main. no instalar to second app of tests without that the user lo pida.

**Cierre:** informe repetible with results and límites, without puntuaciones inventadas ni declaraciones of smaller usage basadas únicamente en arquitectura or to captures of RAM. only after decidir if the versión can anunciarse as stable.

## Orden of execution recomendado

| Etapa | Prioridad | Entrega concreta | Condición for pass to the next |
| --- | --- | --- | --- |
| 1. Editor touch and permissions | P0 | cropping adaptativo, preview visible, acciones accesibles and reanudación of captures explicada | Recorrido manual and automatizado en the tres interfaces, without controles esenciales inaccesibles |
| 2. state shared | P0/P1 | Orden of layers and transiciones coherentes; cropping without changes colaterales; tests of conservación | Repetir 10 ciclos by path of change with scenes, filters and transformaciones conservados; probar bloqueo of the change with outputs activas |
| 3. functions common and preparación | P1 | collections/audio/acciones common according to matriz; profiles initial and flujo of streaming unificado | Completar the tasks of preparación with to configuration new and with to existing |
| 4. duration and recuperación | P1 | tests of 60 min, network and captures; files recibidos and measurements | Cumplir criteria of recepción, sincroníto, recuperación and cierre en the cargas objective |
| 5. Comparación and entrega | P2 | Ensayos equivalentes with other apps e identificación of versión | evidence reproducible; limitaciones documentadas; decisión of estabilidad basada en results |
