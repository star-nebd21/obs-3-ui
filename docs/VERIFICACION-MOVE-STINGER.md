# Move Transition and Stinger — 24/11/2026

## Move Transition

- Zoom and desplazamientos use the curva elegida. Back Out conserva su sobrepaso geométrico; opacity, cropping and orden of layers quedan acotados.
- the transiciones nuevas use Zoom + Fundido and 900 ms. the values explícitos guardados conservan su prioridad.
- the properties explican cómo share to source using **add existing**. the test allows elegir dos scenes by UUID, adjust su duration and consultar sources shared, salientes and entrantes with the mismas reglas of the renderizador.
- the test uses to clon private of the transición and conserva the scene of the Programa. the demostración includes to source shared that changes of posición and tamañor.
- Se recorren grupos and scenes anidadas without cropping ni filters, until 16 levels. the matrices padre se componen with the of sus hijos. the reconstrucción conserva scales no uniforme, rotation, espejo and cizallamiento.
- the contenedores with cropping or filters conservan su composición as to sola source. the mezclas special, filters of scene and lienzos of distinct tamañor use fundido of the composición complete.
- `obs_sceneitem_get_render_crop` expone the cropping efectivo, including the producido by **Recortar to the recuadro**, for mantener the geometríto during Move.
- Se uses mezcla premultiplicada and muestreo sRGB, siguiendo the composición normal of OBS. Su result visual en the device sigue pendiente.

## Stinger and formatos

- Stinger conserva the reproductor FFmpeg native. MOV and MP4 ya were en the filter original: se amplió the list and the selector Android now allows select videos although the proveedor no les asigne to MIME reconocido.
- Selector: MOV, MP4, M4V, MKV, WebM, AVI, TS, MTS, M2TS, MPG, MPEG, WMV, FLV, GIF, APNG and OGV, in addition of all the files. the extensión no garantiza that su códec sea compatible.
- En Android, the nuevas instancias prefieren decodificación by software for preservar alfa. MOV with **ProRes 4444**, **QuickTime Animation/QTRLE** or **PNG** is to option for transparency; ProRes 422 and MP4/H.264 suelen be opacos. WebM with alfa requires to decodificador adicional as libvpx, ausente en this build; no se afirma soporte of alfa WebM.
- the preview uses the settings recién editados incluso when the properties difieren the actualización until Aceptar. includes información of disponibilidad of the file and dimensiones decodificadas.
- Se protege the duration desconocida/negativa and the conteo of frames cero for that no produzcan divisiones inválidas ni duraciones enormes. also se corrige the propagación initial of the mode track matte.

## build

engine `libobs`, frontend Qt and module `obs-transitions`: compilados and enlazados for Android ARM64. the JNI also se compiló and enlazó with the API of cropping new.

```powershell
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe --build out/libobs-arm64 --target libobs obs-studio obs-transitions --parallel 6
& .\scripts\build-apk.ps1
```

Logs: `out/move-stinger-checks/native-build.log`, `native-build-final.log`, `jni-build.log` and `out/android/logs/assemble-debug.log`.

APK resultante: `artifacts/move-stinger/obs-android-move-stinger-arm64-debug.apk` (114.524.583 bytes).

- SHA256: `EAE97B7A650AA3E324E005D47B8810392B900BC46C7F394BC55FE95DE429828D`.
- signature of depuración verified by `apksigner`, esquema v2.
- ZIP íntegro; implementation Move, interface of test, API of cropping and ayuda Stinger presentes.
- the 29 libraries native are ARM64 with segmentos of carga alineados to 16 KB as minimum.
- evidence: `out/move-stinger-checks/apk-verification.json`.

## tests local

```powershell
& .\scripts\test-move-motion.ps1
python .\scripts\create-transition-test-media.py
```

- `MOVE_MOTION_PASS`: tests of the code of production for the cinco curvas, extremos and sobrepaso, application of curvas to Zoom/Deslizar, límites of opacity and reconstrucción of matrices with espejo/cizallamiento.
- Inventario of the module ARM64 FFmpeg: presentes the decodificadores H.264, HEVC, ProRes, QTRLE, VP8, VP9, PNG, FFV1 and GIF. evidence: `out/move-stinger-checks/packaged-decoder-inventory.log`.
- Se generaron seis files of to second en `out/move-stinger-checks/media/`: MOV Animation, MOV ProRes 4444, MP4 H.264, WebM VP9, MKV FFV1 and AVI PNG.
- the files se decodificaron en the **PC**. the cuatro files with alfa conservaron values 0 and 255 en the mitades transparente and opaca; the dos opacos devolvieron 255 en ambas. evidence: `media/fixtures.json`.
- the generación/decodificación of files of test en the PC and the inventario of decodificadores no verifican the playback ni the composición en Android.

## installation and check visual pendientes

`adb devices -l` and `adb mdns services` no detectaron teléfonos. no se instaló ni abrió this APK en to device, and no se verificó captures, recording or transmission with these transiciones.

when se conecte the teléfono:

1. Instalar the APK conservando the data of the app. open Move and probar the demostración to 900 ms with Suave, Lineal and Rebote.
2. Elegir dos scenes reales with to source shared, en posiciones and tamaños different. check that the list of coincidencias sea correct and that the Programa conserve su scene during the test.
3. Repetir with to grupo girado/escalado, to scene anidada, espejo, cropping manual and cropping to the recuadro. compare extremos of the transición with each scene original.
4. Probar semitransparencias, orden of layers and filters. check the fundido conservador for composiciones special.
5. create Stinger, elegir sucesivamente the seis files and use preview of transición. En the cuatro with alfa must verse the scene under the mitad izquierda. En MP4/WebM opacos must verse the video complete.
6. Probar punto of change by time and by frames, repetir several veces, cancel the properties and abrirlas of new. Elegir to file invalid for check the diagnóstico and the finalización of the change of scene.

## sources and playback of changes

- implementation Android: `android/app/src/main/cpp/android-move-transition.cpp` and `move-motion.h`.
- changes of the árbol OBS adaptado: `patches/obs-studio/0024-android-move-stinger.patch`, generado against the copies local previous to this task and verified with `git apply --check --reverse`.
- inputs afectadas updated en `android/source-manifest.json`.
- the modificaciones anteriores of the user se conservaron; the copies previous of the files intervenidos is en `out/move-stinger-checks/baseline/`. `upstream/obs-studio` permaneció limpio.
