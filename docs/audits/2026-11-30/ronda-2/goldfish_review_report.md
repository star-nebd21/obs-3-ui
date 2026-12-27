# Goldfish Annotated Review Report — Round 2

**Status: resolved.** The three approved corrections have been applied and validated; the original review remains non-clean and another EGM round is required to evaluate convergence.

**Date:** November 30, 2026, America/Asuncion.\
**Target:** `docs/audits/2026-11-30/remediacion.md`, full file, lines 1–68; exact copy in `target-revisado.md`.\
**Git base:** `711c1456a24b8e2149ba59f6a4258bc9d97ebf22` plus the locally accepted corrections.\
**Review status:** Completed and **non-clean** (1 Blocker, 1 Major, 1 Nit); EGM convergence has **not** been reached. The code was not modified during the review. In a later update on November 30, the user approved the three corrections; they have since been implemented and device regression passed. Another EGM review is still required to evaluate whether the checkpoint converges.

## EGM audit result

Three new reviewers completed their work: **3 unique findings: 1 Blocker, 1 Major, and 1 Nit**. There were no failed reviewers, retries, or duplicate findings. The assigned severities are preserved; all three were classified **PROPOSE FIX**. None was CONTEST, ESCALATE, or DECLINE.

EGM-04 reopens **for collections with groups**: the unified helper works, but loads and saves based on an incomplete collection. The RTMP race is an additional defect found in this review; the callback was already unsynchronized in the previous HEAD, so it is not attributed to the remediation. The Round 1 Preview deadlock and ISO-draining findings do not reopen based on the evidence inspected.

Round 1 had unresolved issues and this round still has Blocker/Major findings: **zero consecutive clean rounds**. Passing fixtures do not substitute for the review result or cover every product combination.

## Method

The official EGM package `46933754e63c0424daa9c270d7e0734245d79560` and configuration in `configuracion.md` were reused. `codebase_details`, `design_critic`, and `zoom_out` were dispatched directly with `fork_turns: "none"`. All three confirmed they read the complete persona, target, standard, and GoldfishContext; their reports, limitations, and findings are in `revisores.md`. The parent's turn history was not passed, and memory was not consulted to complete the document context. Exclusion of host instructions was not demonstrated.

The Elephant compared sources, ran the checks below, and recorded fingerprints for **155 files** in `fuentes-inicio.json`; those files did not change during the review. Historical reports remain available. The agent created for the group test only inspected application code and did not modify the user's collections.

## Source replay

**Repeated PASS:** The 15 patches were applied sequentially with `git apply --check`/`git apply` in another local copy of the pinned OBS source. All **111/111 LF hashes** matched, both in that copy and in the current derived tree. Evidence: `reproducibilidad.json`. Dependencies were not fully reconstructed and the complete APK build was not repeated because the sources remained identical.

## Repeated regression on Samsung

**Repeated PASS:** `test-egm-device.ps1` via USB ADB in the isolated `org.obsandroid.port.egmtest` application on Samsung SM-S931B, API 37 (serial omitted). Run ID **`b043f1a61e8a4452b65bd8f46c2e1022`**; evidence: `device-regression.json` and `regresion-repetida.log`.

The diagnostic and delivered APKs were compared for **JNI, libobs, and Qt** libraries; they are identical (`binarios-comparados.json`). The test rechecks Preview/reset, simple-fixture persistence, audio between collections, service fields, ISO barriers, local output, and Java export reservation. It does not log camera/microphone input or start network output. It does not include Qt groups or RTMP failures, so it does not contradict this round's findings.

**Repeated barrier PASS:** `test-session-gate-device.ps1`, **2,490 accepted + 57,510 rejected = 60,000 attempts**. The effective `Invoke-Recorded` evidence is in `session-gate-result.log`; `session-gate.log` retains only the wrapper's captured output.

## Dart analysis and change verification

**PASS:** `flutter analyze --no-pub`, run from the port root, completed without issues in 34.3 s (`flutter-analyze.log`). This is static analysis, not a visual or network test. `git diff --check` passed with the repository's normal configuration.

## Additional test of the group contract

A small ARM64 executable was compiled against **the current libobs** and run on the Samsung with synthetic data in three independent processes: create collection, load through Flutter, and load through Qt controls. Reproducible source: `group-contract.c`; full log: `group-contract.log`.

```text
GROUP_FIXTURE_CREATED group_reference=present groups_array=1
GROUP_CONTRACT_REPRO group_found=0 resaved_program_items=0 groups_array=1
GROUP_CONTRACT_CONTROL group_found=1 resaved_program_items=2 groups_array=1
```

Loading **`sources` leaves the scene without the group and serializes no group items; loading **`sources + groups`** preserves the reference (including the group item and its backup in the serialized form). No user collection was observed to be lost, and the complete interface was not run: this test confirms the causal libobs contract used by the current loaders. It does not initialize scenes, capture, or network.

The first test, which performed two cycles in the same process, emitted destruction warnings when the harness closed; it was discarded and retained in `group-contract-attempt1.log`. The result used is the three-process test, which isolates loading/saving and does not claim to validate shutdown.

## Prioritized findings and suggestions

### EGM-R2-01 — zoom_out-2-1 — Blocker — a collection can be saved without its Qt groups

- **Location:** Revised target `remediacion.md:12,38` (EGM-04); `obs-flutter-engine.cpp:603–635,731–749,1792–1808,2075–2076`; `out/src/obs-studio/frontend/widgets/OBSBasic_SceneCollections.cpp:835–854,871–884,1269–1274`; `out/src/obs-studio/libobs/obs-scene.c:1133–1148`.
- **Discrepancy:** Qt saves groups separately and concatenates both arrays when loading. Flutter loads only `sources`. Libobs discards references to missing groups and omits `group_item_backup`; the merged helper then saves the incomplete scene from `sources`.
- **Trigger:** Qt collection containing a group → open in Flutter → change volume/mute → close or switch mode. A CRUD operation that invokes the helper reaches the same path.
- **Impact:** Group composition may disappear, and the persisted group reference may be lost. The fact that the object remained in `root.groups` does not restore its inclusion in the program scene. The minimal test confirmed that the reference is lost when loading/serializing without `groups`; it did not exercise the Qt/Flutter touch interface.
- **AI suggestion:** **PROPOSE FIX**.
- **Justification:** Source analysis and the control run agree. The loader limitation predates the remediation, but the new close-time save expands the paths that can consolidate an incomplete scene. This reopens the preservation scope of EGM-04.
- **Proposed code edit:** In `load_scene_collection_from_disk`, combine `sources` and `groups` before deduplication and `obs_load_sources`, respecting UUID and identity. In `save_scene_collection_merged_locked`, save current groups in `groups`, excluding them from `sources`, in line with the Qt contract; update/delete stale entries and avoid duplicate UUIDs. Preserve filters and the single helper.
- **Proposed tests/documentation:** Add a Qt group fixture with children, transforms, visibility, and filters; test Flutter load → audio edit → close → reload using the Qt contract, in addition to group rename/deletion. Update EGM-04 without claiming coverage that the simple fixture does not provide.

### EGM-R2-02 — design_critic-2-1 — Major — race when publishing RTMP errors

- **Location:** `obs-flutter-engine.cpp:1213–1220,1300,1434,1505,2103–2106`; `rtmp-stream.c:1499–1550,721–737`; `libobs/obs-output.c:2564–2575`; `libobs/callback/signal.c:290–305`.
- **Discrepancy:** Stop can issue from connect/send and directly invokes `fe_stream_stop_cb`, which reassigns `g_stream_error` without synchronization. Polling reads/copies `c_str()` under `g_fe_mutex`, which the callback does not share.
- **Trigger:** RTMP failure/disconnection with a message while Flutter checks state. Reading `g_stream_stopping=false` does not prevent a write from starting before the text is copied; a later atomic store does not protect that access.
- **Impact:** C++ data race and possible invalid or inconsistent text read. This is a static finding; it was not reproduced with network traffic or a sanitizer, and no observed crash is claimed.
- **AI suggestion:** **PROPOSE FIX**.
- **Justification:** The call chain connects the network-thread callback to the frontend reader. `git show` confirmed the callback was already the same in HEAD; this is an additional finding, not a regression attributed to this session's changes.
- **Proposed code edit:** Protect **all** reads, assignments, and clears of `g_stream_error` with a dedicated mutex, or deliver a safe event to the controller. Copy the text under that mechanism and release it before other libobs calls. Do not acquire `g_fe_mutex` in the callback, because stop/release may wait for that thread while holding it.
- **Proposed tests/documentation:** Exercise error publication from another thread during polling and stop/retry; include the error path with a local receiver where appropriate. Keep this evidence distinct from authentication or public transmission evidence.

### EGM-R2-03 — codebase_details-2-1 — Nit — original barrier log is incomplete

- **Location:** Revised target `remediacion.md:48`; `docs/audits/2026-11-30/session-gate.log:1`; `scripts/test-session-gate-device.ps1` and `Invoke-Recorded`.
- **Discrepancy:** The original evidence file contains only the ADB push and does not allow verification of PASS/60,000 attempts. The actual result is logged in another file. This is not a functional barrier failure.
- **AI suggestion:** **PROPOSE FIX**.
- **Justification:** The original data is incomplete; the Round 2 replay does preserve the result in `session-gate-result.log`, with 60,000 verifiable attempts.
- **Proposed edit:** Distinguish the original run from the replay and link the effective log; do not retroactively substitute one run's numbers for the other's. New evidence is already saved in this round's directory.

## Confirmations and limitations

Reviewers supported removing the controller lock during rendering, resetting without that lock, full ISO-stop scope, use of a single save helper without recursive locking, per-collection global channels, service preservation, SDK/fingerprint controls, and documentation of both modes. That coverage does not invalidate the specific group finding.

They do not consider the stated limits—SAF, ISO with multiple encoders, restoration after driver failure, full GUI, public network, long duration, or multiple manufacturers—to be bugs by themselves. They also do not reopen the stop UAF based only on a timeout: libobs release waits for the stopping event/thread. No other engine or general redesign is needed to resolve these findings.

## Remediation after the review

After the review, the user indicated that the three corrections had been applied. The round remains recorded as **non-clean** and does not declare convergence without a later review.

- **EGM-R2-01 (Blocker): corrected.** The loader concatenates `sources` and `groups` before loading and deduplicates UUIDs/names; saving writes both lists separately and excludes groups from `sources`. It also filters groups from switchable-scene lists and retains filters from unloaded plugins. Regression creates groups, changes names and transforms, verifies child visibility/locking, prevents duplicates, deletes groups without resurrection, and validates saving when the engine stops. Evidence: `device-regression-fixed.json`, run ID `6d016f67dfbf44c3a96b24e09ea4c794`.
- **EGM-R2-02 (Major): corrected.** All reads, writes, and clears of `g_stream_error` use a dedicated mutex; the callback does not acquire `g_fe_mutex`. The test calls the production stop callback with errors of different lengths from a writer thread while JNI reads state: 6,000 publications and 500 reads, PASS. Evidence is in the same JSON. No real RTMP server or ThreadSanitizer was used.
- **EGM-R2-03 (Nit): corrected in documentation.** The effective logs for the original run and replay are linked separately, preserving their counts (3,564/56,436 and 2,490/57,510); run data is not exchanged.

The regular debug APK with OMT and Advanced Scene Switcher was rebuilt; its identifier is `org.obsandroid.port`. SHA-256 and command are recorded in `../artefacto.json`; build evidence is in `final-gradle-build.log`. The regression application uses `org.obsandroid.port.egmtest`, starts no network output, and did not install the regular APK over the daily-use application.

**Next EGM review:** Pending. The passing fixture and updated APK resolve this round's proposals in the local tree, but do not retrospectively make the review clean or establish convergence.
