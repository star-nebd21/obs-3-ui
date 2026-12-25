# browser: captures GPU of VDO.Ninja — 24/11/2026

## Diagnóstico

En Samsung SM-S931B, Android API 37, the enlace configured ya era of visualización (`view`) and the page recibíto video. using depuración local of WebView se observaron `readyState=4`, playback enables, 1278×651 and 171 fotogramas decodificados, without error of the item video.

the implementation capturaba the page using `WebView.draw(Canvas(bitmap))`. Chromium documenta that the captures by software omite functions as video and WebGL and recomienda to ventana `Presentation` en to `VirtualDisplay` for captures of WebView: [documentation of Chromium](https://chromium.googlesource.com/chromium/src/+/refs/tags/108.0.5359.153/android_webview/docs/software_draw_deprecated.md).

the records also contenían failures DNS of some TURN/STUN. the recepción checked of video allows separar those messages of the failure of captures; no se cambiaron DNS, certificados ni the enlace of the user.

## changes

- `BrowserSourceManager.java` uses to display virtual private with to ventana WebView acelerada. no refleja the screen física ni requires MediaProjection.
- the consumidor `ImageReader` se drena en to thread of captures for mantener fluida the cola of the display.
- `PixelCopy` gets the superficie of the ventana of WebView before of that the compositor of the display aplaste the transparency. the pixels llegan to the mecanismo RGBA asíncrono ya existing of libobs.
- only there is to copies pendiente by source. copies of the bitmap and entrega to JNI se ejecutan fuera of the thread main. the buffers no se reciclan while to copies siga pendiente.
- En Interactuar, the copies uses the ventana of the diálogo and the rectángulo of WebView; to the close se restaura the ventana private. changes of tamañor recrean the superficies and the destrucción libera display, ventana and consumidor.
- Se registran códigos of errors of page/HTTP and lines of errors JavaScript. the nuevos messages of carga conservan únicamente the host and omiten parameters of URL.
- the properties explican the usage of the enlace `?view=...` and the necesidad of mantener active the emisor.

Referencia of the copies of ventanas: [PixelCopy of Android](https://developer.android.com/reference/android/view/PixelCopy).

## build e installation

> **note historical:** this informe logs the test initial on the backend WebView/PixelCopy before of the migración to GeckoView and of the enrutamiento víto `LauncherActivity` (`QtObsActivity` now has `android:exported="false"` and se opens from the app).

```powershell
& .\scripts\build-apk.ps1
adb -s '<serial ADB>' install -r android/app/build/outputs/apk/debug/app-debug.apk
adb -s '<serial ADB>' shell am start -W -n org.obsandroid.port/.LauncherActivity
```

- build: `BUILD SUCCESSFUL`; JNI and Java compilados.
- installation by ADB: `Success`; lanzamiento: `Status: ok`.
- Artefacto: `artifacts/browser-vdoninja/obs-android-browser-gpu-arm64-debug.apk`.
- SHA256: `A69E90E3B29EFF7D1F1A82614868C4783E3392DF0304C464D0135EC7DD1CC860`.
- the APK conserva the mejoras of Move and Stinger of this session. the installation se realizó with `-r`, without delete data.

## verification en device

- Ventana private created to 1280×720 and first fotograma GPU entregado to JNI.
- the same enlace real of VDO.Ninja volvió to receive video after restart. the captures física of the teléfono shows the contenido of video of the source browser dentro of the lienzo OBS, junto with the camera and the fondo existing.
- En to check later, the session seguíto enables, without error of the item video, with resolution of the emisor 1334×768 and 2920 fotogramas decodificados. the output of the source conserva su tamañor configured of 1280×720.
- no aparecieron `FATAL EXCEPTION` ni señales fatales of the process new during the check. the messages JavaScript initial of the page no impidieron the recepción ni the composición observada.
- no se inició recording ni transmission. these paths no quedan verificadas by the inspección of the lienzo.

evidence local en `out/browser-vdoninja-checks/`: state of page previous and later, `phone-gpu.png`, `final-runtime.log` and `apk-build.log`. the files privados with enlaces or images of the user no forman parte of the APK.

## Límites

the test controlada of alfa semitransparente and WebGL en the lienzo no se completó, by lo that no se declara validada. Tampoco se verificaron interacción with the page, changes of tamañor, suspensión prolongada, audio toward the mezclador OBS, several browsers simultaneous ni other devices. the audio of the source browser continues fuera of the scope of this change of captures of video.
