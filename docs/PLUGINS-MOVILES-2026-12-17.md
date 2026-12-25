# plugins mobile and automation

the build ARM64 with `-WithMobilePlugins` includes the modules opcionales of OMT and Advanced Scene Switcher, and the modelo multilingüe of Whisper. En Flutter, pulsa the icono of rompecabezas of the barra of tools. the panel **plugins and automation** se applies to the session of the estudio local. to the volver to open the application the director queda apagado. the filters that se agregan to to source yes se guardan with that source.

## Controles

| function | Dónde and cómo utilizarla | Límites |
| --- | --- | --- |
| Director automatic | En Qt, **tools → Director automatic** opens the module Advanced Scene Switcher. En Flutter the director mobile alterna to and B with to interval of 3 to 3600 seconds. | the editor of macros original pertenece to the frontend Qt. the director mobile changes the programa to the aire incluso en mode Estudio. |
| Director by voice | selects dos microphones activos and the scene of each participante. | uses levels of the mezclador cuatro veces by second. Exige tres lecturas consecutivas with to diferencia minimum of 5 dB and waits 2,5 s between changes. the ruido and the música can activarlo. |
| MIDI | connects the controlador before of open the panel. selects to puerto and dos números MIDI distintos for to and B. | Admite Note On, Program Change and Control Change from 64. is to controlador native Android of dos scenes, without mapeo complete of acciones of escritorio. |
| captions | creates to source of text dedicada and déjala visible. En the filters of the microphone adds **LocalVocal · captions local** and selects the destino e idioma. | Adaptación of the filter of transcripción. uses text of OBS, without traducción, exportación of files or identificación of hablantes. Sobrescribe the text of the destino elegido. |
| Shader | En the filters of video, selects **filter Shader GPU → Shader custom**. test `float4(1.0 - src.rgb, src.a)`. | Admite to expresión of color en the sintaxis of efectos of OBS with `src`, `uv`, `elapsed_time` and `param_scale`. no imports files arbitrarios of the plugin of escritorio. if falla the build se mantiene the efecto previous during that session. |
| audio Monitor | adds **Monitor of audio** as filter of the source and elige the output and the volume. | AAudio solicita the device selected. Android can limitar paths simultáneas. Revisa the selection to the reconectar auriculares, ya that the ID can change. |
| OMT | adds the source OMT with the dirección of the emisor. for send, uses **tools → OMT Output Settings** en Qt. | requires to equipo compatible en the LAN. |
| SRTLA | En **tools of production → outputs**, elige **SRTLA** e introduce the host and the puerto of the receptor SRTLA v2. the receptor must reenviar to to server SRT. | experimental. Solicita Wi-Fi and data mobile while the output esté enables. can generate cargos. to sola path available equivale to to sola connection. to server SRT ordinario no entiende the cabeceras SRTLA. |
| Reconexión fast | enables the notice of disponibilidad of network en the panel of plugins. | Acorta the waits of recuperación of the emisores SRT and RIST. RTMP conserva the reconexión of libobs. never starts transmisiones detenidas manualmente. |
| screen negra | blocks the estudio and pulsa **screen negra**. Toca to vez for recuperar the controles. after uses the desbloqueo habitual. | Atenúto the ventana, suspende the preview local and hides the reloj. the screen remains encendida. Evita usarla if estás compartiendo the full screen of the teléfono. |
| notices térmicos | Actívalos from the panel of plugins. | Android shows notices to the upload the level of risk. the política of bitrate sigue siendo optional. |

## usage and calidad

the filter of voice carga the modelo only to the receive señto the sufficient. uses dos threads of inferencia, ventanas of tres seconds and to cola of to ventana pendiente. if the teléfono se atrasa, conserva the ventana more reciente. the mezclador no waits to the inferencia. the modelo se libera after 20 seconds without trabajo. are posibles errors of transcripción, text parcial and retraso. for delete the coste of inferencia, disables the destino of the filter or quítalo.

the application compila the shader to the change the expresión. the coste of each fotograma depende of the expresión. the monitor libera the flujo AAudio to the dejar of receive audio. the transporte SRTLA uses to unique codificador for ambos enlaces and reutiliza the búferes UDP. enable ambas radios can increase the usage and the temperature. these changes no garantizan to temperature concreta.

## build and tests

Prepara the dependencies of [OMT](../README.md) and [Advanced Scene Switcher](VERIFICACION-DIRECTOR-AUTOMATICO.md). the script of voice requires Git, curl, CMake, Ninja and the NDK of the proyecto. Descarga the modelo only en the PC of build and checks su SHA-256.

```powershell
./scripts/build-apk.ps1 -WithMobilePlugins -RegressionApp
./scripts/test-mobile-plugins.ps1
python scripts/check-mobile-plugins.py --serial SERIAL
```

the test Android requires the APK of regresión ya instalada and FFmpeg en the PC. uses to shows of voice of whisper.cpp. Se runs with the engine free and writes the result en `out/mobile-plugins/device-report.json`. the tests of escritorio use dos paths UDP local and messages MIDI sintéticos.

## verification of the 17 of diciembre of 2026

Se generaron dos APK of depuración ARM64 with signature verified and versión `0.7.0+7044acb2022f`. only se instaló `org.obsandroid.port.egmtest`. the application main conservó the versión `0.7.0+64795218c226`.

En the Samsung SM-S931B se registraron the input and output OMT and the filters of audio and captions. Se compiló to expresión of shader en the GPU. the test of LocalVocal convirtió to shows of voice inglesa of tres seconds en text of OBS. this test se realizó before of the of transmission. during the measurement of transmission the reconocimiento of voice was inactive.

passed the 15 tests of Flutter, the analysis of Dart and the tests of messages MIDI, decisión by levels and SRTLA with dos sockets local and retirada of to path. Quedan without check to controlador MIDI físico, distintas outputs of auriculares, conversación between dos personas, macros avanzadas en Qt en this versión, to receptor OMT external, SRTLA by dos redes físicas, reconexión to the change of operador and the visibilidad of the notices and of the screen negra en usage real.

### test of hide and recuperar to source web

the dos compilaciones of this table ya include the plugins. the setting final acorta the waits of the monitor after dejar of receive audio. the scene sintética changes the tamañor of the page, the hides and the shows other vez. Se recorded en MP4 and se enviaron dos outputs RTMP to to receptor local by USB.

| Indicador en 45 seconds | before of the setting of AAudio | Final |
| --- | ---: | ---: |
| build | a9040a67e5f6 | 7044acb2022f |
| CPU of the process main, 100 % by núcleo | 39,97 % | 39,64 % |
| GPU of the teléfono | 20,57 % | 13,01 % |
| Lecturas of GPU | 10 | 8 |
| PSS medio of the process main | 445,3 MB | 450,5 MB |
| Bateríto | 40,6 → 40,8 °C | 40,4 → 40,6 °C |
| mute of the monitor during the pauses | 2,12 s | 0,21 s |
| FPS mínimos of OBS | 30 | 30 |
| Cuadros perdidos by the destinos RTMP | 0 | 0 |

the mute se calculó with the diferencia of `starved_frames` of AAudio between the muestras 21 and 35 dividida by 48 000. measures mute generado by the monitor local during the pauses of the source. En ambas tests se verificaron transparency and reanudación and se decodificaron the tres files without errors. the duration received can be smaller that the ventana of the medidor by the arranque of the destinos. the GPU global depende of other applications and of the momento of muestreo. these tests no miden the potencia en vatios ni demuestran to improves thermal sostenida.

## sources technical

- [LocalVocal](https://github.com/royshil/obs-localvocal/tree/4905261e1d10f689c7d7cf26a46dab980ef7579d). Se adaptaron the identificador of the filter, the properties of destino e idioma and the write of captions to to source of text.
- [whisper.cpp 1.7.6](https://github.com/ggml-org/whisper.cpp/tree/a8d002cfd879315632a579e73f0148d06959de36) and [Whisper Tiny multilingüe Q5_1](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-tiny-q5_1.bin). licenses included en the package of voice.
- [Protocolo SRTLA of BELABOX](https://github.com/BELABOX/srtla/tree/37862da3d0c13b46956efd3f88877053293d97d6). implementation Android propia of the record, mantenimiento and distribution of packages between dos paths. no includes the software of the receptor.
