# Android multimedia integration, official icon, Camera2/USB audio controls, and UVC capture devices: Phase 8 verification

November 23, 2026; Samsung SM-S931B (`RFCY71VX7YV`, Adreno 830, Android 15) connected over ADB Wi-Fi (`adb-RFCY71VX7YV-5eAo2b._adb-tls-connect._tcp`). APK `artifacts/phase8/obs-android-phase8-arm64-debug.apk` (54.563.495 bytes / 52,04 MB), SHA256 `B66649DCD60CBFE6698FE247C25B528CF141E0292444E02FF515703F44E4FAC4`.

Four mobile-production capabilities from Phase 8 were completed and integrated into the native **OBS Studio C++/Qt 6.9.3** Android ARM64 port (`arm64-v8a`, 100 % aligned to 16 KB pages):

1. **Native resolution of Android `content://` URIs** to open local photos and videos in **Image** (`image_source`), **Image Slideshow** (`slideshow`), **Media** (`ffmpeg_source`), and the **Missing Files** dialog.
2. **Official adaptive OBS Studio icon** and dark launch screen (`Theme.ObsStudio`).
3. **Advanced camera controls (`Camera2`)** (full enumeration of rear/front/external lenses with focal length, **live `0.6x–10.0x` zoom**, and **EV `-6..+6` exposure**) and **explicit USB audio-interface selection** (`AudioRecord.setPreferredDevice` + stereo `UNPROCESSED` capture).
4. **Native USB UVC driver** (`USB Camera / Capture Device (UVC)`, ID `android_usb_camera`) using `UsbManager` + `usbdevfs` for USB webcams and HDMI-to-USB capture devices in MJPEG and YUY2.

## Main technical changes

### 1. `content://` URI resolution (`patches/obs-studio/0006-android-content-uri.patch`, 7.015 bytes)

- `android/app/src/main/java/org/obsandroid/port/QtObsActivity.java`: `resolveContentUri(String uriStr)` queries `OpenableColumns.DISPLAY_NAME`/`SIZE`, infers an extension from `MimeTypeMap` when needed, copies the SAF stream to `<filesDir>/obs-media-cache/<sha1_12>_<name>`, and reuses the cache when the size matches.
- `android/app/src/main/cpp/obs-session.cpp`: exports the C symbol `obs_android_resolve_content_uri(const char *uri, char *out_buf, size_t out_cap)` (`00000000002f99a4 T obs_android_resolve_content_uri`).
- `shared/qt/wrappers/qt-wrappers.cpp`: `ResolveAndroidContentUri()` wraps `OpenFile()` and `OpenFiles()` by calling `obs_android_resolve_content_uri` through `dlopen("libobs-android-jni.so", RTLD_NOW | RTLD_NOLOAD)`, with a `QFile`/`QAndroidContentFileEngine` fallback.
- `frontend/utility/MissingFilesPathItemDelegate.cpp`: migrated from `QFileDialog::getOpenFileName` to `OpenFile(...)`.
- `libobs/graphics/image-file.c` and `shared/media-playback/media-playback/media.c`: automatically fall back during loading before opening images or calling `avformat_open_input` if a saved scene contains a `content://` URI.

### 2. Official OBS Studio icon and launch screen

- Resources generated from `frontend/cmake/linux/icons/obs-logo-512.png`:
  - `android/app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png`
  - `android/app/src/main/res/drawable-xxxhdpi/ic_launcher_foreground.png`
  - `android/app/src/main/res/drawable-nodpi/obs_splash_logo.png`
  - `android/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`
  - `android/app/src/main/res/drawable/obs_splash.xml` and `res/values/styles.xml` (`Theme.ObsStudio`, fondo `#1D1F27`).
- `android/app/src/main/AndroidManifest.xml`: `android:icon`, `android:roundIcon`, `android:theme="@style/Theme.ObsStudio"`, and `<uses-feature android:name="android.hardware.usb.host" android:required="false" />`.
- `CaptureService.java`: foreground notification updated with `R.mipmap.ic_launcher` and an intent to `QtObsActivity`.

### 3. Camera2 controls (lenses, zoom, and exposure) and USB audio interfaces

- `android/app/src/main/java/org/obsandroid/port/CameraController.java`: `listCameras(Context)` enumerates every `CameraManager` ID, reporting facing (rear, front, external) and focal length; applies `CaptureRequest.CONTROL_ZOOM_RATIO` (API 30+, with `SCALER_CROP_REGION` fallback) and `CONTROL_AE_EXPOSURE_COMPENSATION` at runtime without restarting the camera session.
- `android/app/src/main/java/org/obsandroid/port/AudioCaptureController.java`: `listAudioInputs(Context)` prioritizes USB devices (`TYPE_USB_DEVICE`, `TYPE_USB_HEADSET`, `TYPE_USB_ACCESSORY`) alongside built-in, wired, and Bluetooth microphones; routes through `AudioRecord.setPreferredDevice()` and selects stereo `AudioSource.UNPROCESSED` capture (with automatic fallbacks) for USB interfaces.
- `android/app/src/main/cpp/android-sources.cpp` and `CaptureService.java`: expose the dynamic device selector (through `QtObsActivity.enumerateDevices(kind)`), live `Zoom` (`0.6–10.0`) and `Exposure (EV)` (`-6..+6`) sliders, and the `CAMERA_CONFIG`, `MIC_CONFIG`, and `UVC_CONFIG` actions.
- `android/app/src/main/cpp/android-encoders.cpp`: automatically restarts `AMediaCodec` if output resolution changes while reusing an encoder.

### 4. Native USB UVC driver (`USB Camera / Capture Device (UVC)`)

- `android/app/src/main/java/org/obsandroid/port/UsbUvcController.java`: detects `USB_CLASS_VIDEO` (`0x0E`) devices through `UsbManager`, requests USB permission (`RECEIVER_NOT_EXPORTED`), listens for `USB_DEVICE_DETACHED`, and passes the file descriptor (`fd`) and raw USB descriptors to JNI.
- `android/app/src/main/cpp/android-uvc.h` and `android-uvc.cpp`: parses UVC descriptors (VideoStreaming interface, MJPEG/YUY2 formats, isochronous and bulk endpoints), negotiates `VS_PROBE_CONTROL`/`VS_COMMIT_CONTROL`, processes URBs asynchronously using `USBDEVFS_SUBMITURB`/`USBDEVFS_REAPURB`, delivers YUY2 directly (`VIDEO_FORMAT_YUY2`), and decodes MJPEG with `libavcodec` + `libswscale` to `VIDEO_FORMAT_I420`.
- `android/app/src/main/cpp/CMakeLists.txt`: links `android-uvc.cpp` with `libavcodec.a`, `libswresample.a`, `libswscale.a`, `libavutil.a`, and `z`, while retaining `-Wl,--exclude-libs,ALL -Wl,--no-undefined -Wl,-z,max-page-size=16384`.

## Verified evidence

- **16 KB ELF alignment (`0x4000`)**: `llvm-readelf -l` confirmed that **26/26 packaged `.so` libraries** in the archived APK are aligned to `0x4000` (`unaligned: 0`).
- **Exported native symbols (`llvm-nm -D libobs-android-jni.so`)**: confirmed `obs_android_resolve_content_uri`, `_Z24android_uvc_deliver_i420PKhS0_S0_jjjjjm`, `_Z24android_uvc_deliver_yuy2PKhjjm`, and `_Z20android_uvc_stop_allv`.
- **APK metadata (`aapt2 dump badging`)**: confirmed `application-label:'OBS Studio'`, `application-icon-*:'res/mipmap-anydpi-v26/ic_launcher.xml'`, and `uses-feature-not-required: name='android.hardware.usb.host'`.
- **Patch series and reproducibility**:
  - `patches/obs-studio/0001`–`0006` applied cleanly from scratch to a temporary clone of `upstream/obs-studio`.
  - `upstream/obs-studio` remains completely unchanged (`git status --porcelain` empty).
  - `android/source-manifest.json` was updated with **63 files** and verified by `scripts/prepare-source.ps1` (`Verified already prepared Android source`).
- **Physical verification on Samsung SM-S931B (session `files/obs-studio/logs/2026-11-23 15-11-32.txt` and `out/phase8/p8_2_add_source_uvc.png`)**:
  - Launched Studio Mode with two simultaneous sources (`Camera (Android)` PIP + `Screen (Android)`) at `30.00 / 30.00 FPS` with only **`CPU: 6.0%`**.
  - Resolved a real `content://` URI in **Image** (`image_source`): cached file `files/obs-media-cache/71d82a2f3213_Screenshot_20261123_135154.jpg` (449.761 bytes).
  - Resolved a real `content://` URI in **Media** (`ffmpeg_source`): cached local MP4 `files/obs-media-cache/00a188f7ac92_Iglesia_discipulos_de_cristo_-_luque_20261119_144500_0000.mp4` (30.421.327 bytes), played in a loop and switched live in Studio Mode without errors.
  - A live switch from rear (`Camera 0`) to front (`Camera 1`) camera was recorded by `CameraManagerGlobal`.
  - **Live 720p@30fps 6 Mbps RTMPS** streaming to Facebook Live (`rtmps://live-api-s.facebook.com:443/rtmp/`, `default-avc hardware=1 1280x720 stride=1280 slice_height=720`, `default-aac 160000`) remained active in the background while another app was foregrounded.

## Physical USB hardware test scope

- **USB UVC cameras/capture devices** (`android_usb_camera`, `UsbUvcController.java`, `android-uvc.cpp`) and **USB audio interfaces** (`AudioCaptureController.java`) are built, linked (with `libavcodec` + `libswscale` + `libswresample`), registered in OBS Studio, and verified at the manifest/permission/symbol level in the installed APK.
- No external USB peripherals were connected during validation (the phone used ADB over Wi-Fi), so live capture from an HDMI-to-USB device or physical USB audio interface remains to be tested by connecting it to the phone through OTG/USB-C.

## Reproducible build commands

```powershell
& .\scripts\prepare-source.ps1
& .\scripts\build-frontend-dependencies.ps1
& .\scripts\build-libobs.ps1 -Frontend
& .\scripts\build-apk.ps1
```
