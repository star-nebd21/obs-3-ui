# Automatic Director: Advanced Scene Switcher on Android

Date: 2026-11-24. Experimental test on Samsung SM-S931B, ARM64.

The original Advanced Scene Switcher 1.37.2 plugin, revision
`6b8e666d5826d3c0784d2bd16c1d309b296f1b7b`, including its macro engine,
base extension, and Qt window. This is not a replacement for the plugin engine.

## Usage

- **Tools → Automatic Director**: toggle it on or off.
- **Tools → Configure Automatic Director…**: edit the original macros.
- **Tools → Test Automatic Director (9 s)**: temporary A → B → A demonstration.

It always loads disabled, even if the collection saved `active=true`.
On Android, loading forces `startupBehavior=STOP` and `autoStartEvent=NEVER`.
The desktop first-run wizard is skipped: opening settings does not start the
engine. Automatic-start controls are disabled. Enabling the toggle activates the
configured rules; an empty list does not change scenes.

The demonstration requires that no macros, streaming, recording, or other
automation be active. It uses the plugin's original thread and factories for two
timer conditions and two scene-switch actions. The Qt timer only observes the
result and ends the test. After stopping the engine, it restores Program/Preview,
removes its two macros, and deletes its temporary scenes. If the user changes to
another scene, the test ends while preserving that selection. Existing demo
scene names are never overwritten.

## Build and installation

```powershell
./scripts/build-scene-switcher.ps1
./scripts/build-libobs.ps1 -Frontend
./scripts/build-apk.ps1 -WithSceneSwitcher
adb -s '<serial ADB>' install -r android/app/build/outputs/apk/debug/app-debug.apk
```

The plugin is optional in the APK. The Android loader discovers it only when its
native library is present. Three ARM64 libraries are packaged, with LOAD segments
aligned to 16 KB. Licenses and source references are included. OCR and voice
models are excluded because their extensions are not compiled. Packaged resources
are updated based on `PackageInfo.lastUpdateTime`, without writing to the user's
`files/obs-studio` configuration.

Reproducible files:

- `android/scene-switcher/`: Android platform support, CMake files, and demonstration.
- `patches/scene-switcher/0001-android-core-base.patch`: plugin adaptation.
- `patches/obs-studio/0026-android-scene-switcher-loader.patch`: descubrimiento.
- `docs/SCENE-SWITCHER-SOURCE.txt`: review, dependencies and sources.

## Demonstration result

The device run produced:

```json
{
  "elapsed_ms": 8595,
  "macro_to_a_runs": 1,
  "macro_to_b_runs": 1,
  "pass": true,
  "reason": "complete",
  "saw_b": true,
  "saw_return_a": true,
  "stopped": true
}
```

Logs confirmed `Android startup: automation=off (manual only)` before the explicit
demonstration request. Afterward, the collection saved `active=false`,
`startup_behavior=2`, and no temporary macros. All five original scenes remained.
Private local evidence is in
`out/scene-switcher-checks/`, including copies previous of configuration, record
native and `demo-result.json`. no publicar the copias of configuration: contain
the data particulares of the proyecto.

To repeat using ADB with OBS closed, create
`files/obs-studio/plugin_config/advanced-scene-switcher/android-demo.request`
using `run-as org.obsandroid.port` and open the activity. The request is consumed
once; the result is written in the same directory as
`android-demo-result.json`. The menu lets you repeat the test without ADB.

## Scope and limitations

The base extension was built, including time, audio, media, and OBS-state rules.
This physical test verified timers and scene switching, but not every extension
condition and action. External extensions for OCR, voice, Twitch, MIDI, MQTT, USB,
OpenVR, scripting, and other integrations are excluded. Android factories omit
controls for windows/processes, idle state, cursor, external execution, tray
notifications, and desktop interaction recording. The vendor obs-websocket API
is unavailable in this build and logs warnings; it is not required for local
macros or the toggle.

The first build found resources that had not been updated and duplicate waits in
the demo JSON for compatibility with older formats. Both were fixed before the
successful test. An ANR also occurred in the first instance while interacting
with its incomplete dialogs; that notification came from the process preceding
the corrected installation. No claim is made about long-session stability,
real streaming/recording, every Qt screen, or all lifecycle paths.
