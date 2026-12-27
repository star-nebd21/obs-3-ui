# Mobile Consolidation Verification and Plan

Date: December 4, 2026. Initial review status. Implementation and its tests are recorded in [Mobile Consolidation Verification](VERIFICACION-CONSOLIDACION-MOVIL-2026-12-04.md).

The application has a broad production foundation, but the previous comparison does not establish overall superiority over other apps. Functions, controls, and specific differences were checked; ease of use, comparative stability, and autonomy require tests under equivalent conditions.

## Scope of this review

- **Reviewed package:** Only the main app, `org.obsandroid.port`, on Samsung SM-S931B. No other app was installed or updated.
- The installed APK's SHA-256 matches the project APK: `6d53401b47890821d9b9d5e1f1f58d6acbb5fdc42470d0998ae247bd3bdfc691`.
- Reviewed Qt, Flutter, Compose, JNI, frontend switching, and streaming configuration code.
- Visited **Qt → Compose → Flutter → Qt** using the app controls, without starting a stream or recording.
- Tested a crop adjustment of **0 → 1 → 0 px** in Qt and on-screen Compose, and in Flutter on the camera. The camera was temporarily unlocked for the test and then locked again.
- Before switching frontends, saved private local copies of the collections. Afterward, compared source identities, items, settings, and filters.
- Repeated existing automated tests for cropping, resources, audio, thermal policy, and callback shutdown.
- Consulted the official documentation of the compared products. No PRISM, Streamlabs, or Larix benchmark was run on the phone.

Evidence is in `out/product-review-2026-12-04/`. Captures and private backups may contain user information and are not part of the public package.

## 1. Production capabilities and comparison with other apps

**Result: The foundation is confirmed; overall leadership is not demonstrated.**

The project uses real libobs and offers scenes, sources, properties, filters, audio mixing, Program/Preview, recording, and multistream. Qt has additional tools. A module or menu being present does not mean every function has been validated in a real stream.

The comparison needs these qualifications:

| Product | Supported by its official documentation | What cannot yet be concluded |
| --- | --- | --- |
| PRISM mobile | scenes with overlays, capture of screen, audio internal/*microphone and avatars; it publishes limits by type of source and modality | that our editor was always dwell able or dwell simple for the same work |
| Streamlabs mobile | scenes, screen and camera simultaneous in Android, chat, alerts, multistream and services of continuity of streaming | that our multistream local equivalga to his services of network or integration of accounts |
| Larix Broadcaster | SRT, RTMPS, several destinos, bitrate adaptativo and controles of captures; in addition documenta other protocolos and functions premium | that nuestra transmission tenga equal robustez, latency or cobertura of protocolos |

Verified references: [PRISM: sources and limits](https://guide.prismlive.com/mobile/guides/widgets-and-effects/others/source-usage-limit-guide), [PRISM: Screencast](https://guide.prismlive.com/mobile/guides/features/screencast/using-screencast), [Streamlabs mobile](https://streamlabs.com/mobile-app), [Larix Android](https://softvelum.com/larix/android/). Each competitor's features were checked against its own documentation; no commercial third-party comparison was used as test evidence.

**Proposed work:** Inventory features in four states: available in the interface, checked on-device, checked in received output, and pending. Log each protocol's input/output separately, including external dependencies and device limitations.

**Completion criterion:** Every advertised feature must have an accessible path and identifiable evidence, or an explicit statement of its requirements and experimental status.

## 2. Touch usability

**Result: Difficulties were observed on the phone.**

| Finding | Evidence | Consequence |
| --- | --- | --- |
| Cropping responds in all three interfaces | Capture and XML from the 0 → 1 → 0 visit; seven repeated Flutter tests | Basic control works in this phase; remaining edge cases include fast gestures, rotated/reflected sources, and restarts in all three interfaces |
| Qt centers the crop control on this phone | `qt-crop.png` | The `move()` call in the code does not guarantee side placement; the control covers an important part of the preview |
| Compose covers almost the entire preview in landscape | `compose-crop.png` | Changes the margins with little visual reference to the composition |
| Flutter requires moving the control to reach every edge | `flutter-camera-crop.png` | In landscape, only part of the editor is visible; the control size must adapt to the available space |
| Other existing controls remain small | Qt sweep, Flutter `_toolBtn`, Compose `SmallChip` | The new cropping control does not resolve the rest of the touch editor |

In the Qt capture, the Crop access button occupies a 125×60-pixel rectangle. At the reported Android density of 480 dpi, its visible height is approximately 20 dp. This measures the visible rectangle, not the entire effective touch area. Qt calculates scales in `QtObsActivity.java` to accommodate the desktop, so a minimum expressed in Qt units does not guarantee the same minimum in Android dp.

The design reference should be Android's **48×48 dp** touch-target guideline, including custom controls; measure the effective area, not just the icon. [Official accessibility guidance](https://developer.android.com/guide/topics/ui/accessibility/apps#large-controls).

**Proposed work, priority P0:**

1. Use a side editor in landscape and a bottom panel in portrait, preserving a visible preview and avoiding control overlap. If space is insufficient, show one selected edge at a time.
2. Adjust Qt touch scaling without indiscriminately enlarging the entire desktop. Enlarge the main action touch areas in Flutter and Compose.
3. Keep Done, Reset, and the active edge value accessible at all times. Unify selection, locking, and action names.
4. Check semantics/accessibility: the Qt control was visible in the capture but did not appear fully in the UIAutomator tree; Flutter also produced an incomplete hierarchy capture because the rest was missing.

**Completion criterion:** Select, move, adjust, lock, crop, restore, and sort with touch in all three interfaces; measure touch targets; keep essential controls on-screen at 320 dp wide in portrait and landscape and at 100% and 130% system font size. The preview must continue showing the source during editing.

## 3. Consistency across Qt, Flutter, and Compose

**Result: Differences in functionality and behavior exist.**

### Verified differences

- **Visual layer order:** Qt and Compose show Chat, camera, and screen; Flutter shows the image first, followed by screen and camera. Compose explicitly reverses the order received from the engine in `ComposeStudioActivity.kt`; Flutter iterates over `_state.sources` directly. The reviewer did not observe that this difference alone changed composition, but it does change how the list is interpreted.
- **Selected transition:** Qt returned to Fading; Flutter showed Stinger, both at 300 ms. The mobile engine loads `android-flutter-transitions.json` in `obs-flutter-engine.cpp`; it does not fully share Qt frontend selection.
- **Collections:** Qt and Flutter provide collection management; no equivalent management was found in the inspected Compose contract/UI.
- **VTuber controls:** Flutter provides gestures, expressions, and framing; no equivalent panel was found in the inspected Compose contract. This does not mean a VTuber source cannot render in Compose.
- **Advanced audio:** Flutter has an explicit editor for monitoring, synchronization, and tracks; the reviewed Compose code provides a reduced mixer.
- **Professional tools:** Output SRT, output NDI, ISO/Replay, PTZ, and Director Deck have specific Qt access, with no equivalent access in the reviewed mobile frontends.
- **Undo:** Qt integration was found; no equivalent general-purpose undo history was found in Flutter/Compose. Resetting crop only restores the editor locally.

### Matriz initial of accesos

This table describes interface/code paths; it does not certify every function on-device.

| Function | Qt | Flutter | Compose |
| --- | --- | --- | --- |
| scenes, sources, properties and filters | yes | yes | yes |
| Move and scale using gestures | yes | yes | yes |
| Touch cropping | yes, briefly tested | yes, briefly tested | yes, briefly tested |
| Program/Preview and recording | yes | yes | yes |
| Basic mixer | yes | yes | yes |
| Collection management | yes | yes | no equivalent access found |
| VTuber gesture/expression panel | yes | yes | no equivalent panel found |
| RTMP and vertical multistream | yes | yes | yes |
| Live graphics | yes | yes | yes |
| Qt-specific tools listed above | yes | no equivalent access found | no equivalent access found |

**Proposed work, priority P0/P1:** Agree on a shared contract for scenes, selection, order, transformations, transitions, and persistence. First correct visual order and transition persistence. Then add collections, advanced audio, and a shared undo history. Expose advanced tools according to actual capabilities without switching frontends automatically during streaming.

**Completion criterion:** The same scenes and actions produce the same order, transition selection, and result after switching between interfaces. Each tool must have equivalent access or a clear explanation of where it is available.

## 4. First-use setup and streaming preparation

**Result: The mobile workflow is mostly manual, and real permission issues were observed.**

Flutter and Compose presets contain RTMP/RTMPS servers and key fields. No equivalent native OAuth sign-in flow was found in those frontends. Existing web docks provide another form of access and should not be confused with native account integration.

During frontend switching, Android's MediaProjection prompt appeared. In landscape on this Samsung/API, Cancel and Next were nearly outside the visible area. Flutter screen capture temporarily had no dimensions, and the editor reported that it was waiting for them. Camera access did allow the test. The user completed the permission flow after returning to Qt. The system dialog layout is not attributed solely to OBS; the app path that invokes it must be verified and addressed.

**Proposed work, priority P0 for permissions and P1 for preparation:**

1. Show per-source states: permission missing, consent pending, enabled, stopped, and error. Offer a resume action instead of waiting indefinitely.
2. Request capture when the user activates it; explain when switching interfaces requires new consent. Test accept, cancel, revoke, and return to the app in both orientations.
3. Prepare initial camera and screen-plus-camera profiles with settings based on the phone's capabilities, starting with 720p30 as a test candidate, not a universal promise.
4. Unify preparation: sources → destination → check → explicit start. Preserve manual RTMP setup; evaluate account connection as a later phase based on each platform's requirements.

**Completion criterion:** Complete both profiles from an empty configuration without searching desktop menus. Canceling permissions must not leave controls waiting without explanation. Never start output when saving or selecting a destination.

## 5. Stability, performance, temperature, and battery

**Result: There is positive evidence, but it is insufficient to compare products or certify all current workloads.**

### Checks repeated in this review

| Check | Result | Actual scope |
| --- | --- | --- |
| *`flutter test ... touch_crop_editor_test.dart` | PASS, 7 tests | Widgets, limits, steps, order of writings and closing; mock bridge |
| `scripts/test-source-performance.ps1` | PASS | Per-source work policy, audio buffers, and preloading, run on the host |
| `scripts/test-thermal-policy.ps1` | PASS | Thermal policy, preview pacing, and bitrate, run on the host |
| `scripts/test-session-gate-device.ps1` | PASS | Standalone ARM64 executable; callback draining and rejection of late deliveries; not a complete app-shutdown test |
| Cropping 0 → 1 → 0 in three interfaces | PASS, brief case | Qt/Compose on-screen and Flutter on camera; controls via ADB |
| Qt → Compose → Flutter → Qt | Visit completed | A cycle with user intervention to grant capture permission; not a sustained test |
| Collection comparison after the visit | Source identities, settings, and filters preserved | Main collection: 14 sources, 5 scenes, 9 items; second collection also preserved |

The comparison detected a difference in the camera item's `pos_rel` despite restoring the same crop. Absolute `pos`, scale, lock state, and all four margins remained equal to the backup. For example, `pos_rel.y` changed from approximately −0,07962805 to −0,07916665. This is not presented as an exact binary restoration. Review conversion between relative and absolute coordinates and ensure a crop-only command does not reapply the entire transform.

### Historical evidence that remains useful

- The November 25 build completed 1800 s with a reported minimum of 30 FPS, recording, two local RTMP outputs, receiver interruption, and file decoding. Battery temperature rose from 42,7 to 44,9 °C while charging, and the maximum thermal level was 3. These results apply to that build and test phase.
- Brief tests on December 3 lasted 25–35 s and included rendering, audio, and local delivery; they do not replace a long test of the current APK.
- RAM readings during frontend switches are isolated samples with different views and capture states. They do not alone demonstrate an advantage for Compose, Flutter, or Qt.

References: [November 25 performance report](VERIFICACION-RENDIMIENTO-2026-11-25.md) and [December 3 validation report](VERIFICACION-MEJORAS-JUEGOS-2026-12-03.md).

### Proposed work, priority P1

1. With the current APK, repeat 60-minute sessions for each profile: camera, screen plus camera, and a browser/live-graphics composition. Measure received and decoded frames, not just the engine counter.
2. Separate local networking over USB from real Wi-Fi, RTMPS with TLS, and SRT Caller/Listener. Test receiver disconnection, Wi-Fi loss, and Wi-Fi switching as separate cases.
3. Test front/rear cameras, real USB, internal audio, microphone, and Bluetooth; revoked permissions; backgrounding; rotation; shutdown; and relaunch. Repeat on another manufacturer before generalizing.
4. Log FPS, render/encode delays, dropped frames, PSS/heap, A/V sync, temperature, and thermal state. For battery tests, measure without charging, with brightness and network fixed.
5. Review command idempotency: crop and reset must not alter position, scale, or other properties. Add engine tests for this condition, reflected cameras, and bounded sources.

**Proposed criteria:** For a 30 FPS profile, receive at least 99% of target frames, with at most 1% dropped by rendering/encoding; A/V sync within ±100 ms; recovery within 15 s after network restoration; and recordings that decode completely. No unexpected shutdown or critical thermal state. An upward memory trend of up to 10% between minute 5 and the final sample is not automatically labeled a leak. Adjust these thresholds if the protocol or phase requires another definition, and document the rationale before testing.

## 6. Measurable comparison and preparation for a stable release

**Result: No controlled comparison between apps exists yet.**

**Proposed work, priority P2, after P0 items are closed:**

- First compare a shared camera profile using the same resolution, FPS, bitrate, audio, destination, and network. Compare games only across apps/modes that support the same workload; Larix Broadcaster and Larix Screencaster are different modes.
- Keep phone, brightness, orientation, starting battery state, and temperature consistent. Rotate app order and repeat three times; use 10 minutes of warm-up and 45 minutes of measurement per run.
- Separate cloud services, bonding, and server-side protection from local phone functionality. Do not equate RTMP reconnection with maintaining a remote stream during cropping.
- Measure usability with equivalent tasks: time to prepare camera, screen plus camera, and a composition; touch errors, steps, and assistance required. Documentation review does not replace this test.
- Identify each build by visible version, date, and review. The current APK uses `versionCode=1` and `versionName=0.0.1-dev`, which do not distinguish user deliveries.
- Keep the main package as the installation target. Do not install a second test app unless the user asks.

**Completion criterion:** Produce a repeatable report with results and limitations, without invented scores or claims of lower usage based only on architecture or RAM captures. Only then decide whether the version can be described as stable.

## Recommended execution order

| Stage | Priority | Concrete work | Exit criterion |
| --- | --- | --- | --- |
| 1. Touch editor and permissions | P0 | Adaptive cropping, visible preview, accessible actions, and explained capture resumption | Manual and automated paths work in all three interfaces, with no essential controls inaccessible |
| 2. Shared state | P0/P1 | Layer order and consistent transitions; cropping without side effects; persistence tests | Repeat 10 frontend-switch cycles with scenes, filters, and transforms preserved; test blocking switches while outputs are active |
| 3. Shared features and setup | P1 | Collections/audio/actions shared according to the matrix; initial profiles and unified streaming workflow | Complete setup tasks from both a new and existing configuration |
| 4. Duration and recovery | P1 | 60-minute tests, network and capture tests, received files and measurements | Meet reception, sync, recovery, and shutdown criteria for target workloads |
| 5. Comparison and release | P2 | Equivalent tests against other apps and version identification | Reproducible evidence, documented limitations, and a results-based stability decision |
