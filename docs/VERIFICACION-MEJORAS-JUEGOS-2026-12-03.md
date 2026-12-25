# Performance improvements inspired by game ports

Date: December 3, 2026. Local changes on `a182c22`; not published.

## Transparent overlay capture

Browser sources have **Optimize captures based on size and workload**, enabled by default and configurable in source properties. The renderer tracks the largest size used by a source over two-second windows. It accounts for output scaling and uses conservative steps of 25%, 50%, 75%, and 100%; higher usage immediately raises the requested size and asks for another frame even when the page is static. Java checks every 100 ms when capture frames are available. Filters that render at full size retain full-size capture.

`PixelCopy` scales only the destination bitmap. WebView retains its size and CSS viewport; the OBS source retains its dimensions and transforms. The bitmap retains RGBA with premultiplied alpha and the existing shader. Interact and VTuber do not use this reduction. Opaque sources retain their existing HardwareBuffer path.

The transparent path still copies through the CPU into AHardwareBuffer. This improvement reduces transferred pixels for sources displayed at smaller sizes; it is not presented as a new fully GPU-based path or as an already-measured usage reduction.

## Budget based on measured workload

`SourceWorkBudget` measures completed work using a mobile average. Browser logs service latency and JNI delivery cost; graphics log rendering and delivery; segmentation and tracking record inference work. Requested and thermal limits remain upper bounds. Pending frames do not accumulate, and recovery is gradual in two-second intervals. Animation clocks continue to use real time.

Adaptive capture can be limited to 8 FPS under load. It does not change configured streaming FPS, resolution, or bitrate. Inference control also does not replace the existing thermal limit. The health report includes `browser_work`, `graphics_work`, `segmentation_work`, `tracking_work`, and `production_work`.

## Resource prewarming

The queue holds up to 32 weak references to prepare images and colors using known graphics filters before outputs start. It does not enable cameras, pages, decoders, audio, or arbitrary plugins. At most one source is processed every 500 ms when the device has no thermal or Eco restriction; prewarming pauses while video outputs are active. It starts in Qt and in the engine shared by Compose/Flutter. The graphics tick uses explicit context acquisition and includes existing sources and canvas events.

The temporary target is 64×64. Sources larger than 1920×1080 or with more than four filters are rejected. The conservative estimated budget of 32 MiB per session accounts for the image and two intermediates per filter; it is not an exact measurement of private driver or per-filter memory. The queue and target are released during shutdown preparation. During streaming, Preview uses its normal rendering.

## Headphone audio

The AAudio monitor initially requests two device bursts. If the driver reports new underruns, it increases the burst count up to eight, respecting stream capacity. After 30 stable seconds, it tries to reduce the burst count toward the initial level. Configuration calls are made by the producer, outside the audio callback.

The callback performs no memory allocations and takes no mutex. Diagnostics distinguish driver underruns, missing samples in the queue, dropped frames, and maximum callback duration. Disconnection is signaled atomically, and the producer attempts to reopen the stream on the next block. Shutdown and writes are serialized; indices are initialized before starting the callback.

This affects headphone monitoring only. It does not replace encoders or change audio sent over RTMP.

## PGO: instrument, train, and optimize

The engine and JNI share `OFF`, `GENERATE`, and `USE` modes compatible with ThinLTO. Normal builds remain in `OFF` mode. Scripts verify that both use the same mode and, in `USE`, the same profile hash. An interrupted engine build invalidates its packaging marker. Replacing a profile triggers reconfiguration and recompilation using a copy identified by its hash.

`ObsApplication` extends QtApplication and configures `LLVM_PROFILE_FILE` before loading instrumented libraries. Each DSO has its own private profile runtime and exporter. The export receiver is included only in debug builds; it dumps once per module and process, avoiding counting the same snapshot again at process exit. Profiles remain in private app storage.

```powershell
# Genera un APK de entrenamiento en un paquete separado.
& .\scripts\build-pgo.ps1 -Stage Training -WithOmt -WithSceneSwitcher

# Instalar ese APK, abrirlo y ejercitar escenas, overlays, filtros y salidas locales.
# Al finalizar una sesión representativa, exportar una vez por proceso.
python .\scripts\collect-pgo.py --serial '<serial ADB>'

# Compilar usando perfiles obtenidos en el teléfono.
& .\scripts\build-pgo.ps1 -Stage Optimized -Profile '.\out\pgo\collected\obs.profdata' -WithOmt -WithSceneSwitcher

# Volver a compilación normal.
& .\scripts\build-pgo.ps1 -Stage Baseline -WithOmt -WithSceneSwitcher
```

The collector uses ADB `run-as`, preserves provenance, and merges with `llvm-profdata` from the pinned NDK. It does not extract arbitrary paths from the TAR file. Do not install the training build for normal use; instrumentation adds overhead.

## Local verification

- `scripts/test-source-performance.ps1`: PASS; load, recovery, concurrency, FPS limits, capture dimensions, audio buffers, and prewarming budget.
- `scripts/test-thermal-policy.ps1`: PASS; thermal policy, preview pacing, and network/thermal bitrate separation.
- 29-patch series applied to a local clone of the pinned official commit: PASS; all 122 manifest hashes match.
- Incremental ARM64 libobs and Qt build: PASS.
- Java/JNI and final debug APK with OMT and Advanced Scene Switcher: PASS.
- `scripts/test-pgo-toolchain.py`: PASS; ARM64/ThinLTO in `GENERATE` and `USE`, private DSO runtimes, rebuild on profile change, and rejection of missing profiles. It uses a synthetic fixture profile; it does not train or measure OBS.
- Real instrumented JNI in a separate directory: PASS; build, linking, and exporter are present. LLVM runtime symbols are not exported between DSOs.
- Real libobs/Qt tree configured with `GENERATE` in a separate directory: PASS; flags and exporters generated. This is not equivalent to a full training APK build or run.
- APK: ZIP integrity, v2 signature, and 16 KiB LOAD-segment alignment across all 58 ARM64 libraries: PASS. New JNI symbols are present. PGO instrumentation is disabled in the delivered APK.
- PowerShell/Python syntax and `git diff --check`: PASS.
- An earlier Composite Blur patch had been flattened to a single line. Its line breaks were restored; flattened content matches the original exactly.

Later ADB tests are detailed below. A 30–60-minute comparison with the same scene, brightness, network, and initial state remains pending, as do physical headphone listening and representative AI/tracking workloads. Battery savings or temperature were not measured against the previous version, and public streaming was not tested.

The PGO flow is ready, but it still needs training with representative phone workloads and comparison against `OFF`. No APK is being delivered as optimized based on synthetic profiles.

## Installation and ADB tests

Samsung SM-S931B, Android 17 / API 37, Adreno 830. The final APK was installed with `adb install -r`. The main app retained all `obs_android_prefs` values and returned to the original Compose scene. Its files were backed up before the update. General regression and adaptive tests used `org.obsandroid.port.egmtest`; temporary permissions were revoked.

| Test | Observed result |
| --- | --- |
| Engine regression | PASS; groups, collections, reopening, shutdown barriers, and two completed MP4 files with one video track and two AAC tracks each |
| GLES and ANGLE diagnostics | PASS; AHB import, alpha, fences, and H.264 Surface in separate processes |
| Composition/transparency, isolated package | PASS, 25 s at 1280×720; reported 30 FPS, correct red/mean opacity/transparency, and received browser tone |
| Adaptive capture and static page | PASS, 35 s: 640×360 → 1280×720 when enlarged → 640×360; capture paused when hidden and resumed when shown |
| Prewarming | PASS; source prepared before outputs started, approximately 0,408 ms in this run |
| AAudio monitor | PASS during run; 9.690 callbacks, no driver underruns or dropped frames. Before hiding the source, only the initial 384 frames had no samples. The hidden interval intentionally produces silence and appears in the missing-sample counter |
| Main app with settings preserved | PASS, 25 s at 1280×720; reported 30 FPS, maximum sampled average composition time 2,168 ms |
| Recording and RTMP | PASS; two local-only destinations, shared encoder, received MP4 and FLV. Video and audio in all three files per test decoded without errors |
| Final state | Main app open on its original scene; tests stopped, no pending ADB reverse mappings or fatal exceptions in the final process log |

Battery temperature during the latest test rose from 35,1 to 36,7 °C while the phone was charging over USB; Android thermal state remained at 0. This does not demonstrate thermal savings.

The first color check failed because the fixture used a file URL blocked by existing WebView restrictions. The fixture is now served over localhost HTTP, without enabling general file access. The physical test also found that prewarming was not connected to Compose/Flutter startup and depended on a composition callback that might not run while idle. Both paths were fixed and retested before installing the final APK.

results: `out/device-performance-2026-12-03/summary.json`, `out/device-performance-2026-12-03/adaptive-stages.json`, `out/device-performance-2026-12-03/egm/`, `out/performance-checks/smoke-20261203-161121/`, `out/performance-checks/adaptive-20261203-161222/` and `out/performance-checks/smoke-20261203-161528/`.

## Artefacto

APK debug: `out/artifacts/OBS-Android-performance-2026-12-03.apk`.

SHA-256: `c98d05efdbf32c27c236fa8bfa7dd337583c9a5e101bfaaa0650894b1753f625`.

Evidence: `out/production-performance/artifact-verification.json`, `out/production-performance/jni-pgo-final.log`, `out/production-performance/core-pgo-configure.log`, `out/pgo-toolchain-checks/`, `out/phase7/logs/`, and `out/android/logs/assemble-debug.log`.

Design references: [NFS and audio/frame pacing](https://github.com/codepdbh/nfsmwpc-recompiled/blob/main/docs/AUDIO_FRAME_PACING.md), [RSDKv5](https://github.com/RSDKModding/RSDKv5-Decompilation), [Xash3D FWGS](https://github.com/FWGS/xash3d-fwgs), [PGO on Android](https://developer.android.com/games/agde/pgo-overview).
