# Goldfish Annotated Review Report — OBS Android

**Date:** November 30, 2026, America/Asuncion.\
**Target:** `docs/audits/2026-11-30/contexto.md`, full file, lines 1–60.\
**Audited HEAD:** `711c1456a24b8e2149ba59f6a4258bc9d97ebf22`.\
**Status:** Initial round complete; awaiting the user's decision. EGM has not converged, and no product corrections have been applied.

## Result and scope

The three reviewers submitted nine formal findings; the same deadlock appeared independently in two reviews. Consolidation produced **8 unique findings: 2 Blocker and 6 Major**. All were classified as **PROPOSE FIX**; none was CONTEST, ESCALATE, or DECLINE. Assigned severities are preserved. Blocker is the EGM classification defined in `criterios.md`, not an automatic equivalent of production P0.

The defects are supported by code-path analysis; reviewers did not observe crashes, file loss, or device deadlocks in this round. Earlier closures were checked where within scope. This audit is not exhaustive of all functions and is not production certification.

## Method and traceability

- Official package: `https://github.com/google/elephant-goldfish-model`, review `46933754e63c0424daa9c270d7e0734245d79560`, downloaded to `out/audit-egm-tool-2026-11-30/` without global installation.
- Workflow: `skills/egm-review-loop/SKILL.md`, resolution using `skills/egm-resolve/SKILL.md`, and `docs/codex.md`. The existing port-specific review round was selected; the complete five-stage pipeline for a new specification was not run.
- `codebase_details`, `design_critic`, and `zoom_out` were dispatched directly, each with `fork_turns: "none"` and without the parent's transcript. They received the official persona, target, standard, and explicit source list. All three confirmed reading them and returned final reports marked **completed**; none counted as an empty or unrun review.
- Shared standard: `criterios.md`; Zoom Out also read the official `resources/document_standards/zoom-out-standard.md`. Each reviewer's reading scope and limitations are in `revisores.md`.
- Isolation applies to the parent's turn history. No test established exclusion of host instructions or configured memory. Reviewers were instructed not to consult them and confirmed they did not consult memory/chats. The filesystem remained shared.
- The Elephant checked code paths, rejected normal shutdown as the deadlock trigger, and separately ran source and Dart checks. It did not modify application code or earlier documents.

## Patched-source check

**PASS:** An independent copy was created from the locally pinned upstream checkout at `0c790bd0151fb9f574867e025ecf57e6eedc58e2`, in `out/egm-2026-11-30/repro-06fd0cc4/`. `git apply --check` and `git apply` were run sequentially for all **14 patches**. All **111 SHA-256 inputs normalized to LF** in `android/source-manifest.json` matched the reconstructed copy and local `out/src/obs-studio` tree.

Complete evidence: `reproducibilidad.json`. This verifies application of the declared patches; it does not verify dependency builds, a clean APK build, or the identity of every upstream binary. The full remote clone performed by `verify-patch-manifest.py` was not run. The same patch application and hashes were checked using the locally pinned source, leaving the current worktree intact.

## Flutter static analysis

**PASS:** `flutter analyze --no-pub`, run in `flutter_ui`, exited with code 0: `No issues found! (ran in 9.0s)`. Evidence: `flutter-analyze.log`. Existing local dependencies were used; this does not establish a clean package resolution, JNI/C++ correctness, visual operation, or absence of races.

## Build, device, and network

No APK was compiled, installed, or launched; there was no device interaction or transmission. Historical reports retain their own dates and scope and are not reused as validation of the current HEAD. HTTP/WebView, plugins, codecs, and capture did not receive exhaustive coverage.

## Prioritized findings and Elephant proposals

### EGM-01 — Blocker — changing video settings can deadlock the engine while Studio Preview is active

- **Reviewers / IDs:** `codebase_details-1`, `design_critic-1` (consolidated duplicate).
- **Location:** `android/app/src/main/cpp/obs-flutter-engine.cpp:198–204,2006,2042–2058,2118–2122`; `flutter_ui/lib/main.dart:250–259,591–612,2847–2853`; `out/src/obs-studio/libobs/obs.c:739–750,1534–1546`.
- **Discrepancy and rationale:** The save path holds `g_fe_mutex` and calls `obs_reset_video`, which waits for the video thread with `pthread_join`. The Preview callback tries to acquire the same mutex, so the engine and video thread can wait on each other. Opening settings suspends docks but leaves Preview active.
- **Trigger / impact:** Enable Studio, open settings, and save a different resolution/FPS with no main outputs active. If this overlaps the callback, rendering and subsequent engine operations can block. Not observed on a device.
- **AI suggestion:** **PROPOSE FIX**. Two reviewers identified the wait chain in current sources.
- **Proposed code edit:** In `obs-flutter-engine.cpp`, publish Preview state/reference with a guaranteed lifetime so rendering does not acquire `g_fe_mutex`; separate change preparation and video wait/restart, avoiding holding the mutex during draining. Preserve serialized application and check `obs_reset_video`'s result. Detach/recreate displays according to the protocol where appropriate.
- **Proposed target edit:** After the statements in `contexto.md`, add: “EGM-01 pending: Flutter video restart still holds a mutex that the Preview callback may need; absence of blocking has not been established for this path.”
- **Closure validation:** Test controlled interleaving between callback and reconfiguration; on-device, repeatedly change resolution/FPS with Studio active and check responsiveness, rendering, and surface recovery. Also verify correct rejection/deferral while outputs are active.

### EGM-02 — Blocker — shutdown does not drain ISO resources already moved to a worker

- **Reviewer / ID:** `design_critic-2`.
- **Location:** `android/app/src/main/cpp/android-iso-replay.cpp:550–563,769–790`; `out/src/obs-studio/frontend/utility/android-tools.cpp:5909–5916,7910–7926`; preserved in patches `0002:13–22` and `0012:462–477`.
- **Discrepancy and rationale:** Stop moves tracks/encoders to local variables and releases `g_iso_mutex` before draining them. Shutdown sees empty globals and does not wait for the worker. `g_iso_stopping` only reports status; the `androidFrontendClosing` boolean checked before/after does not protect the duration of libobs work.
- **Trigger / impact:** Stop ISO and close OBS while finalization is in progress. Shutdown may reach `obs_shutdown` while another thread still uses outputs, views, or encoders, risking invalid access and incomplete files. This is a static race analysis; no crash was observed.
- **AI suggestion:** **PROPOSE FIX**. The closure described in `docs/AUDITORIA-EGM-2026-11-26.md:138` does not establish this barrier.
- **Proposed code edit:** Track and drain in-flight ISO work, including resources removed from globals, and reject new work once closing begins. Wait before destroying libobs without holding mutexes required by the worker. Preserve the Qt changes in the patch series and update evidence if the derived tree changes.
- **Proposed documentation edit:** Record that historical P1-3 closure was reopened, referencing this report; do not delete the earlier result or present it as a failure observed at that time. Add to the target: “EGM-02 pending: shutdown must also wait for ISO work that has already moved resources into local variables.”
- **Closure validation:** Pause the worker after the swap and verify shutdown waits for it; test stopping/closing with 1 and 4 tracks, confirming file completion and no access after destruction.

### EGM-03 — Major — switching from Qt to Flutter can interrupt outputs and exports

- **Reviewer / ID:** `design_critic-3`.
- **Location:** `QtObsActivity.java:1239–1258,672–710`, `ObsHost.java:123–130`, `ModeSwitchActivity.java:39–53` under `android/app/src/main/java/org/obsandroid/port/`; buttons in `patches/obs-studio/0014-android-flutter-mode-button.patch:16–22,39–45`.
- **Discrepancy and rationale:** The mode-switch button remains available during production activity; the separate process kills the previous PID after 120 ms without receiving confirmation that outputs or exports have ended. `Activity.finish()` does not provide that guarantee.
- **Trigger / impact:** Switch during streaming, recording, a slow stop, or SAF export. This may cut the stream or prematurely finish files; damage depends on format, storage, and timing. It does not establish that every switch loses data.
- **AI suggestion:** **PROPOSE FIX**.
- **Proposed code edit:** Prevent switching while outputs/stops/exports are active, or coordinate shutdown and wait for internal completion confirmation before restarting. Do not use a fixed delay as proof of closure. Preserve the selected mode if the switch cannot complete.
- **Proposed target edit:** Document that switching modes restarts the process and requires a confirmed idle state; link EGM-03 until the protocol exists.
- **Closure validation:** Attempt switching during streaming and during recording/slow export; verify it blocks with a clear state or waits for completion. Verify exported files and reopening in the selected mode.

### EGM-04 — Major — visibility and other changes can be lost when returning to Qt

- **Reviewer / ID:** `zoom_out-1`.
- **Location:** `obs-flutter-engine.cpp:514–552,1665–1678,1683–1718,1962–1964,2163–2257`; UI path in `flutter_ui/lib/main.dart:1965–1974` and `FlutterStudioActivity.java:622–644`.
- **Discrepancy and rationale:** Visibility marks the collection dirty, but the close-time save reuses the existing file's `sources[]` without updating it. A complete/merged save exists and is used by CRUD operations, but not on this path. Volume/mute changes do not mark the collection dirty; non-global advanced audio is also not serialized by the partial path.
- **Trigger / impact:** Existing collection → hide source → return to Qt without an intervening CRUD operation. The prior visibility is loaded. A later complete save can mask the bug by persisting the change incidentally.
- **AI suggestion:** **PROPOSE FIX**.
- **Proposed code edit:** Unify saving through the existing merged mechanism, using an internal helper compatible with the already-held mutex and a public wrapper. Preserve filters from unloaded plugins and mark/save audio mutations too. Avoid calling a wrapper that would reacquire and block on `g_fe_mutex` during close.
- **Proposed target edit:** Record that complete persistence of mutations without a later CRUD operation remains pending under EGM-04.
- **Closure validation:** Hide a source and change mute/volume/advanced audio, switch mode, and reload without intervening operations; compare JSON and effective state. Include Qt filters unavailable in Flutter to verify preservation.

### EGM-05 — Major — switching collections retains audio from the previous collection

- **Reviewer / ID:** `zoom_out-2`.
- **Location:** `obs-flutter-engine.cpp:608–627,2180–2189,2420–2462,2487–2502`.
- **Discrepancy and rationale:** Reset preserves channels 1–6, and the loader omits loading a channel from the new collection if a channel already exists.
- **Trigger / impact:** Collections A and B have different devices/mute/global filters; load A, then switch to B, and A's audio remains. A microphone not intended for B may stay active; a later save may overwrite B's audio configuration on disk. Streaming was not tested.
- **AI suggestion:** **PROPOSE FIX**.
- **Proposed code edit:** Apply collection-scoped state to global channels: release the previous ones and restore those from the incoming collection, including absent channels. Reuse existing APIs/loader and the Qt contract in `OBSBasic_SceneCollections.cpp:1007–1019,1559–1580`; coordinate Android producers when the device changes.
- **Proposed target edit:** Note the pending scope of audio isolation between collections under EGM-05.
- **Closure validation:** Test A/B with opposite devices and mute states, then a collection without a microphone; check effective channels, reopen, and ensure saving B does not incorporate A's configuration.

### EGM-06 — Major — Flutter regenerates the service and removes authentication options

- **Reviewer / ID:** `zoom_out-3`.
- **Location:** `obs-flutter-engine.cpp:434–449,499–511,1653–1658,1979`; Java close path `FlutterStudioActivity.java:644`.
- **Discrepancy and rationale:** The reader saves only server/key/name; the writer replaces the object with `type=rtmp_custom`, `use_auth=false`, and a subset of settings. This runs even when switching away or returning to Qt without editing streaming.
- **Trigger / impact:** Use a Qt profile with authentication or additional options, enter Flutter, then return. Shared configuration is lost; for server/key alone without authentication, this does not establish a connection failure.
- **AI suggestion:** **PROPOSE FIX**.
- **Proposed code edit:** Preserve the object and original type, update only edited fields, and do not rewrite the service on close without changes. Follow the data contract in `OBSBasic_Service.cpp:24–40,65–75`, without making Flutter depend on Qt.
- **Proposed target edit:** Mark complete service preservation as pending in EGM-06; do not describe the current write as full compatibility.
- **Closure validation:** Use a test profile with synthetic credentials and additional fields; switch modes and change the subject, checking byte-for-byte or semantic preservation. Explicitly edit server/key and ensure other fields remain.

### EGM-07 — Major — the reconstruction requirements omit the Flutter SDK

- **Reviewer / ID:** `codebase_details-2`.
- **Location:** `README.md:30–42`, `docs/DEPENDENCIAS.md:5–17,47–56`, `scripts/build-apk.ps1:112–143`, `android/app/build.gradle.kts:83`, `android/settings.gradle.kts:9`, `flutter_ui/pubspec.yaml:21–22`.
- **Discrepancy and rationale:** The APK depends on the Flutter AAR, but the listed requirements omit its SDK. Without a prior AAR, the script fails if Flutter is unavailable. The SDK version is not pinned/verified; a Dart constraint is not equivalent to pinning Flutter.
- **Impact / limitation:** The documented recipe is insufficient for a clean build; a local artifact can hide this. OBS source reconstruction passed, but a clean APK build was not run.
- **AI suggestion:** **PROPOSE FIX**.
- **Proposed code/documentation edit:** Pin and verify a compatible Flutter version, document its resolution/preparation, and include it in preflight. Mark the AAR as generated. Update README and dependencies without claiming Flutter is absent from `build-apk.ps1`, which does build it.
- **Proposed target edit:** Add Flutter to dependencies that must be verified and limit the current check to OBS sources/Dart analysis.
- **Closure validation:** Reconstruct in isolated directories without a prior AAR using the pinned SDK; provide an early, understandable error if the SDK is missing/incompatible. Do not delete the AAR or the user's current caches to do this.

### EGM-08 — Major — current architecture documentation omits the default frontend

- **Reviewer / ID:** `codebase_details-3`; matching observation by `zoom_out`.
- **Location:** `README.md:7,47`, `docs/ARQUITECTURA.md:3–8,30`, `docs/PLATAFORMAS-MOVILES.md:3,23`; `LauncherActivity.java:20–25`, `FlutterStudioActivity.java:85–130`, `obs-flutter-engine.cpp:1884–1953`, `ModeSwitchActivity.java:39–53`.
- **Discrepancy and rationale:** Current documentation presents Qt as the primary frontend, while the default startup is Flutter directly on libobs with plugin selection. Switching kills/restarts the process; the documentation describes hot reopening without limits.
- **Impact / limitation:** This may mislead about availability, ownership, and lifecycle. It does not mean every README function is broken.
- **AI suggestion:** **PROPOSE FIX**.
- **Proposed documentation edit:** Describe `LauncherActivity → FlutterStudioActivity or QtObsActivity`, proprietary components and plugins by mode, shared persistence, and process restart when switching. Limit close/reopen guarantees to verified paths and link this round's open risks. Preserve earlier phases and audits as historical records.
- **Proposed target edit:** Expand the ownership map by frontend and explicitly state that functional equivalence and safe shutdown between modes require separate validation.
- **Closure validation:** Compare diagrams and every availability claim against launcher, loaders, callbacks, and real controls; document any later test separately.

## Rejected candidates and earlier closures

- **Double `.json`: rejected.** Qt correctly saves filenames with the extension (`frontend/models/SceneCollection.cpp:28–31`, `OBSBasic_SceneCollections.cpp:780–781`).
- **Flutter never built by the script: rejected.** Conditional AAR build exists; the issue is the requirement/pinning/documentation.
- **Normal shutdown demonstrated as EGM-01 trigger: rejected.** Java detaches Preview before stopping; the confirmed path is saving video settings with Studio attached.
- **`obs_scene_release` causes immediate destruction: rejected.** The canvas retains a scene reference.
- **Recording release occurs before stop: not demonstrated.** The output destroyer waits for finalization and the capture thread.
- **`flutterStopEngine` without `obs_shutdown` proves product reopen failure: not established.** An unambiguous trigger within the same process was not established; the normal switch restarts the process.
- **Two interfaces imply two composers: not demonstrated.** They reuse libobs; no separate engine or major refactor is proposed without measured need.
- The Elephant observed `reset_codec` on configure/start/format errors (`android-encoders.cpp:498–534`), `ConcurrentHashMap` and `volatile surfaceZeroCopy` in BrowserSourceManager, and instance cleanup in `android-browser.cpp:675–700`. This supports the presence of those earlier remediations but does not thoroughly certify every path or all v2 shutdowns. ISO/worker shutdown specifically reopens EGM-02.

## Proposed remediation order and pending decision

1. EGM-01 and EGM-02: resolve deadlocks/resource lifecycle and test controlled interleavings before asserting safe shutdown.
2. EGM-03: protect interface switching during production/finalization.
3. EGM-04, EGM-05, and EGM-06: preserve configuration and collections with synthetic-data tests and switch-away/return paths.
4. EGM-07 and EGM-08: complete the build contract and final-state documentation using actual verification results.

**Pending decision:** Comment on findings, accept proposals, request a breakdown, or continue without changes. No code changes from this report have been applied. Target-document changes and application remediation are distinct scopes; acceptance must specify whether implementation of the proposed corrections is also authorized. After resolution, a new-round checkpoint is appropriate; two consecutive clean rounds are required to declare EGM convergence.
