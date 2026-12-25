# Idle and workload on Samsung SM-S931B

Local tests from December 15, 2026, using `0.6.0+ram-20261215-eco`. The build used `-PobsRustMedia=true -PwithNdi=true`. The installed APK's SHA-256 was verified through ADB. The separate test package was built with `-PegmRegressionApp=true`. JNI and libobs libraries used for the vertical comparison were identical to those installed in the main package.

## changes

- After 12 seconds without interaction or active Qt outputs, preview drops to 5 FPS. Compatible cameras retain a 15 FPS range. The reader is drained, avoiding import or conversion of camera images that Preview would discard. The limit is skipped when an output is active, exposure is manual, face detection or front tracking is enabled, or the floating panel is expanded.
- Free camera buffers are discarded during idle. Camera and microphones are suspended after six seconds in the background when there are no outputs or captures that require them to remain active. The native allocator is asked to return free pages after shutdown. When returning to the studio, the camera resumed at 30 FPS.
- Browser sources configured to pause when hidden release their virtual display after ten seconds hidden, once PixelCopy has finished. The web session is retained and the display is recreated when the source is shown. Native code returns RGBA vector capacity when sources are removed.
- Output settings and Android CPU scheduling are preserved. Processor and GPU frequencies are not changed.

## Measurement in the main app

The same previously started Qt session was opened. Samples were collected through ADB for 27 seconds, then for 16 seconds in the background. Percentages represent main-process CPU time relative to one core during the final ten seconds of each window. Secondary processes are excluded. Each version was run once, with USB charging and different thermal states.

| Measurement | Previous version | Eco version |
| --- | ---: | ---: |
| CPU while visible and idle | 31,82 % | 30,19 % |
| CPU during background transition | 11,88 % | 6,22 % |
| Time from exit until inputs suspended | 30,9 s | 6,9 s |
| PSS at end of visible idle | 494,7 MiB | 493,3 MiB |
| PSS after 16 s in background | 464,6 MiB | 484,6 MiB |
| Swap PSS in background | 80,7 MiB | 19,8 MiB |

The difference during the first seconds in the background includes early suspension. This does not measure savings after both versions are suspended. Memory usage varied between measurements, and no overall reduction was demonstrated. The battery was charging over USB. Android reported thermal level 1 before and 2 after, with additional phone activity between tests. No conclusion can be drawn about longer battery life or lower temperature.

## Outputs and workload distribution

`scripts/test-performance-device.py` was run in vertical mode for 30 seconds per test. Each run produced two 1280 × 720 RTMP streams, two 720 × 1280 streams, and one horizontal recording. All ten files from the Eco version decoded with audio, without errors or RTMP drops. The engine maintained 30 FPS with two surface encoders and zero CPU-encoded video frames.

| Profile | Peak PSS | Median PSS in second half | Median render time | Folder in out/performance-checks |
| --- | ---: | ---: | ---: | --- |
| previous new | 483 MiB | 420 MiB | 1,38 ms | vertical-20261215-133522 |
| previous reutilizado | 399 MiB | 395 MiB | 1,26 ms | vertical-20261215-133832 |
| Eco new | 504 MiB | 445 MiB | 1,25 ms | vertical-20261215-135027 |
| Eco reutilizado | 401 MiB | 400 MiB | 1,26 ms | vertical-20261215-135225 |

During the first Eco test, 20 seconds of streaming were sampled. Execution was observed on logical processors 0 through 7 at different times. Per-thread time in `/proc/PID/task/TID/stat` was compared, and each thread's most recent processor was recorded when its time increased. Adreno 830 reported 40,76% average global activity in `gpubusy`. This counter includes other apps and the system interface. It does not report GPU cores or attribute all activity to OBS.

To repeat sampling while the app is running, use `python scripts/sample-android-load.py --serial SERIAL --seconds 20`. Add `--isolated` for the test package. Local evidence is in `out/rust-ab`: `before-load.txt`, `after-load.txt`, `vertical-cores.json`, and `eco-vertical-load.txt`.

## Final verification and camera reader comparison

The local version installed in the main package is `0.6.0+eco-final-20261215`, built for ARM64 with RustMedia and NDI. It was installed over the existing app using `adb install -r`, without deleting data. The sustained test used the isolated regression package and no public streaming credentials.

In the 90-second vertical test, all four RTMP destinations maintained at least 30 FPS and reported no dropped frames. Five decodable files were generated with no decoding errors. Render time peaked at 3,55 ms. Two surface encoders were used, and no video frames were encoded on the CPU. PSS peaked at 610 MiB, with a second-half median of 532 MiB. Native memory ended at 104 MiB, up from 62 MiB at startup. Battery temperature rose from 35,4 °C to 38,4 °C while the phone was connected over USB. This test does not demonstrate reduced temperature during a sustained session. The report recorded maximum thermal state 0; `dumpsys thermalservice` also reported 0 at shutdown.

Three 30-second camera sessions were compared with `GPU_READER_MAX_IMAGES` set to 6 and 10. Depth 6 recorded PSS peaks of 309 and 305 MiB and second-half medians of 296 and 287 MiB. Depth 10 recorded a 305 MiB peak and 293 MiB median. Session-to-session variation prevents attributing reliable savings to six images, so the original value of ten was retained to preserve queue headroom. All three sessions maintained at least 30 FPS.

Workload sampling again observed process activity on all eight available logical processors, 0 through 7. Average process usage was 54,16% of one core during the sample window. The global `gpubusy` counter averaged 41,52%, but includes the system and other apps. Android did not expose a per-GPU-core counter in this session to attribute usage to OBS. Core selection and GPU distribution remain under scheduler and driver control.

The rise and later fall in PSS during the long test do not identify which allocation caused them. No useful GC logs were found to attribute the change to a specific collection. Heap/memory traces during a longer session are needed to locate the source before applying further memory changes.
