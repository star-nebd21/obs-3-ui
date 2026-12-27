# Goldfish Annotated Review Report — Final Round (3)

**Target:** `docs/audits/2026-11-30/remediacion.md`, full file, 84-line snapshot in `target-revisado.md`.\
**Result:** **non-clean**; 0 Blocker, 1 Major, 0 Nit.\
**EGM convergence:** not reached. Round 2 was non-clean, and this final round also contains a new Major.

## Reviewer results

Three new reviewers completed: `codebase_details`, `design_critic`, and `zoom_out`. There were no failures or missing reviewers. Full findings and limitations: `revisores.md`.

The R2 findings about Qt groups and RTMP error synchronization **did not recur**. All three reviewers found the separate handling of `sources`/`groups` consistent; error publication/reading uses a dedicated mutex. The code reviewer confirmed that the target correctly distinguishes the two barrier results. This confirms the corrections on the inspected paths without expanding the limitations of the synthetic tests.

## Prioritized finding

### EGM-R3-01 — design_critic-3-1 — Major — a Java export can start after the final interface-switch check

- **Target locations:** `remediacion.md:11,54`.
- **Related code:** `ObsHost.java:39–57,146–163`; `QtObsActivity.java:672–799,1242–1284`; `ModeSwitchActivity.java:40–47`; `obs-session.cpp:326–364,459–460`.
- **Discrepancy:** `reserveUiSwitch()` rejects an export that is already enabled, but does not prevent `recordingExportStarted()` from incrementing the counter after reservation. `switchUiProcess()` checks the counter under the lock and releases it before launching the switch activity. `ModeSwitchActivity` kills the old process. There is a window between the final check and handoff in which the native callback can start a SAF/MediaStore copy on a worker in that process.
- **Impact:** The process may die while copying a recording, leaving the published export incomplete or a MediaStore item pending. The original file remains because it is deleted only after the copy completes; loss of the original is not claimed.
- **AI Suggestion:** **PROPOSE FIX**.
- **Recommendation:** Unify reservations with admission of export callbacks, or cancel switching and drain every export started before handoff. Add concurrent regression coverage for the final window.
- **Evidence and limitations:** Inferred statically from calls and existing locks. This race was not reproduced with real SAF/MediaStore. The current regression tests only an export counted before reservation.

## Snapshot evidence

The completed target has 84 lines; SHA-256 `4fc85fb82b1a770ca0c6493cd18555cf01b1c113dd2b089ea8692b9001058b19`. The **155 source files** recorded at the start retained the same fingerprints at close, and the live target matches the snapshot. See `fuentes-inicio.json` and `fuentes-fin.json`.

## Decision

At review close, this requested final round remained **non-clean** due to the new Major. No code was changed and no tests/builds were run during the audit. Rounds 2 and 3 are not two consecutive clean rounds; therefore, convergence must not be declared. The review stopped in accordance with the latest EGM procedure.

## Follow-up after the audit

After the review, the user approved applying the correction. Export draining and concurrent device regression were implemented; the Major is resolved in local code. This implementation **does not change the historical finding** or equal a new Goldfish round. Details, evidence, and limitations: [`resolucion-R3-01.md`](resolucion-r3-01.md).
