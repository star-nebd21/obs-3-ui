# Continuación for Gemini · OBS Android en the Samsung

> **Plan initial.** the [informe for Gemini](HANDOFF-GEMINI-2026-12-18.md) contains the state later to this propuesta.

## Encargo for paste en Gemini

> Continuá the trabajo local of OBS Android en Windows. Leé this plan and revisá the árbol of trabajo complete, included the files nuevos without seguimiento. the prioridad is reduce the calentamiento with Flutter, the panel of browser open and the outputs horizontal and vertical simultáneas. Conservá the calidad of streaming, the vínculos, the keyboard and the compatibilidad with Qt. Empezá by compare the panel hidden and visible under condiciones equivalentes. Medí qué componente consumes recursos and probá to optimización by vez. Evaluá ARM NEON if the profile shows trabajo relevante of CPU en code native. Usá to installation aislada and receptores RTMP local. Preservá the installation, the scenes, the cuentas and the configuration of the user. no publiques ni subas the proyecto. Informá qué mediste, qué cambiaste and qué sigue pendiente.

## Punto of partida of the 18 of diciembre of 2026

- folder of trabajo en Windows: `%USERPROFILE%\Downloads\obs port`. Terminal PowerShell. Rama `main`, HEAD observado `ee11784665ef776506ae621c01c7c2f025d56c20`.
- **the trabajo reciente is en the disco.** to the preparar this plan had 91 inputs modificadas or nuevas before of add the document. to clon of the repositorio or to diff of files rastreados by yes solos omiten trabajo. Revisar `git status --short` and `git ls-files --others --exclude-standard`. Evitar `reset --hard`, `clean`, restauraciones masivas or reemplazar the directory.
- Samsung SM-S931B, ARM64. the application of usage diario is `org.obsandroid.port`, versión instalada to the cierre `0.7.0+9d967c5f09ed`. APK of referencia en `out/artifacts/OBS-Android-Estudio-Vertical-20261218-arm64.apk`, signed en mode debug. SHA-256 `8F3490F06A7804E438F594D695962B3389A46B4B9EC7AA1CF2DBD7E00BA6A1E8`.
- the test usó `org.obsandroid.port.egmtest` with telemetríto temporal. Se retiraron that installation and the dos reenvíos of puertos. Se verificaron without changes the 44 files originales of scenes, profiles and preferencias. no asumir that the APK of the folder of build genérica sea the main. check always the identificador.

## Qué ya funciona and must conservarse

1. **Flutter → vertical**, junto to charts. scenes independent 9:16, copy Programa, duplicar, edit layers, perspectiva 3D, vínculos by scene and controles of output. the posición, the cropping and the visibilidad are propios of the layer. the properties of to source reutilizada se comparten. En mode Estudio the output vertical sigue to Programa to the make the transición.
2. **Intercambio with Qt.** Se abrió en Qt to collection edited en Flutter and se comprobó the encuadre vertical. Se trabajó also en the keyboard of the panel, the paneles custom creados from Flutter and the disposición of Qt to the empezar to stream. Repetir those tests after tocar the browser or the ciclo of vida of the vistas.
3. **test of vínculos.** Seis changes of seis correctos. Rojo horizontal → azul vertical and verde horizontal → amarillo vertical. Dos señales RTMP of 1280 × 720 and 720 × 1280 to 30 FPS with fundido. the files empezaron to tiempos distintos, by lo that the comparación by yes sola no measures the latency absoluta.
4. **validation previous.** 23 tests Flutter correctas and analysis of Dart limpio. the test native aislada verificó copies, aislamiento of layers, previous frente to Programa, mantener or seguir, orden, changes of name and recarga of collection.

## Referencia thermal real

Se midieron 600 seconds with to copies of the profile and the collection of the user. the scenes vinculadas activas reproducían videos local en bucle. Se mantuvo visible the page of start of session of Facebook, without copy credentials ni start session. Dos receptores FFmpeg local by USB registraron marcas of time and contadores. no se conservaron the videos ni the audio of this test.

| Medida | start | to the minute 10 | Variación |
|---|---:|---:|---:|
| Bateríto of Android | 36,9 °C | 40,0 °C | +3,1 °C |
| Superficie, sensor SKIN | 38,0 °C | 40,6 °C | +2,6 °C |
| Procesador, sensor AP | 43,0 °C | 48,1 °C | +5,1 °C |

| output | configuration | Cuadros recibidos en 600 s | greater interval | Descartados by OBS |
|---|---|---:|---:|---:|
| horizontal | 1920 × 1080, 30 FPS, 6000 kbps | 18.000 | 34 ms | 0 |
| vertical | 720 × 1280, 30 FPS, 3500 kbps | 18.000 | 34 ms | 0 |

- Renderizado medio of 6,52 ms. Cero cuadros with retraso of renderizado and cero omitidos en the codificación main. the level thermal of Android passed of 0 to 1, leve, cerca of 6 min 58 s. the panel and the dos outputs estuvieron activos en the 300 muestras of OBS.
- during the seconds adicionales of cierre, the latest lectura with streaming enables was of 40,2 °C of bateríto, 41,0 °C of superficie and 48,4 °C of procesador. Separar those data of the first 600 s.
- **Límite of the comparación.** the Samsung was cargando by USB and the application original, ya open, siguió consumiendo CPU en second plano. the panel mostraba to formulario static. toún falta aislar cuánto calor adds the browser and probar to page with movimiento or chat. the cadencia of output tampoco demuestra that each cuadro of origen sea distinct.

## Próxima session, en orden

### 1. play the measurement of forma safe

- check the device with `adb devices -l`. USB and depuración inalámbrica can show the same Samsung dos veces. Elegir to only transporte with `adb -s`. check if the user is emitiendo or grabando before of use the screen. no close the application main to the fuerza.
- create to variante of test with `-RegressionApp -WithMobilePlugins`. confirm that the identificador is exactamente `org.obsandroid.port.egmtest`. no instalar on the app main ni delete data. if ya exists to variante of test ajena, preservarla.
- Reutilizar the profile and the medios autorizados en to copies private. Adaptar en the copies the paths internas to the package of test. no copy sessions of the browser, cookies, passwords, keys of streaming or tokens. Sustituir the service main and the output vertical by destinos local and disable cualquier other destino en the copies before of abrirla. verify the dos direcciones en the interface.
- the test previous usó `rtmp://127.0.0.1:19743/live` and `rtmp://127.0.0.1:19744/live` with keys ficticias `horizontal` and `vertical`. use puertos libres, escuchas exclusivas en 127.0.0.1 and `adb reverse --no-rebind`. for recoger tiempos without record the contenido, use FFmpeg with `-listen 1`, `-map 0:v:0 -c:v copy -an -f framecrc`. read the base temporal of the encabezado of each receptor.
- **first task technical.** convert the muestreo previous en to test reproducible and optional for the variante aislada. the instrumentación temporal of `FlutterStudioActivity.java` se retiró to the terminar. Aprovechar the métricas existing of `flutterGetStateCompact()` and the objeto `vertical.stats` of `flutterGetMultistream()`. log only números and states, never the JSON complete of configuration. the scripts existing of performance sirven as base and require adaptación for dos outputs and the panel visible.
- each 2 s recoger FPS, time medio of render, cuadros procesados, retrasados, omitidos and descartados, reconexiones, visibilidad of the panel and contadores of the dos outputs. each 5 s tomar bateríto with `dumpsys battery` and SKIN, AP and state thermal of `dumpsys thermalservice`. use the section current of the HAL, evitando the lecturas en cache. synchronize with the time monotónico of the teléfono. stop the test if Android indica level severo or superior.

### 2. Aislar the costo of the browser

| Ensayo | Mantener ambas outputs activas | Pregunta |
|---|---|---|
| to | Panel hidden, mismas scenes en bucle | ¿Cuánto consumes the resto of OBS? |
| B | Panel visible with the same formulario of Facebook | ¿Qué adds the page static? |
| C | Panel visible with chat or movimiento sintético local | ¿Qué changes to the update the contenido? |
| D | Repetir the caso more costoso with to unique change of code | ¿there is to improves repetible without perder functions? |

make rondas of 10 minutes. Mantener brightness, orientación, tamañor of panel, temperature ambiente, carga USB, other applications and profile of output comparables. Dejar enfriar between rondas, procurando temperaturas initial to less of 0,5 °C between yes. Alternar the orden to/B and B/to. log by separado the process main, the processes Gecko and the installation original. if the application original is inactive to the comenzar, dejarla closed during the rondas.

### 3. optimize the componente that indiquen the data

- if pesa the panel hidden, revisar visibilidad, temporizadores, sessions of Gecko and reanudación. confirm that hide the vista no cuts services of chat necessary. if pesa the formulario static, search repintados and changes of tamañor redundantes. Probar that the keyboard conserve the foco to the write user and password ficticios.
- if the costo also aparece en to, separar decodificación of video, previsualizaciones, composición 9:16 and codificación simultaneous. Revisar in addition the usage of the instancia en second plano and su suspensión en reposo.
- for **ARM NEON**, ya there is code en `android-alpha.cpp` and `android-audio-simd.cpp`. the test of transparency previous midió to operación concreta. check first that the path costosa realmente passes by that code. if corresponde, compare the path scale and SIMD with the mismos data, validate pixels, anchos impares, rows with relleno and measure other vez the transmission complete.
- Proteger the resolution, the FPS and the bitrate of streaming. no aceptar to saving conseguido to costa of to output congelada, vínculos rotos or to browser inutilizable.

### 4. check and entregar

1. compare the aumento and the peak of temperature of bateríto and superficie, the time until the notice thermal, the FPS by minute, the intervalos and the contadores of OBS. Exigir results repetibles before of atribuir saving to the change.
2. Repetir the test of seis changes of scene, the mode Estudio, the write with keyboard and the apertura of the paneles en Qt. Revisar the arranque of the transmission en Qt by posibles desplazamientos.
3. stop the outputs. Retirar únicamente the reenvíos and the installation temporal creados for the test. compare localmente the huellas of scenes, profiles and preferencias of the installation original, without divulgar sus contenidos.
4. Entregar to summary before/after, tests pendientes, paths of files and APK of test if se compiló. Conservar the APK of referencia. no publicar ni update the installation main without that lo pida the user.

## Mapa of the code

| Área | files from the raíz |
|---|---|
| Flutter | `flutter_ui/lib/main.dart`, `services/obs_bridge.dart` and `widgets/{vertical_studio,vertical_editor,studio_sheets,touch_crop_editor}.dart` under `flutter_ui/lib/` |
| Android Java | En `android/app/src/main/java/org/obsandroid/port/`, revisar `FlutterStudioActivity.java`, `CustomBrowserDockManager.java`, `BrowserSourceManager.java`, `BrowserFrameGate.java`, `CaptureService.java` and `ThermalController.java`. Distinguir the panel of browser of to source web en scene. |
| engine | En `android/app/src/main/cpp/`, revisar `obs-flutter-vertical.cpp` and su cabecera, `obs-flutter-engine.cpp`, `obs-flutter-studio-ops.cpp`, `android-multistream.cpp` and `CMakeLists.txt`. |
| Qt | `patches/obs-studio/0047-android-flutter-browser-docks-and-stream-layout.patch` and `android/source-manifest.json`. the árbol `out/src/obs-studio` is generado. Mantener reproducibles the changes using the parches. |
| tests | `flutter_ui/test/vertical_studio_test.dart`, `flutter_ui/test/vertical_browser_test.dart`, `android/app/src/debug/cpp/egm-regression.cpp`, `scripts/test-egm-device.ps1`, `scripts/mobile_telemetry.py`, `scripts/test-performance-device.py`. |
| documentation | `docs/ESTUDIO-VERTICAL-2026-12-04.md`, `docs/REPOSO-ECO-ADB.md`, `docs/NEON-LOCAL-2026-12-15.md`, `docs/REPOSO-Y-NEON-2026-12-15.md`. |

## commands of partida en PowerShell

```powershell
# Ejecutar desde la raíz del repositorio.
git status --short --branch
git ls-files --others --exclude-standard
git diff --check
adb devices -l
Push-Location flutter_ui
try {
    dart analyze lib test
    flutter test --no-pub -r expanded
} finally {
    Pop-Location
}
& ./scripts/build-apk.ps1 -RegressionApp -WithMobilePlugins
$meta = Get-Content -Raw android/app/build/outputs/apk/debug/output-metadata.json | ConvertFrom-Json
if ($meta.applicationId -ne 'org.obsandroid.port.egmtest') { throw 'Paquete incorrecto' }
$meta.elements | Select-Object versionName, outputFile
```

if se modifican the parches of Qt, verify the serie with `python scripts/verify-patch-manifest.py --check-local-tree out/src/obs-studio`. Revisar before the dependencies local and the permissions of usage of the componentes included en the build.

## evidence local

- `out/thermal-local-20261218/Informe-Samsung.html` and `Por-minuto.csv` contain the curva and the results. En that folder are also `thermal.csv`, `obs.jsonl`, `cpu.csv`, `horizontal.csv` and `vertical.csv`. the dos latest are records of FFmpeg en formato framecrc.
- `out/vertical-local-20261218/simultanea/measures.json` and `out/vertical-local-20261218/Samsung-escenas-vinculadas.mp4` documentan the test independent with colors sintéticos.
- the package of traspaso contains the plan, the informe, the data by minute and the measurements sintéticas. the code source remains en the equipo of the user. if Gemini trabaja fuera of the equipo, use the files necessary of the árbol local with authorization of the user and excluir secretos, medios personales and binarios privados.
