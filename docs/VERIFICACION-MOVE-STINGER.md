# Move Transition and Stinger — 24/11/2026

## Move Transition

- Zoom and scrolling use the selected curve. Back Out preserves its geometric overshoot; opacity, cropping, and layer order remain constrained.
- The new transitions use Zoom + Melt and 900 ms. Explicitly saved values retain priority.
- The properties explain how to share a source using **Add Existing**. The test lets you choose two scenes by UUID, set the duration, and inspect shared, outgoing, and incoming sources using the same renderer rules.
- The test uses a private clone of the transition and preserves the Program scene. The demonstration includes a shared source that changes position and size.
- Groups and nested scenes are traversed without cropping or filters, up to 16 levels. Parent matrices are composed with their children. Reconstruction preserves nonuniform scale, rotation, reflection, and shear.
- Containers with cropping or filters preserve their composition as a single source. Special mixes, scene filters, and canvases of different sizes use a transition of the full composition.
- `obs_sceneitem_get_render_crop` exposes the effective crop, including crop-to-bounds, to preserve geometry during Move.
- It uses premultiplied-alpha blending and sRGB sampling, following OBS's normal composition. The visual result on the device follows the expected curve.

## Stinger and formatos

- Stinger retains the native FFmpeg player. MOV and MP4 were already supported by the original filter; the list was expanded, and the Android selector now allows video files even when the provider does not assign them a recognized MIME type.
- Selector formats: MOV, MP4, M4V, MKV, WebM, AVI, TS, MTS, M2TS, MPG, MPEG, WMV, FLV, GIF, APNG, and OGV, in addition to all files. The extension alone does not guarantee codec compatibility.
- On Android, new instances prefer software decoding to preserve alpha. MOV with **ProRes 4444**, **QuickTime Animation/QTRLE**, or **PNG** is an option for transparency; ProRes 422 and MP4/H.264 are treated as opaque. WebM with alpha requires the additional libvpx decoder, which is absent from this build; WebM alpha is not claimed to be supported.
- The preview uses recently edited settings even when the properties differ from the values applied before clicking Accept. It includes file availability and decoded dimensions.
- It guards against negative or unusual durations and zero frame counts to prevent invalid divisions and excessive lengths. It also fixes initial propagation of track matte mode.

## Build

engine *`libobs`, frontend Qt and modulate *`obs-transitions`: compiled and linked for Android ARM64. the JNI also Compiled  and linked with the API of cropping new.

```powershell
& .\tools\cmake-3.30.8-windows-x86_64\bin\cmake.exe --build out/libobs-arm64 --target libobs obs-studio obs-transitions --parallel 6
& .\scripts\build-apk.ps1
```

Logs: `out/move-stinger-checks/native-build.log`, `native-build-final.log`, `jni-build.log` and `out/android/logs/assemble-debug.log`.

APK resultante: `artifacts/move-stinger/obs-android-move-stinger-arm64-debug.apk` (114.524.583 bytes).

- SHA256: `EAE97B7A650AA3E324E005D47B8810392B900BC46C7F394BC55FE95DE429828D`.
- signature of Debugging verified by *`apksigner`, diagram v2.
- ZIP Whole; implementation Moves, interface of test, API of cropping and helps Stinger present.
- the 29 libraries native are ARM64 with segmentos of carga alineados to 16 KB as minimum.
- evidence: `out/move-stinger-checks/apk-verification.json`.

## Local tests

```powershell
& .\scripts\test-move-motion.ps1
python .\scripts\create-transition-test-media.py
```

- `MOVE_MOTION_PASS`: production-code tests for the five curves, their extremes and overshoot, applying curves to Zoom/Glide, opacity limits, and matrix reconstruction with reflection and shear.
- ARM64 FFmpeg module inventory: H.264, HEVC, ProRes, QTRLE, VP8, VP9, PNG, FFV1, and GIF decoders are present. Evidence: `out/move-stinger-checks/packaged-decoder-inventory.log`.
- Six two-second files were generated in `out/move-stinger-checks/media/`: MOV Animation, MOV ProRes 4444, MP4 H.264, WebM VP9, MKV FFV1, and AVI PNG.
- The files were decoded on the **PC**. The four files with alpha retained values of 0 and 255 in their transparent and opaque halves; both opaque files had alpha 255 throughout. Evidence: `media/fixtures.json`.
- Generating and decoding test files on the PC, and inventorying the decoders, does not verify playback or composition on Android.

## Pending installation and visual checks

`adb devices -l` and `adb mdns services` did not detect a phone. This APK was not installed or opened on a device, and capture, recording, and streaming with these transitions were not verified.

when Connect  the telephone:

1. Install the APK without clearing app data. Open Move and try the 900 ms demonstration with Soft, Linear, and Rebound.
2. Choose two real scenes with a shared source at different positions and sizes. Check that the matching-source list is correct and that Program retains its scene during the test.
3. Repeat with a transformed/scaled group, a nested scene, reflection, manual cropping, and crop-to-bounds. Compare the transition's extremes with each original scene.
4. Test semitransparency, layer order, and filters. Check that special compositions use a conservative fade.
5. Create a Stinger, select each of the six files in turn, and preview the transition. With the four files containing alpha, the scene should be visible beneath the left half. With opaque MP4/WebM, the complete video should be visible.
6. Try transition points specified by time and by frame count; repeat several times, cancel the properties, and reopen them. Select an invalid file to check the diagnostic and confirm that the scene change completes.

## sources and playback of changes

- Android implementation: `android/app/src/main/cpp/android-move-transition.cpp` and `move-motion.h`.
- Adapted OBS tree changes: `patches/obs-studio/0024-android-move-stinger.patch`, generated against the local copy that predated this task and verified with `git apply --check --reverse`.
- Affected inputs were updated in `android/source-manifest.json`.
- Earlier user changes were preserved; the previous copies of the affected files are in `out/move-stinger-checks/baseline/`. `upstream/obs-studio` remained clean.
