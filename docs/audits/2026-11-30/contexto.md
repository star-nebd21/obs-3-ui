# EGM review baseline — OBS Android, November 30, 2026

## Objective and scope

Evaluate whether the experimental port remains coherent and safe when editing scenes, capturing, streaming, and recording, especially after adding the second Flutter frontend. Identify verifiable defects and differences between documentation and code; do not implement features or fix code during this round.

This is a static review. A build, installation, device interaction, and real transmission are distinct forms of evidence. Historical reports do not establish that the current HEAD repeated those tests. Do not assume production readiness or universal compatibility.

## Source references

- Project root: root of the active checkout.
- HEAD at the start of the review: `711c1456a24b8e2149ba59f6a4258bc9d97ebf22`.
- Initial state: `git status --short` was empty.
- OBS upstream pinned by the project: `0c790bd0151fb9f574867e025ecf57e6eedc58e2`; see `source-lock.json`.
- Project Android code: `android/app/src/main/cpp/`, `android/app/src/main/java/org/obsandroid/port/`, and `android/app/src/main/assets/`.
- New frontend: `flutter_ui/lib/`; bridge files `FlutterStudioActivity.java`, `obs-flutter-engine.cpp`, and `obs-flutter-studio-ops.cpp`.
- Qt frontend changes: `patches/obs-studio/`; local derived tree `out/src/obs-studio/`. The latter is generated and ignored by Git; verify correspondence before relying on it for a conclusion.
- Preparation and build scripts: `scripts/`; prepared-source contract: `android/source-manifest.json`.
- Do not modify `upstream/`, `out/src/`, Android code, or Flutter during this review.

## Claims to verify

1. `README.md` presents Qt as the OBS engine interface and describes capture, recording, ISO/replay, and RTMP/SRT/NDI/HDMI outputs. Determine implementation limits and evidence without treating a feature list as certification.
2. `docs/ARQUITECTURA.md` claims orderly shutdown and reopening between sessions through `obs_android_prepare_shutdown`, `android_session_close`, and `NativeBridge.reopenSession`. Verify the scope for Qt/Flutter coexistence and mode switching.
3. Section 6 of `docs/AUDITORIA-EGM-2026-11-26.md` declares fixes for resources, concurrency, workers, and shutdown complete. Compare those claims with current code while retaining the historical context of earlier sections.
4. Recent commits add Flutter directly on libobs, scene/source editing, multistreaming, a vertical canvas, meters, collections, and dual preview. Verify that controls invoke real operations, state persists, and lifecycle transitions do not cause invalid concurrent access or resource loss.
5. `README.md` describes reproducible builds using pinned sources and scripts. Verify that manifests, patches, and dependencies cover the current frontend without confusing prior local artifacts with a clean rebuild.

## Critical flows

- Launch through `LauncherActivity`; open Flutter or Qt; switch modes; exit and relaunch.
- Create/duplicate/delete scenes and sources, change Program/Preview, and persist collections.
- Start/stop recording and streaming; handle startup failures; close during export or shutdown.
- Camera/microphone/screen/service lifecycle, surface release, and JNI synchronization.
- HTTP remote control, WebView/GeckoView, plugins, and trust boundaries for received files.
- Reproduce patched sources from `upstream/` without relying on unpreserved modifications.

## Explicit reading context

Reviewers may read these files/directories and follow their code references within the project root:

- `README.md`, `docs/ARQUITECTURA.md`, `docs/DEPENDENCIAS.md`, `docs/LICENCIAS.md`, `docs/PLATAFORMAS-MOVILES.md`.
- `docs/AUDITORIA-EGM-2026-11-26.md` and `docs/VERIFICACION-*.md` as evidence historical delimitada.
- `source-lock.json`, `dependencies-lock.json`, `android/source-manifest.json`, `android/app/build.gradle.kts`, `android/settings.gradle.kts`, `android/app/src/main/AndroidManifest.xml`.
- `android/app/src/main/`, `android/app/src/debug/`, `flutter_ui/lib/`, `flutter_ui/pubspec.yaml`, `scripts/`, `patches/obs-studio/`.
- `out/src/obs-studio/frontend/utility/android-tools.cpp`, `out/src/obs-studio/frontend/OBSApp.cpp`, `out/src/obs-studio/frontend/CMakeLists.txt`, `out/src/obs-studio/frontend/cmake/os-android.cmake` and other files referenciados by the parches.

Do not read conversation memory, rollouts, or chat history. The author's conversation context is not review material.

## Expected deliverable

Findings should include EGM severity (Blocker/Major/Nit), current file and lines, the flow triggering the problem, concrete evidence, consequence, and proposed fix. Distinguish confirmed defects, risks requiring verification, and missing evidence. Do not claim execution failures that were not observed. Zero findings does not mean device validation.

## Round 1 configuration

- TargetFile: this file complete, contrastando the afirmaciones with the sources listadas.
- SemanticTarget: `full file`.
- Reviewers: `codebase_details`, `design_critic`, `zoom_out`, in fresh contexts without inherited turns.
- Standards: `criterios.md` for all; additionally, the EGM package's `resources/document_standards/zoom-out-standard.md` for `zoom_out`.
- This is the initial audit and documentary resolution round; changes and later rounds remain subject to the user's decision. It does not constitute EGM convergence.

## Later resolution of Round 1

The first 60 lines retain the reviewed target. The user accepted all eight corrections; implementation status, Qt/Flutter ownership map, pinned Flutter SDK, ISO shutdown, and persistence are documented in `remediacion.md`, with README and Architecture updated. The initial review is not independent approval of those corrections or evidence of convergence. Do not add “pending” warnings that describe already-fixed code as current.
