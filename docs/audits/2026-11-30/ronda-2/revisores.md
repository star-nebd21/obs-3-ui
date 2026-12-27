# Goldfish Reviewers — Round 2

The three reviewers were launched with `fork_turns: "none"` and completed their tasks. They received the official persona, complete target, standards, and explicit GoldfishContext. They confirmed full reading, source-only review, no changes to chats/memory, and no builds or independent tests. Tests run by the Elephant are distinguished in the consolidated report.

## codebase_details — completed

**Confirmed reading:** `agents/codebase_details.md`, complete target `remediacion.md` (68 lines), `criterios.md`, `ronda-2/configuracion.md`, and GoldfishContext.

### codebase_details-2-1 — Nit

The original evidence cited for the barrier does not contain its result. `remediacion.md:48` points to `session-gate.log:1`, which contains only the ADB push; `test-session-gate-device.ps1` saves the actual `Invoke-Recorded` result in another file. The original data does not permit verification of PASS/60,000 attempts, but does not show a code failure. The reviewer proposed retaining/linking the effective result and distinguishing the original run from the replay. The reviewer did not run the test. The Elephant reported a replay with 2,490 accepted/57,510 rejected and file `ronda-2/session-gate-result.log`; the reviewer did not treat that message as an independent code test.

No confirmed Blocker/Major findings were found in the inspected paths. Static review supported Preview publication and reset without the mutex (`obs-flutter-engine.cpp:186–240,2119–2198`), ISO barrier, switching reservations/acknowledgment, merged helper, audio changes between collections, service preservation, SDK/fingerprint, and Qt/Flutter documentation. The reviewer did not examine the `groups` contract found by another reviewer.

The reviewer inspected C++/service/RTMP persistence, preflight and fingerprint, C++/Java fixtures, Gradle/CMake, scripts/evidence, and JNI, Qt/Flutter/host/switch, and worker paths. They did not run tests, apply patches, or test devices, GUI, network, SAF, or multiple encoders, and did not certify universal race-freedom. Explicit limitations were not elevated to failures by themselves.

## zoom_out — completed

**Confirmed reading:** `agents/zoom_out.md`, complete target (lines 1–68), `zoom-out-standard.md`, `criterios.md`, configuration, and GoldfishContext.

### zoom_out-2-1 — Blocker

The integrated save can consolidate a Qt collection without its groups. Qt excludes groups from `sources` and saves them in `groups` (`OBSBasic_SceneCollections.cpp:835–854,871–884`); loading concatenates the arrays (`1269–1274,1348`). Flutter loads only `sources` (`obs-flutter-engine.cpp:731–749`); no alternative handling of `groups` was found in that file or `studio-ops`. Libobs omits `group_item_backup` and discards items whose groups do not exist (`obs-scene.c:1133–1148`; backup generation at `1339,1362–1374`). The merged saver replaces `sources` using the incomplete scene (`obs-flutter-engine.cpp:603–635`), and close-time saving now reaches this path after volume/mute changes (`1792–1808,2075–2076`).

Trigger: collection with a group saved in Qt → open in Flutter → change volume/mute → close/switch mode. The on-disk reference that incorporates the group into Program may be deleted, even though `root.groups` retains its object. This is conditional loss of persisted composition, not a universal P0 or an incident observed by the reviewer.

The reviewer proposed reusing the Qt contract: load `sources + groups` and save groups separately from `sources`, avoiding duplicate UUIDs and improperly retained stale groups. Keep the single helper; do not create a new engine/general abstraction. The current fixture without groups (`egm-regression.cpp:60–69`) does not cover this property.

The reviewer rejected divergence in `.json`, the need to replace the barrier, and the claim of recursive/duplicate saving: those mechanisms do correspond to the code. They inspected Java/JNI/Qt switching, patches, service persistence, SDK/fingerprint, documentation, and evidence. They did not run GUI/network, driver, real ISO, SAF, or patch tests. Result: 1 Blocker, 0 Major, 0 Nit.

## design_critic — completed

**Confirmed reading:** `agents/design_critic.md`, complete target, `criterios.md`, configuration/GoldfishContext. REVIEW mode; read-only.

### design_critic-2-1 — Major

The RTMP error callback modifies `g_stream_error` without synchronization (`obs-flutter-engine.cpp:1213–1220`; record at `1300`, read at `1505`, JNI polling at `2103–2106`). RTMP can stop from connect/send (`rtmp-stream.c:1499–1550,721–737`); `obs-output.c:2564–2575` and `callback/signal.c:290–305` call the callback directly on that thread. It writes the `std::string` without sharing the mutex that protects the frontend reader. A check that already read `g_stream_stopping=false` at `1434` can copy `c_str()` while the callback reassigns the string; the later atomic store does not protect that read.

Trigger: connection/disconnection error with a message while Flutter checks state (`main.dart:245–247`). Impact: C++ data race, inconsistent text, or invalid memory; no crash was observed. The reviewer proposed a dedicated mutex for all reads/writes or a safe event to the controller. Do not simply acquire `g_fe_mutex` in the callback: stop/release may wait for callbacks/threads while holding it. The local-output fixture without network does not exercise this path. No network or sanitizer test was run.

The reviewer did not reopen the original Preview deadlock or removed ISO resources: they confirmed the strong reference, reset without the controller mutex, and scope during release/notification. Stop timeouts do not imply UAF: `obs_output_release` waits for the stopping event/thread. Qt checks/saves in the GUI, counts six workers before launching them, and rejects callbacks after close; switching requires acknowledgment/ESRCH. GUI/SAF/ISO/driver limitations were not elevated to findings by themselves.

The reviewer inspected the gate, ISO/replay, engine/session, Java for both modes/host/switch/WebRemote, Qt/patch 0015, libobs output/video/signals, RTMP, and fixtures/evidence. They did not thoroughly cover persistence, authentication, reproducibility, or all plugins/production workflows. Result: 1 Major, 0 Blocker, 0 Nit.
