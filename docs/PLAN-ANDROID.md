# Plan of adaptación by fases

this document conserva the plan initial and sus criteria by fase. the state of implementation and the evidence later are en the informes `VERIFICACION-FASE*.md`; for the settings current of recursos and estabilidad, consulta [performance and ciclo of vida](VERIFICACION-RENDIMIENTO-2026-11-25.md). the descripciones of trabajo previsto of the fases initial no representan the current status of the port.

## Fase 1 — entregada

result: checkout official fijado e intacto, arquitectura descrita, 44 plugins clasificados, tools inventariadas and diagnóstico reproducible.

files creados: `source-lock.json`, `scripts/{common,fetch-source,bootstrap-tools,audit-phase1}.ps1`, `android/preflight/`, documentation of this folder, `README.md`, `.gitignore` and `COPYING`. no se has modified no file original of OBS.

criterion of cierre: audit PASS, evidence of each bloqueo, commands registrados, tools ARM64 verificadas and none afirmación of APK/libobs funcional. the logs of failures esperados forman parte of the diagnóstico; no se silencian ni se cambian by messages of éxito.

## Fase 2 — build libobs real ARM64

the output minimum will be to library shared with the API públicas originales, scenes, mezcla and utilidades; **without reset of video ni renderizador fingido**. build no equivale to run. to check JNI of arranque/cierre podrá toñadirse as harness of diagnóstico, without interface of production; the scene visible empieza en the fase 3.

Orden concreto:

1. Fijar releases/commits/hashes reales of FFmpeg 8.x, jansson, SIMDe and Uthash and preparar sus scripts of build. Elegir shell of FFmpeg and check toolchain correspondiente before of instalarlo. Conservar all the logs and options. no use binarios obs-deps of escritorio.
2. Preparar to árbol of trabajo derivado of the checkout fijado, conservando `upstream/` limpio. apply to serie of parches en `patches/obs-studio/` with check of the commit and `git apply --check`; no copy to list recortada of sources as sustituto of the target original.
3. add selection Android explícita to the CMake original, compilando the target `libobs` and sus dependencies originales with C17/C++17. Mantener root source en the árbol OBS: several CMake use `CMAKE_SOURCE_DIR` for `deps/`, así that to simple `add_subdirectory` from other proyecto rompe those paths if no se adaptan.
4. Reutilizar POSIX compatible with changes localizados. Implementar paths sandbox, UUID safe, loader, hotkeys and monitoreo temporalmente no available with states honestos. no devolver éxito for functions that no exist.
5. Enlazar with `--no-undefined`; inspeccionar arquitectura, símbolos, SONAME, NEEDED and alineación 16 KB of **each** dependency. Unir to unique `libc++_shared.so` of the NDK if is necessary. Conservar the símbolos públicos OBS.
6. test of carga/arranque/cierre en Android or emulador ARM64 when exista harness. Mantener aparte the result of build and the of execution. create to scene only after of check if that path needs state chart inicializado; no forzar the API for aparentar to scene funcional.

### files exactos previstos for modify

paths relativas to the árbol OBS derivado. **Todavíto no modificados.**

| file | Modificación prevista |
| --- | --- |
| `CMakeLists.txt` | Rama Android; no invocar `cmake/windows/architecture.cmake` for Android; option explícita of core minimum that no toñada backend desktop, frontend, scripting ni test-input. the camino of escritorio conserva su behavior. |
| `cmake/common/osconfig.cmake` | select the destino Android before of the ramas by host. Asegurar that Android se conoce before of `bootstrap`: the script of configuration passá `-DCMAKE_SYSTEM_NAME=Android` junto to the toolchain official. |
| `cmake/android/compilerconfig.cmake` — new | Incluir políticas common C17/C++17, PIC and options Clang adecuadas without flags MSVC. |
| `cmake/android/defaults.cmake` — new | Prefijos of installation/staging, assets and paths Android; without CPack, XDG ni packages desktop. |
| `cmake/android/helpers.cmake` — new | Adaptar properties/export of targets and empaquetado; conservar names and metadatos compatibles with the cargador Android. |
| `libobs/CMakeLists.txt` | add rama `OS_ANDROID`, loader Android and selection of sources; conservar the lists originales of the engine and FFmpeg. Evitar SONAME versionado incompatible with empaquetado APK. |
| `libobs/cmake/os-android.cmake` — new | Pthreads Bionic, dl/m/log/android, utilidades POSIX compatibles and adaptadores Android; without X11/Wayland/LibUUID. |
| `libobs/obs-android.c` — new | Información of plataforma, localización of recursos and hotkeys of plataforma declaradas no available inicialmente. log explícitamente that limitación of the core minimum. |
| `libobs/obs-core-modules-loader-android.c` — new | Resolver modules and data dentro of the package/paths suministradas by the application; to the principio list empty of plugins, no carga simulada. |
| `libobs/util/platform-nix.c` | Guardas Android mínimas for UUID, paths and functions of escritorio; extraer only the operaciones necessary to file Android if eso reduce the parche. no duplicar toda the layer POSIX. |
| `libobs/util/platform-android.c` and cabecera — nuevos | paths privadas and of libraries proporcionadas by JNI, UUID v4 with entropíto safe and functions exclusivas Android. |
| `libobs/util/threading-posix.c`, `libobs/util/pipe-posix.c` | Reutilizar and parchear únicamente if the compilaciones reales muestran incompatibilidades. no se afirma that all sus símbolos fallen. no depender of `/bin/sh` for operaciones normales. |
| `libobs/cmake/obs-core-modules.cmake` and metadatos relacionados | Conservar the target and manifest of modules original; generate list minimum without enganchar plugins of escritorio. |

for the first build se can select `audio-monitoring/null/null-audio-monitoring.c` original: devuelve explícitamente indisponibilidad; AAudio se integrates posteriormente. Eso no deshabilita the mezclador. disable hotkeys globales is to limitación of plataforma documentada; the controles touch siguen siendo posibles.

### configuration of destino that deberá produce the script of fase 2

this is the contrato previsto, **no to command run ni funcional on the checkout current**. requires the parches, the dependencies and the árbol `out/src/obs-studio` that se createán en that fase. `OBS_ANDROID_CORE_ONLY` is to option new propuesta, no to option that upstream ya tenga.

```powershell
$sdkRoot = $env:ANDROID_SDK_ROOT
$nativePrefix = "$PWD/out/deps/arm64-v8a"
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe `
  -S .\out\src\obs-studio -B .\out\libobs-arm64 -G Ninja `
  "-DCMAKE_MAKE_PROGRAM=$sdkRoot/cmake/3.22.1/bin/ninja.exe" `
  "-DCMAKE_TOOLCHAIN_FILE=$sdkRoot/ndk/29.0.14206865/build/cmake/android.toolchain.cmake" `
  '-DCMAKE_SYSTEM_NAME=Android' '-DANDROID_ABI=arm64-v8a' `
  '-DANDROID_PLATFORM=android-29' '-DANDROID_STL=c++_shared' `
  "-DCMAKE_PREFIX_PATH=$nativePrefix" "-DCMAKE_FIND_ROOT_PATH=$nativePrefix" `
  '-DCMAKE_FIND_ROOT_PATH_MODE_PACKAGE=ONLY' `
  '-DCMAKE_FIND_ROOT_PATH_MODE_LIBRARY=ONLY' '-DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=ONLY' `
  '-DCMAKE_FIND_ROOT_PATH_MODE_PROGRAM=NEVER' '-DCMAKE_POSITION_INDEPENDENT_CODE=ON' `
  '-DCMAKE_BUILD_TYPE=RelWithDebInfo' '-DOBS_ANDROID_CORE_ONLY=ON' `
  '-DENABLE_FRONTEND=OFF' '-DENABLE_SCRIPTING=OFF' '-DENABLE_CORE_MODULES=OFF' `
  '-DOBS_VERSION_OVERRIDE=0.0.1-android-dev' '-DOBS_BUILD_NUMBER=1'
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe --build .\out\libobs-arm64 --target libobs --verbose
```

the script must block packages of the host and aislar `PKG_CONFIG_LIBDIR`/sysroot of FFmpeg, no only add to prefix. the versión `0.0.1-android-dev` must identificarse as derivación experimental and acompañarse of the commit original, without usarla as etiqueta official OBS. the failures nuevos of compilador/enlazador determinarán the parches next; no se hideán with símbolos of relleno.

criterion of cierre of fase 2: build reproducible of libobs original ARM64 and dependencies, símbolos complete and logs conservados. Documentar by separado if se logró carga/arranque en device. no pass to the renderizador with símbolos faltantes or without have verified the binario native.

## Fase 3 — EGL/GLES and scene visible

Adaptar `libobs-opengl/CMakeLists.txt`, `gl-subsystem.{c,h}`, `gl-shaderparser.c`, `gl-stagesurf.c`, `gl-texture2d.c` and `gl-helpers.c`; add `gl-android-egl.c`. Mantener efectos and compositor originales.

- Contexto EGL is 3.x and pbuffer/contexto persistent for supervivencia to changes of Activity. Superficies `ANativeWindow` for Preview/Program, referencias and destrucción en the thread correct.
- GLSL is 300/310 with qualifiers of precisión and equivalencias by capacidad, without sustituir ciegamente the cadena `#version`.
- Readback using FBO and `glReadPixels`, PBO/fences and `glMapBufferRange` when corresponda; no `glGetTexImage`.
- validate BGRA, sRGB, mezclas, clamp-to-border and formatos HDR by capacidades; use alternativas correctas or declarar to efecto no soportado.
- scene real with color e image, dos sources transformadas, crop/fundido and comparación Preview/Program. enable only the modules originales necessary for this test, although the catálogo complete llegue en fase 6.

Cierre: image compuesta by libobs en screen real, captures/results of comparación, resize, giro and recreación of Surface without screen negra persistent. Vulkan queda aplazado until this punto.

## Fase 4 — captures and audio

add modules OBS Android separados: Camera2 frontal/trasera with capacidades consultadas, AudioRecord for microphone/playback capture and MediaProjection for screen. configurations of resolution/FPS/enfoque/exposición/zoom only if the device the ofrece. CameraX can usarse as layer of ciclo of vida without sustituir the contrato of source OBS.

video: evaluar first frames asíncronos originales of OBS; integrate textura external OES and sincronización to the backend if reduce copias of forma medible. audio: alimentar `obs_source_output_audio` with timestamp monotónico and formato declarado; conservar volume/mute/medidores of the mezclador and probar resampling. Monitoreo AAudio/Oboe later with buffers and manejo of desconexión.

the [documentation MediaProjection](https://developer.android.com/media/grow/media-projection) exige consentimiento by session and reglas específicas for su token/service. the audio internal depende of permission, versión and política of the application emisora. no se captures contenido protegido eludiendo those restricciones.

Cierre: sources mezcladas dentro of the same scene, sincroníto medida, pérdida/revocación of permissions, change of camera and cierre of captures without fugas. measure microphone, audio internal and monitoreo by separado.

## Fase 5 — MediaCodec and RTMP/RTMPS

create encoder OBS MediaCodec for H.264/AAC; HEVC condicionado to capacidades of device and destino. integrate superficie EGL of the encoder with the modelo of entrega of frames OBS; convert codec-config and packages to the headers/extradata that the outputs OBS esperan, with PTS/DTS and keyframe correctos. Evitar readback CPU as path final if the GPU can write directamente en the Surface of the encoder.

Reutilizar `obs-outputs` and service custom: endpoint, key, bitrate, keyframes, resolution and FPS validados. Consultar soporte hardware and modes CBR/VBR, no interpretar disponibilidad of the name of códec as aceleración garantizada. Reconexión and límites of cola of packages; keys fuera of logs.

service foreground with the tipos and permissions aplicables to camera/microphone/screen, started from to flujo allowed. Android impone requisitos distintos according to tipo: [documentation official](https://developer.android.com/develop/background-work/services/fgs/service-types). Declarar tipos no garantiza execution ilimitada of cualquier transmission.

Cierre: receive to transmission real en to server RTMP and RTMPS of test, inspeccionar resolution/FPS/códecs/keyframes, sincroníto and reconexión after caída of network. Hardware confirmed by capacidades/runtime, without confundir connection TCP with streaming valid.

## Fase 6 — expand functions originales

scenes persistent, sources, transformaciones/recortes, filters of audio and GPU, images/text/medios and catálogo of transiciones. Reutilizar saved/carga of data OBS where exista; mapear properties to controles Android. validate efectos uno by uno. no prometer stinger funcional without decodificación and sincronización of medios.

Cierre: restauración of to collection real, settings retenidos, filters without distorsión and transiciones comprobadas en Program and output codificada.

## Fase 7 — UI touch of production

Kotlin/Compose with vistas of superficie and JNI tipado: scenes, sources, mezclador, Preview/Program, mode estudio, transiciones, settings and controles of transmission/recording available according to state. engine and recursos pertenecen to the service; UI se suscribe to señales/estadísticas.

Gestos calculados en coordenadas of canvas and aplicados to `obs_sceneitem_set_pos`, scales, crop and orden using API OBS. Serializar commands and gestionar referencias for no use sources destruidas. Evitar trabajo bloqueante en thread UI and callbacks JNI by each frame.

Cierre: edición by gestos verified en teléfono/tableta, rotation and vuelta from second plano preservando session and control real of the engine.

## Fase 8 — recording, SRT and estabilidad

MP4/other contenedores compatibles without depender of to helper of escritorio no empaquetado; evaluar the mux original of OBS before of create to adaptador adicional. SRT with libsrt and dependencies of the path selected, transmission/recording simultáneas compartiendo encoder when the contrato lo permita.

Persistencia of files using paths/FD and publicación with MediaStore/SAF according to destino. Métricas of memory, frames perdidos, colas, carga GPU/CPU, bateríto and state thermal; adaptación gradual of bitrate/FPS/resolution with límites of capacidades. tests largas, pérdida of network, Bluetooth/USB and fabricantes distintos.

Cierre: files reproducibles and recuperables after interrupción; recepción SRT real; simultaneidad and profiles térmicos medidos. no declarar optimización only by elegir to códec hardware.

## Fase 9 — APK and validation of entrega

Gradle/AGP/SDK fijados en versiones compatibles, ARM64, manifiesto and permissions mínimos by function, assets and all the libraries shared/notices included. Revisar alineación ELF and ZIP for [pages of 16 KB](https://developer.android.com/guide/practices/page-sizes), firmar and log hashes of artefactos.

Separar evidence: build; installation/arranque; interacción visual; camera/audio/screen; transmission real; recording; duration/temperature; recuperación. Probar en more of to fabricante and Android relevante. Entregar APK verificable more code correspondiente, parches, scripts and licenses; conservar the failures/limitaciones observados.

to APK instalable of diagnóstico en to fase temprana no sustituye this validation funcional final.
