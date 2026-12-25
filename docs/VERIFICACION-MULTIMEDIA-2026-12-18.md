# OBS Android · tests multimedia of the 18 of diciembre of 2026

## changes local

- the parche `0050` reads the matriz of visualización of FFmpeg and admite 0°, 90°, 180° and 270°. the renderizador OES applies the giro to the muestrear the cropping of the GPU. the other paths use the rotation asíncrona of OBS. Se conserva the contexto of the source during the decodificación complete en cache.
- to vista auxiliar as the editor vertical can show the first fotograma of to file local with restart to the enable. no enables Programa ni starts the playback of the audio. if the vista abrió the file because se had closed to the quedar inactive, lo libera to the ocultarse. also se corrigieron the search en pauses and the processing of órdenes during the reposo.
- the parche `0051` conserva the alfa of WebM of 8 bits en the path native VP8/VP9 when FFmpeg no includes libvpx. the decodificador asocia the block adicional of transparency with the cuadro of color. the test física usó VP9.

## results en the Samsung SM-S931B

the variante temporal was `org.obsandroid.port.egmtest`. Se usaron medios sintéticos, data ficticios and direcciones of bucle local. Se retiraron the variante and the reenvíos ADB. the application main permaneció intacta during these tests. the [etapa next](HANDOFF-GEMINI-2026-12-18.md) includes the installation and the measurement of diez minutes.

| check | result |
|---|---|
| test multimedia final | 56 of 56 verificaciones correctas. Se leyeron pixels of the cuatro esquinas, dimensiones and states of the sources. |
| Vista 9:16 | scene of 180 × 320 to partir of video of 320 × 180 with matriz of rotation. Se verificaron the preview, the activación, the vuelta to preview and the cierre. |
| other paths | ByteBuffer, cache, reemplazo en reposo, pauses, salto, reanudación, corrección of color, croma and cropping. |
| WebM VP9 with indicador of stinger | the value of transparency leído passed of 255 to 127 on 255, equal to the file of referencia. Se probó the source, without run to transición complete. |
| inputs RTMP and RTSP | Ambos receptores mostraron the patrón H.264. the first intento of network intermitente coincidió with the bloqueo of the app aislada by Android App Standby. Se repitió with the variante enables. the latest pasada usó ADB inalámbrico after desconectarse the USB. |
| keyboard Flutter | the formulario local recibió nueve caracteres of user and diez of password. the keyboard siguió open and the fields conservaron sus values. |
| Paneles of Qt | Se creó LocalFlutter from Flutter and se abrió en Qt with the other panel available. the áreas comparadas of the formulario and the pestañas se mantuvieron idénticas to the start, stream and stop. without superposición observada. |
| streaming Qt | Receptor local H.264 of 1280 × 720. Se recibieron 246 cuadros en some 8,2 s, with separación maximum of 34 ms. the camera and the microphone were without permission. this pasada verifies the disposición and the arranque, with the lienzo negro previsto. |
| Verificaciones of the proyecto | 25 tests Flutter, analysis Dart limpio, 51 parches aplicados on the review fijada and 171 inputs of the manifiesto comprobadas. |

the tests of interface se realizaron before of the setting final of the path en cache. no se repitió the ensayo thermal of diez minutes ni se midieron savings adicionales. Quedan fuera of this test the matrices with reflejo or ángulo arbitrario, the cameras of network reales and the performance prolongado of WebM with alfa.

## playback

use to installation of regresión free en the device, with ADB, Python and FFmpeg en the PATH. the script no instala ni desinstala applications. for the tests of network, open to vez the variante of test if Android indica that is inactive. the script checks the package aislado and no reemplaza reenvíos existing.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
python scripts/verify-patch-manifest.py --local-source upstream/obs-studio --check-local-tree out/src/obs-studio
# Con las bibliotecas del árbol parcheado ya compiladas y sincronizadas
Push-Location android
.\gradlew.bat :app:assembleDebug -PegmRegressionApp=true
Pop-Location
$serial = Read-Host 'Transporte ADB del Samsung'
$dir = Join-Path out ('media-' + (Get-Date -Format yyyyMMdd-HHmmss))
python scripts/test-media-preview-device.py --serial $serial --out $dir --rtmp --rtsp
```

## files local

- evidence en `out/handoff-codex-20261218/`. the detail of results is en `trial-09/result.json`, `qt-layout.json`, `qt-rtmp.csv` and `login.log`.
- APK main of depuración ARM64 preparada en `out/artifacts/OBS-Android-Vertical-OES-Rotacion-20261218-arm64.apk`. the signature coincide with the APK OES previous. the libraries of Flutter, libobs and obs-ffmpeg coinciden with the of the latest variante of test.
- SHA-256 of the APK main `7DBC3DAF0C72C0897C9F2E6AC71D2682E77A22B28F603EA7F8FEF7DDB5123077`.
