# captures web and usage en Samsung

16 of diciembre of 2026 · Galaxy S25 SM-S931B · Android 17 · Flutter · APK of depuración ARM64.

the versión of test `0.7.0+6e8c288fdc8e` se instaló en `org.obsandroid.port.egmtest`. the application habitual conserva the versión `0.7.0+64795218c226`. the dos APK generadas are en `out/artifacts`, with names `OBS-Android-Web-Eficiente-Pruebas-20261216.apk` and `OBS-Android-Web-Eficiente-20261216.apk`.

## changes

- Firefox evita start by adelantado to process of contenido empty. the sessions of the paneles ocultos se mantienen available.
- En Android 14 or later, the captures by HardwareBuffer pide 30 Hz for sources web with FPS that dividen 30 exactamente. Se exclude the avatares and the solicitudes of 24 or 60 FPS. if the first image no llega, se retries with the refresco of the system and after with PixelCopy, without recargar the URL.
- the captures uses notices of image available and reutiliza objetos of PixelCopy. the app updates the número of sources visibles when changes su state. to the hide to source with pauses enabled, libera the screen virtual and the importaciones EGL of the lector retirado.
- the engine conserva the sincronización GPU and evita consultas repetidas of extensiones and to bloqueo of renderizado innecesario. Flutter suspende consultas and captures of interface when deja of estar visible.
- the output conserva resolution, FPS, bitrate and audio configurados. En level thermal 2, fuera of Eco and without camera USB, the preview local se limita to 12 FPS to the interactuar and 8 FPS en mode monitor. En those condiciones, to unique source web by hardware configured to 30 FPS with screen virtual of 30 Hz can conservar the 30 FPS while no se active the alerta predictiva. Se conservan the límites of reposo, of calor intenso and of the demás sources. the interval efectivo of each source se logs en `browser_work`.

## method

each ronda of 95 seconds uses the estudio open, to page local with animación, transparency and tono, recording MP4 and dos destinos RTMP local by USB. the test stops the first destino before that the second. FFmpeg decodifica the tres files. the analysis of movimiento sigue the posición vertical of the marcador verde en the first 90 seconds of the second destino, to 1280 × 720 and 30 FPS. Exige that aparezca en each cuadro and that avance en to the less the 99 % of the intervalos esperados.

Se suma the PSS of the processes of the package each diez seconds of the 10 to the 90. Se calcula the usage of CPU to partir of the incrementos of time of those mismos processes en ocho intervalos. the 100 % equivale to to núcleo. the GPU corresponde to todo the teléfono, with lecturas between the seconds 11 and 90. the temperaturas are of bateríto en the muestras 1 and 90 of the app. the level thermal lo aporta Android. the carga by USB and other applications can afectar the values.

## measurements

| Indicador | profiles | Optimización initial |
| --- | ---: | ---: |
| Versión 0.7.0 | `2195b172b626` | `15688231c3a9` |
| processes | 7 | 6 |
| PSS conjunto | 876,8 MiB | 840,7 MiB |
| CPU conjunta | 97,87 % | 97,67 % |
| GPU of the teléfono | 37,76 % | 35,44 % |
| Renderizado medio | 0,892 ms | 0,873 ms |
| Bateríto | 40,6 → 40,6 °C | 40,6 → 40,6 °C |
| level thermal maximum | 1 | 1 |
| changes of posición | 2699 of 2699 | 2699 of 2699 |
| Cuadros perdidos by RTMP | 0 | 0 |

the first comparación indica 36,1 MiB less of PSS conjunto and 2,32 puntos less of GPU global. the CPU apenas varió. the PSS of the process main by yes only subió of 422,5 to 432,4 MiB. the diferencia of the conjunto se concentra en processes web. the termómetro of Android before of open the scene marcaba 40,6 and 39,9 °C, respectivamente. these rondas cortas no demuestran saving thermal sostenido.

to replay with the build initial detectó to arranque without image web. the build intermedia `e0ce3ca5c335` incorporó the recuperación descrita arriba. En dos rondas with level thermal 2 se recibieron audio and video to 30 FPS without pérdidas RTMP, but the límite of 24 FPS produjo 2159 and 2125 changes of posición en 2699 intervalos. En the first only se midió the conjunto of processes of the second 70 to the 90. En the second faltó the marcador en 34 fotogramas of the arranque. the setting of preview of the build final responde to these results.

## setting final with level thermal 2

| Indicador | before of the setting | APK instalada |
| --- | ---: | ---: |
| Versión 0.7.0 | `e0ce3ca5c335` | `6e8c288fdc8e` |
| Ronda of the file ZIP | repeticion | fluida |
| PSS conjunto | 845,8 MiB | 801,8 MiB |
| CPU conjunta | 100,88 % | 91,45 % |
| GPU of the teléfono | 39,26 % | 31,75 % |
| Renderizado medio | 0,855 ms | 0,842 ms |
| Bateríto, muestras 1 and 90 of the app | 41,1 → 41,1 °C | 41,1 → 42,2 °C |
| Bateríto, first and latest lectura external | 41,7 → 41,7 °C | 42,0 → 42,3 °C |
| Movimiento of the second 5 to the 90 | 2039 of 2549 | 2543 of 2549 |
| Cuadros perdidos by RTMP | 0 | 0 |

to the start the scene and the transmission juntas, en the APK instalada faltó the marcador en 51 of the 2700 cuadros initial analizados. the control estricto of movimiento failed. from the second 5 estuvo presente en the 2550 cuadros, with seis intervalos without change and to pauses maximum of 67 ms. for directos conviene open the scene and verify that the page ya esté visible before of stream.

the bateríto alcanzó 42,5 °C according to the muestreo external. the lecturas of the app can have retraso by the cache. no se must interpretar the reducción of CPU, GPU or PSS of to sola ronda as to garantíto of smaller temperature. the setting se probó with the teléfono more caliente that en the comparación initial, with actividad of other applications and without disable the protección thermal of the system.

## Comprobaciones adicionales of the APK instalada

En the test of 45 seconds of the 16 of diciembre, the captures se detuvo while the source estuvo hides. to the mostrarla, the first intento no entregó image. the recuperación automatic recreó the screen with the frequency of the system to 60 Hz and volvió to entregar images by hardware. the test confirmó the escalado, the pixels transparentes and semitransparentes, the audio, and the ausencia of errors of exportación or esperas agotadas. with the refresco of respaldo and level thermal 2 vuelve to apply the límite web of 24 FPS.

the 17 of diciembre se repitió the test of 95 seconds with the same APK from arranque en fríor. En the first 90 seconds of the second destino RTMP, the 2700 cuadros mostraron the marcador and the 2699 intervalos mostraron movimiento. the recording and the dos destinos superaron the decodificación complete. the dos destinos informaron cero pérdidas.

| Indicador | profiles, 16 dic. | Instalada, 17 dic. |
| --- | ---: | ---: |
| folder of the ZIP | profiles | fria |
| processes | 7 | 6 |
| CPU conjunta | 97,87 % | 91,73 % |
| GPU global | 37,76 % | 32,91 % |
| PSS conjunto | 876,8 MiB | 820,4 MiB |
| Renderizado medio | 0,892 ms | 0,834 ms |
| Bateríto of the app, muestras 1 and 90 | 40,6 → 40,6 °C | 35,9 → 37,2 °C |
| level thermal maximum | 1 | 0 |
| Movimiento | 2699 of 2699 | 2699 of 2699 |

the new ronda empezó with the bateríto 4,7 °C more fríto and to brightness of 206 frente to 202 en the scales of the device. the record external of the ronda new passed of 35,9 to 37,4 °C and llegó to 37,9 °C. these diferencias impiden atribuir the change of temperature to the code. the comparación is descriptiva and no sustituye to test of 30 minutes by versión with start thermal equivalente.

the first test with the estudio ya open quedó interrumpida the 16 of diciembre and se excluyó. Se repitió the 17 during 35 seconds (`abierta2`). the second destino RTMP recibió 34,03 seconds to 30,03 FPS, without pérdidas notificadas ni errors of decodificación. the ventana of 35 seconds quedó incomplete. En the 34 seconds enteros available aparecieron 1020 of 1020 marcadores, with 1011 changes en 1019 intervalos. the MP4 local duró 35,83 seconds.

En the ZIP, the folders `optimizada` and `final` corresponden to compilaciones intermedias, `recuperacion` contains the test of hide and show, and `fluida`, `fria` and `abierta2` are rondas of the versión instalada. the SHA-256 of the APK of tests is `f1170e4a09fb74b26885f0c3850630e323370a4a63d53bf519659eb1b079ea9b`.

## playback

with the estudio of tests open and the [requisitos of measurement](PERFILES-MOVILES-2026-12-16.md) instalados, sustituye SERIAL by the device and path by the directory that imprime the first test.

```powershell
python scripts/test-performance-device.py --serial SERIAL --package org.obsandroid.port.egmtest --mode smoke --seconds 95 --keep-studio --host-decode --telemetry
python scripts/check-browser-motion.py RUTA
python scripts/test-performance-device.py --serial SERIAL --package org.obsandroid.port.egmtest --mode adaptive --seconds 45 --keep-studio --host-decode --telemetry
```

the script of device logs the process main. the file of measurements includes aparte the CSV of the conjunto of processes and of the movimiento. the results corresponden to this scene sintética. to camera, to juego or to server public can change the usage.
