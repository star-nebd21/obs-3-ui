# Subsequent Resolution — EGM-R3-01

**Status:** Fix applied and device regression passed. The test was run after the R3 determination and with user approval. This does not change the historical round result or constitute a new Goldfish round.

## Correction

- `AndroidSessionGate` now provides nonblocking shutdown for ISO operations. Preflight freezes and drains output producers; if an ISO operation is already in progress, it reopens the gates and rejects the switch. If no operation is active, it checks outputs with admission closed and keeps the gate closed during handoff.
- Multistream, vertical recording, and backtrack start/stop methods participate in the session gate. Vertical stop retains its scope until after dispatching the file callback to Java, even after releasing the multistream mutex.
- If Qt detects work or an active output, preflight reopens the gates before rejecting the switch.
- The Java counter continues to retain the handoff while an already-started public copy is pending. The regression now covers the case where export begins after reserving the switch.

## Regression

**PASS**, Samsung SM-S931B, Android API 37, isolated package `org.obsandroid.port.egmtest`, run ID `3398b90f159449e9b65b5497709972d2`. The complete result is in [`device-regression-R3-01.json`](device-regression-R3-01.json).

The test pauses the vertical-stop operation after its mutex is released. In the EGM build, this pause produces a synthetic path and runs the JNI callback to the test's Java host; the concurrent handoff attempt must wait for the callback to return. It also verifies that a Java export accepted after reserving the switch prevents handoff until the counter returns to zero. The ISO case checks that an existing ISO operation makes preflight reject the switch without destroying the session.

Artifact used: `out/egm-remediation-2026-11-30/egm-regression.apk`; SHA-256 `DA68A2D9AD2F4788DDC0167688B5B0D36C800F955CCD726A9B63B6697899E4F7`. Only the regression package was installed; the regular app was neither installed nor replaced.

The test launcher clears data for the isolated package and its Android task before each run, providing fresh directories and passing `run_id` to `onCreate`. Two earlier clean attempts failed before reaching the handoff case (`preview callback not reached` and `explicit key edit dropped service fields`); the PASS run noted here includes the complete suite, the JNI→Java callback, and both Java/native handoff cases.

## Limitations

No real SAF/MediaStore copy or complete Qt↔Flutter screen switch was performed. The test validates dispatch of the JNI callback to Java and handoff retention, but not the content published to the gallery. The EGM R3 determination retains its historical **not clean** status; there was no new review by the three auditors.
