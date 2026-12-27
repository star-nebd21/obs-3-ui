# Reviewer Reports — Round 1

The following records preserve the reviewers' findings and assigned severities. The Elephant's consolidation and decisions are in `goldfish_review_report.md`. Each subagent was launched with `fork_turns: "none"` and received no parent conversation; it was instructed not to consult memory or chats, and not to modify files or build.

## codebase_details — completed

It confirmed reading all of `agents/codebase_details.md`, `contexto.md` (lines 1–60), and `criterios.md`.

### codebase_details-1 — Blocker

Changing video settings can block the engine and renderer while Studio Preview is active. `obs-flutter-engine.cpp:2006,2058` holds `g_fe_mutex` during `obs_reset_video`; `libobs/obs.c:1546,750` waits for the video thread; that thread runs the callback in `obs-flutter-engine.cpp:203`, which waits for `g_fe_mutex` at `:2120`. Reproduction path: Studio mode → settings → change resolution/FPS → save, without streaming or recording. The settings screen suspends docks and Preview (`main.dart:250,591,2852`). The reviewer proposed taking a lifetime-safe render snapshot and reconfiguring outside the mutex. Not tested on a device.

### codebase_details-2 — Major

The clean-build recipe omits the Flutter requirement. `README.md:30–42` and `docs/DEPENDENCIAS.md:5–17,47–56` list requirements without Flutter; `build-apk.ps1:112–143` needs its SDK if the AAR is missing, declared in `build.gradle.kts:83` and `settings.gradle.kts:9`. `pubspec.yaml:21–22` constrains Dart but does not pin Flutter. The reviewer proposed documenting and verifying the exact SDK version and treating the AAR as a generated artifact. A clean build was not run.

### codebase_details-3 — Major

The current architecture description presents Qt as the only frontend, while `LauncherActivity.java:20–25` selects Flutter by default. References: `README.md:7,47`, `ARQUITECTURA.md:3–8,30`, `AndroidManifest.xml:36–44`, `FlutterStudioActivity.java:85–130`, `obs-flutter-engine.cpp:1884–1953`, and `ModeSwitchActivity.java:39–53`. Flutter starts libobs directly with selected plugins; switching frontends restarts the process. The reviewer proposed documenting capabilities by mode, availability, and actual mechanism. The historical audit does not establish later Flutter alignment. This does not mean all listed functions are broken.

### Candidatos refutados and scope

- Normal shutdown was not demonstrated to trigger the deadlock: Java detaches Preview before stopping the engine. The supported path is changing video settings.
- All 111 LF hashes of the evidence matched the derived tree; patch and evidence paths also matched. The patch series was not applied from scratch.
- `EngineRuntime` does not establish Flutter serialization; Flutter has its own executors.
- It inspected documentation, preparation/build/verification scripts, locks, Gradle/manifest/pubspec files, Java launcher/mode-switch/Flutter/host code, Flutter C++/JNI, and Dart routes. It compared the lockfiles with the derived `libobs/obs-display.c`, `obs-video.c`, and `obs.c`.
- It did not thoroughly cover capture, HTTP/WebView, codecs, ISO/replay, all widgets, or device/network behavior.

## zoom_out — completed

It confirmed reading all of `agents/zoom_out.md`, `contexto.md` (lines 1–60), `criterios.md`, and `resources/document_standards/zoom-out-standard.md`.

### zoom_out-1 — Major

Two Flutter save paths can lose scene changes. `set_source_visible` (`obs-flutter-engine.cpp:1665–1678`) changes visibility and marks the collection dirty; on close (`:1962–1964`), it calls `save_scene_collection_non_destructive` (`:514–552`), which only creates `sources[]` if no file exists. Reproduction path: existing collection → hide source (`main.dart:1965–1974`) → switch back to Qt (`FlutterStudioActivity.java:622–644`). The change is not serialized. A later CRUD operation may incidentally save it through `obs_flutter_save_collection_merged` (`:2163–2257`). The reviewer proposed reusing that save path, with an internal variant that avoids reacquiring the mutex and preserves filters from unloaded plugins. Advanced non-global audio has a similar risk; volume/mute changes do not mark the collection dirty. Not observed in execution.

### zoom_out-2 — Major

Changing collections can retain the previous collection's global audio. `reset_non_global_scenes_locked` (`:2420–2462`) preserves channels 1–6; `load_scene_collection_from_disk` (`:608–627`) does not replace them if they already exist. Reproduction path: switch from A to B with different devices/mute state (`:2487–2502`). B uses A's audio; a later full save (`:2180–2189`) persists the contamination to disk. The reviewer proposed releasing/restoring channels per collection, reusing `obs_set_output_source` and the Qt behavior (`OBSBasic_SceneCollections.cpp:1559–1580,1007–1019`). Persistent contamination requires a later save; streaming was not executed.

### zoom_out-3 — Major

Switching from Flutter to Qt can overwrite the shared service settings. Reading (`:434–449`) imports server/key/name; writing (`:499–511`) creates a new `service.json` with `type=rtmp_custom` and `use_auth=false`; Java calls it unconditionally on close (`:1979`, `:644`). Changing the subject (`:1653–1658`) also triggers it. This can lose credentials and extra options in the Qt profile even if streaming was not edited. The reviewer proposed preserving the existing object/type and updating only modified fields, reusing the behavior in `OBSBasic_Service.cpp:24–40,65–75`. Impact depends on extra settings; no failure was demonstrated when only server/key were set.

### Candidatos refutados and scope

- Double `.json` extension: refuted; Qt fixes `filename()` with the extension (`models/SceneCollection.cpp:28–31`) and saves in `OBSBasic_SceneCollections.cpp:780–781`.
- Missing Flutter build: refuted; `build-apk.ps1:112–147` rebuilds the AAR. This does not establish a pinned SDK or clean build.
- All 111 LF hashes of the evidence matched; patches were not applied in another tree.
- Two compositors because there are two interfaces: not demonstrated. The specific divergences do not justify a new engine or broad refactor.
- It also observed a documentation/code divergence between Qt and Flutter, consistent with `codebase_details-3`.
- It inspected docs, locks/evidence, preparation/build/Gradle scripts, Flutter and Qt Dart/Java/C++, `OBSApp.cpp`, `android-tools.cpp`, collection models, and Qt service/collection widgets.
- It did not cover builds, device/network behavior, playback outside the patches, a complete worker/JNI audit, remote security, capture, or plugins.

## design_critic — completed

It confirmed reading all of `agents/design_critic.md`, `contexto.md` (lines 1–60), and `criterios.md`.

### design_critic-1 — Blocker

Video-settings deadlock with Studio Preview active. It independently matches `codebase_details-1`: `obs-flutter-engine.cpp:2006,2042–2058,198–204,2118–2122` and `libobs/obs.c:739–750,1534–1546`. The render thread invokes the callback in `obs-display.c:280–286`. The engine holds the mutex while waiting for the thread that needs that mutex. The reviewer proposed a stable snapshot and reconfiguration/draining without holding the controller mutex. Not observed on a device.

### design_critic-2 — Blocker

Shutdown does not wait for ISO tracks removed by a worker. `android-iso-replay.cpp:769–790` moves tracks and encoders to local storage and drains them without the mutex; shutdown (`:550–563`) drains only globals and does not wait for that work. The Qt worker in `android-tools.cpp:7910–7926` checks `androidFrontendClosing` before/after, but does not protect the operation's duration; close (`:5909–5916`) calls preparation and proceeds to shutdown. This risks accessing destroyed libobs and incomplete files if ISO is stopped immediately before closing. `AUDITORIA-EGM-2026-11-26.md:138` says closing was resolved. The worker is preserved in patch 0012:462–477, and preparation before `obs_*shutdown` is in patch 0002:13–22. The reviewer proposed tracking in-flight work, preventing new work during close, and waiting for it to finish before destroying libobs. No crash was observed.

### design_critic-3 — Major

Switching from Qt to Flutter can end the process without waiting for outputs/exports. `QtObsActivity.java:1239–1258`, `ObsHost.java:123–130`, and `ModeSwitchActivity.java:39–53`: the button requests a switch without checking state; the separate process kills the previous PID after 120 ms without confirming outputs or exports have closed. SAF exports are in `QtObsActivity.java:672–710`. This risks interrupting an active stream, recording, or export. The buttons are preserved in patch 0014:16–22,39–45 and `android-tools.cpp:4418–4424,11359–11365`. The reviewer proposed blocking the switch while operations are active or coordinating shutdown with an internal completion acknowledgment. Actual damage depends on format/storage/timing; not every switch loses files.

### Candidatos refutados and scope

- Releasing the initial scene reference does not demonstrate destruction: the PROGRAM canvas holds a `SCENE_*REF` (`obs.h:2642–2646`, `obs-canvas.c:329–332`).
- Releasing output after stop does not demonstrate premature release: the destructor waits for the stopping event and capture thread (`obs-output.c:292–304`).
- It found no unambiguous caller of `EngineRuntime.releaseIfIdle` that closes the engine during a Flutter/Qt switch.
- `flutterStopEngine` does not call `obs_shutdown`, but the reviewer did not establish an unambiguous product failure when reopening in the same process; this was not elevated as a finding.
- It inspected the gate/JNI/session/Flutter paths, capture/service, ISO/replay, Qt Java/host/mode switch, part of WebRemote, manifest, historical audit, patches, and corresponding libobs protocols.
- It did not fully cover `BrowserSourceManager`, `PluginInstaller`, codecs, file consistency, or complete reconstruction of the generated tree. Other historical shutdown concerns were not resolved by this review.
