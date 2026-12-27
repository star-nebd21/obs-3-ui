# OBS Android · tests multimedia of the 18 of diciembre of 2026

## changes local

- Patch `0050` reads FFmpeg's display matrix and supports 0°, 90°, 180°, and 270°. The OES renderer applies the rotation while sampling the GPU crop. Other paths use OBS's asynchronous rotation. The source context is preserved while the file is fully decoded into the cache.
- The auxiliary view used by the vertical editor can display the first frame of a local file, restarting it when enabled. It does not enable Program or start audio playback. If the view opened the file because it was closed while inactive, it releases the file when hidden. Search during pauses and command handling during idle were also corrected.
- Patch `0051` preserves 8-bit WebM alpha in the native VP8/VP9 path when FFmpeg does not include libvpx. The decoder associates the additional transparency plane with the color frame. The physical test used VP9.

## results en the Samsung SM-S931B

The temporary variant was `org.obsandroid.port.egmtest`. Synthetic media, a fictitious date, and local loopback endpoints were used. The test variant and ADB reverses were removed. The main application remained untouched during these tests. The [next stage](HANDOFF-GEMINI-2026-12-18.md) covers installation and the ten-minute measurement.

| check | result |
|---|---|
| Final multimedia test | 56 of 56 checks passed. Pixels in all four corners, dimensions, and source states were read. |
| 9:16 view | A 180 × 320 scene displayed a 320 × 180 video using the rotation matrix. The preview, activation, return to preview, and closing were verified. |
| Other paths | ByteBuffer, cache, replacement while idle, pauses, seeking, resumption, color correction, chroma key, and cropping. |
| WebM VP9 with Stinger flag | The measured transparency value changed from 255 to 127 of 255, matching the reference file. The source was tested without running a complete transition. |
| RTMP and RTSP inputs | Both receivers displayed the H.264 test pattern. The first intermittent network attempt coincided with Android App Standby blocking the isolated app. The test was repeated with the test variant enabled. The final run used wireless ADB after disconnecting USB. |
| Flutter keyboard | The local form received nine username characters and ten password characters. The keyboard stayed open and the fields retained their values. |
| Qt docks | `LocalFlutter` was created in Flutter and opened in Qt with the other available dock. The compared form areas and tabs remained identical during start, streaming, and stop. No overlap was observed. |
| Qt streaming | A local H.264 receiver at 1280 × 720 received 246 frames in about 8.2 seconds, with a maximum interval of 34 ms. Camera and microphone permissions were not granted. This run verified setup and startup with the expected black canvas. |
| Verificaciones of the proyecto | 25 tests Flutter, analysis Dart limpio, 51 parches aplicados on the review fijada and 171 inputs of the manifiesto comprobadas. |

The interface tests were run before the final cache-path setting. The ten-minute thermal test was not repeated, and no additional savings were measured. Matrices with reflection or arbitrary angles, real network cameras, and sustained WebM-with-alpha performance were outside the scope of this test.

## playback

Use a regression build already installed on the device, with ADB, Python, and FFmpeg on `PATH`. The script does not install or uninstall applications. For network tests, open the test variant once if Android reports that it is inactive. The script checks the isolated package and does not replace existing ADB reverse mappings.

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
- Main ARM64 debug APK prepared at `out/artifacts/OBS-Android-Vertical-OES-Rotacion-20261218-arm64.apk`. Its signature matches the previous OES APK. The Flutter, libobs, and obs-ffmpeg libraries match those in the latest test variant.
- SHA-256 of the APK main `7DBC3DAF0C72C0897C9F2E6AC71D2682E77A22B28F603EA7F8FEF7DDB5123077`.
