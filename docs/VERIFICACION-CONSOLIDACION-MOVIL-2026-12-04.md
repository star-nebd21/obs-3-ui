# Mobile consolidation: implementation and validation

Verified on December 4, 2026, on a Samsung SM-S931B using the main package `org.obsandroid.port`.

## 1. Feature inventory and comparison

Code availability is distinguished from visual checks and receipt of a real output. The following inventory does not certify a feature merely because it appears in a menu.

| Feature | Current access | Device status in this report | Received output / requirements |
| --- | --- | --- | --- |
| Four-edge crop, 1/10 steps, reset | Qt, Flutter, and Compose | Validated; Flutter and engine tests completed | See transform tests; original source pixels are unchanged |
| Undo/redo transforms | Qt retains its history; Flutter/Compose share a 64-edit session history | Compose: +1 → undo → redo → undo; JSON item identical to backup | Does not include scene/source uploads or downloads; history does not persist across process changes |
| Layer order | Top-first list in all three interfaces | Interface changes validated | Native composition order is preserved |
| Transition and shared collection | OBS collection, stable transition ID, configurable settings | Validated | Preserves inputs for unselected transitions; previous mobile file remains as a migration backup |
| Collections | Existing in Qt/Flutter; create, select, and rename added to Compose | Build confirmed; visual flow pending | Collection changes are blocked while engine outputs are active |
| Advanced audio | Balance, sync, and tracks in Compose; existing in Qt/Flutter | Build confirmed; visual flow pending | Native advanced monitoring is unavailable in the mobile engine and is not presented as functional |
| VTuber controls | Gestures, expressions, and framing added to Compose | UI built; real model pending | Requires an enabled source and model-supported expressions; VMC requires an external tracker |
| Camera/screen preparation | Flutter: new scene; Compose: additional controls | Validated | Creates a scene, candidate 720p30 camera captures, and screen capture capped at 1280; preserves canvas, profiles, and destinations. Reuses the global Android microphone if one is already active |
| Screen capture | Explicit activation; mobile status/retry; Qt Tools action | Accept/cancel/retry validated | Requires Android consent; a process change may require consent again |
| Local RTMP, multistreaming, and recording | libobs engine and isolated local-output test | Short test passed; long run interrupted | Explicit start is preserved; scene creation, settings saves, and destination selection never start an output |
| SRT, NDI output, ISO/Replay, and PTZ | Qt-specific paths; Compose indicates that path | No new validation of these tools | SRT Caller/Listener, NDI with an external library, and real hardware are tested separately |
| OMT, UVC, Bluetooth, VMC, public RTMPS | Availability depends on module, hardware, and service | Not certified by this report | Local USB connections do not replace cross-device tests |

PRISM and Streamlabs were not installed on this phone. Larix Broadcaster does appear in the package inventory, but equivalent cross-product tests have not yet been run. No battery, temperature, or performance advantages are attributed to the architecture of any interface.

## 2. Touch editor and accessibility

At the user's request, Qt restores the floating dialog and the four sliders from the previous crop editor. Flutter retains the responsive dialog with preview, and Compose retains the integrated panel. Both mobile frontends show the active border at the same time.

The Qt source bar restores its previous size. Both mobile editors retain step and increment controls for precise adjustment.

Flutter tests: nine cases with a simulated bridge, including 320×640 and 780×360, text at 100% and 130%, pixel bounds, 1/10 steps, closure during writes, and a preview without overlap. These do not amount to testing every app button.

## 3. Shared state and preservation

Crop-only commands no longer reapply the full transform. The native test creates six private combinations of mirrored/unmirrored sources and NONE/STRETCH/INNER bounds, with rotation and fractional position. It crops/restores and compares the complete serialized item; it also tests extreme margins while preserving a pixel. Result: PASS, six cases, without changing the user's scenes.

In Compose, +1 → undo → redo → undo was run on the camera. The complete saved item matched the backup from the start of the test, with no differences. Lock settings changed by the user before handing over the phone are part of that backup and are not reverted to an earlier copy.

## 4. Permissions and setup

Loading a scene does not request MediaProjection automatically. The user enables/resumes screen capture. The host presents system consent in portrait orientation to avoid buttons being cut off as observed in landscape. In the updated APK, tapping Screen in the Qt source bar displayed the permission dialog in portrait; it was canceled and reopened successfully. After consent was granted, Android registered full-screen projection for OBS. Both screen and camera delivered video to the compositor during the short test.

Templates prepare sources and a new scene while preserving the sequence sources → destination → check → start. They do not replace capability validation, change saved keys, or start streams. The existing manual RTMP flow remains unchanged.

## 5. Runtime, recovery, and received media

The short screen + camera test passed 24 samples at 720p and 30 FPS. FFmpeg decoded the recording and all four received segments. After both receiver connections were closed, the two outputs recovered in 7 seconds. Maximum Android thermal state was 0, and battery temperature was 35,2 °C at both start and finish. Local evidence: `out/performance-checks/screen_camera-20261204-101907/summary-host.json`.

The long screen + camera run was interrupted. At sample 62, the receiver was deliberately stopped, and both outputs recovered by sample 69. At sample 1297, both lost connection simultaneously, and the phone stopped reporting USB charging. ADB showed a different transport identifier after the interruption. Both outputs were still trying to reconnect when the session was closed. The latest sample with camera, screen, and recording was 1554; the next returned `Session shutting down`. The probe report initially attributed the problem to the camera because that sample lacked capture measurements.

| Recovered media | Result |
| --- | --- |
| Local H.264/AAC recording | 28 min 03 s, 50 504 decoded frames, 1280×720 |
| RTMP A and B after first scheduled interruption | Each segment recorded 21 min 42 s and 39 047 frames |
| RTMP A and B before first interruption | Both segments were recovered and decoded |

FFmpeg decoded all five files without errors. Battery temperature rose from 35,2 to 39,3 °C and maximum thermal state was 2. The engine reported a sampled minimum of 28,06 FPS. A 60-minute result and recovery after physical USB loss remain outstanding. Local evidence: `out/performance-checks/screen_camera-20261204-102014/partial-media.json` and `report.json`.

The probe was fixed to preserve shutdown errors and automatically recover partial media. The Java build check passed. The phone is still using the APK identified below. Camera and browser runs remained queued until OBS exited. The setup uses a local RTMP receiver through ADB reverse, two outputs, a controlled receiver interruption, and private recording. Thermal, memory, and received/decoded media measurements must be recorded per profile. The phone remains USB-charged, so these data are not a battery-life measurement.

The screen + camera replay was stopped at the user's request to free the phone. The final state recorded 3249 samples, 106 139 recorded frames, 30 FPS, 39,7 °C, and thermal state 1. The count corresponds to nearly 59 minutes at 30 FPS. Both RTMP outputs were still active, with zero drops reported in the final sample.

During replay, Android reassigned the USB transport and both tunnels were lost. They were reopened through ADB, and both RTMP outputs reconnected while OBS continued recording. This recovery required intervention on the PC. FFprobe opened the six received 720p segments. The original MP4 was copied to the PC. FFmpeg decoded its 106 140 frames at 720p30 and detected a damaged AAC packet at the end of the file. A repaired copy was saved without re-encoding the video and decoded from beginning to end without errors. It retains all 106 140 frames through 58 min 58 s and 58 min 57,899 s of audio. The original remains separately available. Evidence is in `recording-verification.json`, `recording-remux.log`, and `recording-repair.json` in the same folder, plus `out/performance-checks/screen_camera-20261204-105548/stopped-by-user.json`.

The main OBS process was closed, receiver tunnels were removed, and queued camera/browser runs were canceled.

Automatic camera-tunnel recovery was then tested for 80 samples. The ADB USB transport changed from 20 to 21 after a controlled ADB restart at sample 20. The controller restored both tunnels at sample 23, and both outputs recovered at sample 27. Recording remained enabled. FFmpeg decoded the MP4 and all four received segments without errors. ADB was restarted while the cable remained connected. Evidence: `out/performance-checks/camera-20261204-132509/usb-reset.json` and `summary-host.json`.

The first long camera run stopped when the test window was recreated after an orientation change. Android opened another probe instance, which attempted to start duplicate outputs. The original run reached 103 samples. The corrected probe reuses the existing session when the window is recreated and offers a stop action that lets the file finish. The screen was rotated on the Samsung during the test; the identifier was confirmed unchanged, and the probe was stopped. FFmpeg decoded the partial MP4 without errors. Evidence: `out/mobile-consolidation-2026-12-04/probe-lifecycle-device.json`.

The browser run completed 3600 samples. The MP4 lasted 65 min 22 s (117 653 frames) and decoded completely, along with all four RTMP segments. Both destinations recovered the connection 7 samples after the scheduled interruption. The engine recorded a minimum of 30 FPS, maximum thermal state 1, and PSS of 574 MB at minute 5 and 575 MB at the end. Evidence: `out/performance-checks/browser-20261204-133024/summary-host.json`.

The camera replay using the corrected probe received a stop command from the phone. It shut down outputs correctly and recorded 534 samples with a minimum of 30 FPS, maximum thermal state 1, and recovery from the scheduled interruption in six samples. The MP4 contains 9 min 56 s of 720p30 and 17 878 frames. FFmpeg decoded the recording and all four RTMP segments without errors. The target camera runtime remains pending. Evidence: `out/performance-checks/camera-20261204-143840/cancelled-media.json`.

Validating durations and A/V timestamps alone does not demonstrate perceptual synchronization within ±100 ms. A local network over USB does not represent Wi-Fi, network mobility, or continuity with a cloud service.

## 6. Delivery and stability limits

The main APK used for screen + camera, the short USB test, and long browser run had SHA256 `777ad10e7bec281c345c95009dcb51a37414bb96b73e1d2dc87e3fadc7e1afb1`. Only the main package was updated afterward with the corrected probe for the camera replay. Installed version `0.1.0-dev.20261204+4959c4588fde` matches the local APK with SHA256 `0fbeb25bbce28ea411501c626bf6899b957fe6ebb8556ba26a1a2545af80379f`.

`versionCode=2026120401`; name `0.1.0-dev.20261204+<source fingerprint>`. The fingerprint identifies the actual local Android code, both mobile frontends, and the Qt adaptations. Version information appears in Qt Tools and mobile status information.

Evidence and private backups remain in the local `out/` directory, which is excluded from the repository.

The build remains labeled as development. Tests on other manufacturers, USB cameras, real Bluetooth, external protocols, unplugged battery life, and controlled competitor comparisons remain separate requirements before announcing a stable release.
