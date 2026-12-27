# Web capture and usage on Samsung

December 16, 2026 · Galaxy S25 SM-S931B · Android 17 · Flutter · ARM64 debug APK.

Test version `0.7.0+6e8c288fdc8e` was installed in `org.obsandroid.port.egmtest`. The regular app remains on version `0.7.0+64795218c226`. Both APKs were generated in `out/artifacts`, named `OBS-Android-Web-Eficiente-Pruebas-20261216.apk` and `OBS-Android-Web-Eficiente-20261216.apk`.

## Changes

- Firefox no longer starts the contained process in advance when it is empty. Sessions for hidden docks remain available.
- On Android 14 and later, HardwareBuffer capture requests 30 Hz for web sources whose FPS divides evenly into 30. Avatars and applications running at 24 or 60 FPS are excluded. If the first image does not arrive, capture retries at the system refresh rate and then with PixelCopy, without reloading the URL.
- Capture uses image-available notifications and reuses PixelCopy objects. The app updates the count of visible sources when their state changes. When a source with pause enabled is hidden, it releases the virtual display and EGL imports for the reader that was removed.
- The engine preserves GPU synchronization and avoids repeated extension checks and unnecessary render blocking. Flutter suspends interface operations and capture when it is no longer visible.
- Configured output resolution, FPS, bitrate, and audio are preserved. At thermal level 2, on battery and without a USB camera, the local preview is limited to 12 FPS during interaction and 8 FPS in monitor mode. Under those conditions, a single web source configured for 30 FPS with a 30 Hz virtual display can maintain 30 FPS until the predictive alert is triggered. Idle, severe-heat, and other-source limits remain in effect. The effective interval for each source is logged in `browser_work`.

## Method

Each 95-second run used the studio with a local page containing animation, transparency, and audio, MP4 recording, and two RTMP destinations over USB. The test stopped the first destination before starting the second. FFmpeg decoded all three files. Motion analysis tracked the green marker's vertical position during the first 90 seconds of the second destination at 1280 × 720 and 30 FPS. The marker had to appear in every frame and advance in at least 99 % of the expected intervals.

Package process PSS was sampled every five seconds from second 10 through second 90. CPU usage was calculated from increases in those same processes' CPU time across eight intervals. 100 % is equivalent to one core. GPU usage covers the whole phone, with readings from seconds 11 through 90. Battery temperature was sampled at app seconds 1 and 90. Android supplied the thermal level. USB uploads and other applications may affect the measurements.

## Measurements

| Metric | Baseline profiles | Initial optimization |
| --- | ---: | ---: |
| Version 0.7.0 | *`2195b172b626` | *`15688231c3a9` |
| processes | 7 | 6 |
| PSS conjunto | 876,8 MiB | 840,7 MiB |
| CPU conjunta | 97,87 % | 97,67 % |
| GPU of the Telephone | 37,76 % | 35,44 % |
| Renderizado medio | 0,892 ms | 0,873 ms |
| Bateríto | 40,6 → 40,6 °C | 40,6 → 40,6 °C |
| level thermal maximum | 1 | 1 |
| changes of Position | 2699 of 2699 | 2699 of 2699 |
| Cuadros perdidos by RTMP | 0 | 0 |

The first comparison shows 36,1 MiB less combined PSS and 2,32 percentage points less global GPU usage. CPU usage changed little. The main process's PSS alone increased from 422,5 to 432,4 MiB; the difference in the total was concentrated in web processes. Before opening the scene, the Android temperature readings were 40,6 and 39,9 °C, respectively. These short runs do not demonstrate sustained thermal savings.

Repeating the test with the initial build exposed a startup without a web image. The intermediate build `e0ce3ca5c335` added the recovery described above. In two runs at thermal level 2, audio and video were received at 30 FPS without RTMP losses, but the 24 FPS limit produced 2159 and 2125 position changes across 2699 intervals. In the first run, combined process usage was measured only from seconds 70 to 90. In the second, the marker was missing from 34 startup frames. The final build's preview setting addresses these results.

## Final setting at thermal level 2

| Metric | Before the change | Installed APK |
| --- | ---: | ---: |
| Version 0.7.0 | *`e0ce3ca5c335` | *`6e8c288fdc8e` |
| Ronda of the file ZIP | repeticion | fluida |
| PSS conjunto | 845,8 MiB | 801,8 MiB |
| CPU conjunta | 100,88 % | 91,45 % |
| GPU of the Telephone | 39,26 % | 31,75 % |
| Renderizado medio | 0,855 ms | 0,842 ms |
| App battery temperature, samples 1 and 90 | 41,1 → 41,1 °C | 41,1 → 42,2 °C |
| External battery temperature, first and last readings | 41,7 → 41,7 °C | 42,0 → 42,3 °C |
| Movimiento of the second 5 to the 90 | 2039 of 2549 | 2543 of 2549 |
| Cuadros perdidos by RTMP | 0 | 0 |

When the scene and stream were started together, the installed APK initially missed the marker in 51 of the 2700 analyzed frames. The strict motion check failed. From second 5 onward, the marker appeared in all 2550 frames, with six intervals without movement and a maximum pause of 67 ms. For live use, open the scene and verify that the page is visible before streaming.

Battery temperature reached 42,5 °C according to external sampling. App readings may lag because of caching. A reduction in CPU, GPU, or PSS in a single run must not be interpreted as a guarantee of lower temperature. The setting was tested with the phone already warmer than during the initial comparison, with other apps active, and without disabling the system's thermal protection.

## Additional checks of the installed APK

In the 45-second test on December 16, capture stopped while the source was hidden. When shown again, the first attempt produced no image. Automatic recovery recreated the display at the system's 60 Hz refresh rate and resumed hardware image delivery. The test verified scaling, transparent and semitransparent pixels, audio, and the absence of export errors or exhausted waits. With the default refresh rate and thermal level 2, the 24 FPS web limit was applied again.

On December 17, the 95-second test was repeated with the same APK, starting from a cool state. During the first 90 seconds of the second RTMP destination, all 2700 frames showed the marker and 2699 intervals showed movement. The recording and both destinations decoded completely. Both destinations reported zero losses.

| Metric | Baseline profiles, Dec. 16 | Installed, Dec. 17 |
| --- | ---: | ---: |
| folder of the ZIP | profiles | fria |
| processes | 7 | 6 |
| CPU conjunta | 97,87 % | 91,73 % |
| GPU global | 37,76 % | 32,91 % |
| PSS conjunto | 876,8 MiB | 820,4 MiB |
| Renderizado medio | 0,892 ms | 0,834 ms |
| App battery temperature, samples 1 and 90 | 40,6 → 40,6 °C | 35,9 → 37,2 °C |
| level thermal maximum | 1 | 0 |
| Movimiento | 2699 of 2699 | 2699 of 2699 |

The new run began with the battery 4,7 °C cooler and brightness at 206 rather than 202 on the device scale. The external log for the new run went from 35,9 to 37,4 °C and peaked at 37,9 °C. These differences prevent attributing the temperature change to the code. The comparison is descriptive and does not replace a 30-minute, per-version test with equivalent starting thermal conditions.

The first test with the studio already open was interrupted on December 16 and excluded. It was repeated on December 17 for 35 seconds (`abierta2`). The second RTMP destination received 34,03 seconds at 30,03 FPS, with no reported losses or decoding errors. The 35-second window remained incomplete. In the 34 complete seconds available, all 1020 of 1020 markers appeared, with 1011 changes across 1019 intervals. The local MP4 lasted 35,83 seconds.

In the ZIP, the `optimizada` and `final` folders contain intermediate builds, `recuperacion` contains the hide/show test, and `fluida`, `fria`, and `abierta2` are runs of the installed version. The test APK's SHA-256 is `f1170e4a09fb74b26885f0c3850630e323370a4a63d53bf519659eb1b079ea9b`.

## Reproduction

With the test studio open and the [measurement requirements](PERFILES-MOVILES-2026-12-16.md) installed, replace SERIAL with the device identifier and RUTA with the directory printed by the first test.

```powershell
python scripts/test-performance-device.py --serial SERIAL --package org.obsandroid.port.egmtest --mode smoke --seconds 95 --keep-studio --host-decode --telemetry
python scripts/check-browser-motion.py RUTA
python scripts/test-performance-device.py --serial SERIAL --package org.obsandroid.port.egmtest --mode adaptive --seconds 45 --keep-studio --host-decode --telemetry
```

The device script logs the main process. The measurement file includes CSVs for combined process usage and motion. Results are for this synthetic scene; a camera, game, or public server may change resource usage.
