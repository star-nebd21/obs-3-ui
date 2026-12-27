# Goldfish Findings — Final Round (3)

the Three reviewers launched  in new contexts with *`fork_turns: "none"`. They revised in mode reading. They confirmed reading of his people, of the snapshot complete of 84 lines and of all the standard assigned. They did not compile neither they executed tests. the review of the code Covered functions and notable routes; it does not pretend reading line by line of each source extensive.

## codebase_details — completed

**result:** without findings accionables.

It confirmed that the loader and the saver Flutter treat *`sources` and *`groups` according to the hire Qt and contrasted the fixture/*evidence. It confirmed mutex of error RTMP, path of the callback, conteos effective of both logs of barrier, and revised paths pertinent of Preview/reconfiguration, ISO/*replay, change of mode, service and fingerprint.

**Limits:** it did not revise all the lines of the files C++ extensive; it examined symbols and notable ranks. without server RTMP Real, ThreadSanitizer neither alternation complete of screens Qt↔*Flutter.

## design_critic — completed

### design_*critic-3-1 — Major — the reservation of change of interface leaves start to concurrent export

- **scope congelado:** `target-revisado.md:11,54`.
- **Observation:** *`ObsHost.reserveUiSwitch()` verifies *`sRecordingExports == 0` and reserves the change under *`UI_SWITCH_LOCK`. however, *`recordingExportStarted()` increases the counter even with the reserves enables. *`switchUiProcess()` Goes back to look the counter under the lock, but releases it before of create/*launch *`ModeSwitchActivity`; that activity kills afterwards the PID previous.
- **Causal chain:** to ending native can invoke *`QtObsActivity.onRecordingFinished()` after of the latest reading of the counter. that callback starts to Copy SAF or MediaStore in to worker of the process previous. if the process of change Kills that PID before of that the worker end up, the copy public remains incomplete. the Original  deletes only after to copy complete; by this does not affirm  loss of the file source.
- **Recommendation:** coordinate admission of exports and handoff with to unique protocol that prevent that to callback begin after of the closing of the door, or cancel the change and drain any export new before of kill the process. add Concurrent test in the window between the latest check and the handoff.
- **Evidence inspected:** `ObsHost.java:39–57,146–163`; `QtObsActivity.java:672–799,1242–1284`; `ModeSwitchActivity.java:40–47`; JNI path `obs-session.cpp:326–364,459–460`; regression `EgmRegressionActivity.java:47–51`.
- **Limits:** defect inferred of the interleaving static, no played in to device during this review. the fixture current only Covers the export already contabilizada before of reserve; no runs to copy SAF/*MediaStore real.

It did not find that reappeared the findings previous of groups or RTMP in the paths that inspected.

## zoom_out — completed

**result:** without findings accionables.

It confirmed that the persistence *`sources`/*`groups` agrees with Qt/*libobs and that the paths examined of the accesores RTMP use mutex. It revised *`OBSBasic::Save/LoadData`, the handle of groups of *`obs-scene.c`, the paths of stop in libobs/*RTMP, the harness of groups and evidence.

**Limits:** it revised in context the sources long of engine, output and RTMP; it did not execute tests neither builds. without GUI Complete, session RTMP real neither validation in several devices.

## Aislamiento and completitud

The judgments do not contain the Control marker that remained only in the parent context. All three reviewers completed; none reports *`not run`. The Final fingerprint records zero changes across the 155 source files, and the live target continues to match the frozen snapshot (*`fuentes-inicio.json`, *`fuentes-fin.json`).
