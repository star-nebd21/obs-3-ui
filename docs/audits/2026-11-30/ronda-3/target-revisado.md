# EGM Remediation — November 30, 2026

The user accepted the eight Round 1 proposals with “apply the corrections.” They were applied to code and documentation on HEAD `711c1456a24b8e2149ba59f6a4258bc9d97ebf22` as local, uncommitted changes. `goldfish_review_report-ronda1.md` retains the pre-change diagnosis. Resolving these proposals does not equal EGM convergence or a new Goldfish approval.

## Applied changes

| finding | Correction |
| --- | --- |
| EGM-01 | Preview retains an atomically published strong reference; rendering no longer acquires `g_fe_mutex`. Start/stop/reconfiguration are serialized with the lifecycle mutex. Restart waits outside the controller mutex, checks errors, and attempts to restore the prior video configuration; failed settings are not saved, and video settings cannot change while outputs are active. |
| EGM-02 | The reusable `AndroidSessionGate` supports independent instances. ISO/replay protects the full duration of operations, including local resources removed from globals; shutdown closes admission and waits before destroying resources. |
| EGM-03 | Checks libobs outputs, ISO/replay operations, and Java exports. Qt verifies/saves/blocks UI on its thread and counts its six types of detached workers from scheduling onward. Switching is rejected with a notice while work remains. The `:switch` process requires preparation confirmation and checks that the prior process died; it removes the assumed closure based on 120/220 ms delays. |
| EGM-04 | Replaced partial close-time saving with the shared merged helper, without recursive locking. Volume/mute and scene selection mark changes. Unavailable filters are retained temporarily, including in global audio. |
| EGM-05 | Switching collections releases global channels 1–6 and loads those from the incoming collection. Saving deletes keys for missing channels; a collection saved without a microphone does not inherit the fallback microphone. |
| EGM-06 | The service loads and updates while preserving type, authentication, and unedited fields. If server/key are unchanged, the file is not rewritten. Authentication settings are also preserved when handed to Flutter-created RTMP services. Authentication against a real server was not tested. |
| EGM-07 | Flutter `3.44.4`, revision `ad70ec4617166f1c38e5d2bfd388af71fda14f06`, Dart `3.12.2`, pinned in the lock. Preflight requires that SDK even when an earlier AAR exists. Source/assets/pubspec/lock fingerprints are compared instead of timestamps; a cache without a fingerprint is rebuilt. |
| EGM-08 | README, architecture, dependencies, and mobile platforms now describe Flutter as the default, Qt as the alternative, mode-specific ownership, plugin selection, and process restart. The historical audit is retained with a note about the later review. |

Qt changes are preserved in `patches/obs-studio/0015-android-egm-ui-switch-drain.patch` and the updated hash in `android/source-manifest.json`. `upstream/obs-studio` remains unmodified.

## Round 2 corrections

After the new EGM review (non-clean), its three findings were accepted and applied. This is a local code/documentation resolution; it does not equal Goldfish convergence or a clean round.

| finding | Correction later |
| --- | --- |
| EGM-R2-01 — Qt group contract | The Flutter loader combines `sources` and `groups`, deduplicates objects by UUID/name, and loads group references. Saving preserves the two lists separately, replaces stale groups, and prevents groups from being saved as regular sources. Groups are excluded from switchable-scene lists. Filters from unloaded plugins are retained in groups and sources. |
| EGM-R2-02 — unsynchronized RTMP error | A dedicated mutex protects every read, write, and clear of `g_stream_error`; the RTMP callback does not acquire `g_fe_mutex`. Regression publishes from the production stop callback with 6,000 messages of varying lengths while JNI reads state 500 times. No real RTMP server or ThreadSanitizer was used. |
| EGM-R2-03 — incomplete barrier timestamp | Link the effective logs for the original and repeated runs separately, preserving their actual counts. |

Device evidence: `ronda-2/device-regression-fixed.json`, PASS on Samsung SM-S931B, API 37, run ID `6d016f67dfbf44c3a96b24e09ea4c794`. The test validates rename, transforms and child visibility/locking, deduplication, deletion without resurrection, saving at engine shutdown, volume/mute persistence, and concurrent error publication. The group contract uses a synthetic collection and does not touch user data.

## Build

- Qt frontend: `obs-studio` target compiled/linked with CMake/NDK. Seven initialization warnings appeared in sections unrelated to the correction; no errors. Evidence: `qt-build.log`.
- Regression APK: separate `org.obsandroid.port.egmtest` application, using real C++/JNI/Java, debug build. Installed and launched on Samsung SM-S931B over USB, Android API **37** (observed with ADB; project compile/target SDK remains 36).
- Final APK updated after R2: `build-apk.ps1 -FlutterPath C:/dev/flutter -WithOmt -WithSceneSwitcher`, package ID `org.obsandroid.port`. Build succeeded; evidence: `ronda-2/final-gradle-build.log` and `artefacto.json`. OMT and Advanced Scene Switcher remain packaged. It was not installed over the regular application.

Updated artifact: `artifacts/egm-2026-11-30/obs-android-egm-arm64-debug.apk`; SHA-256 `FEB1F03CA7CAADA1D2F8CD93D8E1F31F6C6E2888E373EA699BEB5F0437D8EA70`.

## Device regression

**PASS**, run ID `c23facc587af44d9b5d8b13d66644de5`; result complete en `device-regression.json`.

The diagnostic application uses process `:egmtest` and a new directory with synthetic data. It does not log camera/microphone hosts or start network outputs. Its ImageReader consumes actual Preview frames; operations run against the project's compiled libobs and JNI.

It checked:

1. The Preview callback was paused at controlled points while video restart began; the callback continued and restart completed. Six additional FPS changes completed with Preview attached.
2. Load A → B with different devices/mute states, followed by C without global audio. B receives its own audio and C remains without channels; saving C does not inherit the previous microphone.
3. Hide a source and change volume/mute, then close the engine directly without an intervening CRUD operation: changes reach JSON. An unloaded plugin filter retains its sentinel and is not duplicated by repeated saves.
4. Change the subject and close without changing streaming; `service.json` remains byte-for-byte identical. Explicitly edit a synthetic key; authentication, password, and additional fields are preserved.
5. Interface switching and video reconfiguration are rejected during local video output without network. The idle-state check admits the inactive session.
6. Pause ISO stop after removing globals: shutdown waits for the operation, mode switching detects it, and later ISO access after close is rejected. This test controls operation duration with empty tracks; it does not validate finalization of real ISO recordings with 1/4 tracks.
7. The Java mode-switch reservation rejects while an export is counted and admits again when it completes.

Barrier instrumentation is limited to the debug build (`OBS_ANDROID_EGM_TEST`); production paths are the same ones exercised by the test. The diagnostic application can be removed after evidence capture; do not use the regular application's collections.

## Other checks

- **PASS** `test-session-gate-device.ps1`: the original run recorded 3,564 accepted and 56,436 rejected in `session-gate-original-result.log`; the R2 replay recorded 2,490 and 57,510, respectively, in `ronda-2/session-gate-result.log`. `session-gate.log` retains wrapper output, not the effective result.
- **PASS** Clean application of **15 patches** to the pinned OBS commit in an independent local copy; **111/111 LF hashes** match both the reconstruction and `out/src/obs-studio` (`reproducibilidad-15.json`). `prepare-source.ps1` accepts the pinned tree. This check does not reconstruct all dependencies from scratch.
- **PASS** `flutter analyze --no-pub`: no issues. Dart was not modified during remediation.
- **PASS** Missing or distinct SDK revisions are rejected in preflight (`flutter-preflight.log`). The pinned SDK was accepted in all builds.
- **PASS** Parsing of modified PowerShell scripts and `git diff --check` with the repository's normal configuration.

## playback

```powershell
& ./scripts/test-session-gate-device.ps1 -Serial '<serial USB>'
& ./scripts/test-egm-device.ps1 -Serial '<serial USB>' -FlutterPath '<raíz del SDK Flutter fijado>'
# El script anterior genera/instala solo org.obsandroid.port.egmtest.
# Generar después el APK habitual, pues comparten la ruta de salida Gradle:
& ./scripts/build-apk.ps1 -FlutterPath '<raíz del SDK Flutter fijado>' -WithOmt -WithSceneSwitcher
```

## Limitations and next checkpoint

No transmission to public servers, real reconnection/authentication test, long session, multi-manufacturer test, or touch review was performed. The complete Qt ↔ Flutter switch was not exercised through its screens: both paths were compiled and native/Java idle barriers were tested with fixtures. Real SAF copying and ISO finalization with multiple encoders were not validated. Video restoration after an actual EGL/driver failure remains pending.

At the close of the initial remediation, the eight accepted changes had been implemented and the checks above had passed. No new EGM round had yet been run; convergence was not declared.

## Round 2 follow-up

The later review was run at the user's request and **was not clean**: 1 Blocker (incomplete Qt group contract when loading/saving in Flutter), 1 Major (pre-existing RTMP error-publication race), and 1 Nit (incomplete timestamp in the original barrier log). It specifically reopened EGM-04 for groups. After later approval, all three corrections were applied and validated; changes, limitations, and device evidence are recorded in the [updated Round 2 report](../ronda-2/goldfish_review_report.md). The historical review remains non-clean and does not declare convergence pending another EGM round.
