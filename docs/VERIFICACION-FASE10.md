# VLC video source (`vlc_source`) and NDI™ source (`ndi_source`): Phase 10 verification

November 23, 2026; Samsung SM-S931B (`RFCY71VX7YV`, Adreno 830, Android 17 / API 37, SELinux `Enforcing`) connected over ADB Wi-Fi.
- APK archivado: `artifacts/phase10/obs-android-phase10-arm64-debug.apk` (88.549.181 bytes / 84,45 MB), SHA256 `594F0677CEB337081EC4E4341E4B779FF8243DF81F3AEE7EF39B579D2BAE8773`.

## 1. VLC video source (`vlc_source`) — official `plugins/vlc-video` plugin + LibVLC 3.7.8

- **Real VideoLAN LibVLC runtime:** `org.videolan.android:libvlc-all:3.7.8` (Maven Central, ARM64 `libvlc.so`, 45,88 MB), with **all 3 `LOAD` segments aligned to 16 KB (`0x4000`)** and **all 46 ABI symbols** required by `plugins/vlc-video`.
- **Official VLC 3.0.x headers (LGPL):** installed in `out/deps/arm64-v8a/include/vlc/`.
- **Reproducible patch (`patches/obs-studio/0008-android-vlc-video.patch`, 2.477 bytes):**
  - `CMakeLists.txt`: enables `plugins/vlc-video` as an official Android module (`libvlc-video.so`) when `OBS_ANDROID_EDITOR=ON`.
  - `plugins/vlc-video/vlc-video-plugin.c`: loads `libvlc.so` on Android (with fallback to `obs_android_libraries_path()`).
  - `plugins/vlc-video/vlc-video-source.c`: resolves Android `content://` URIs through `obs_android_resolve_content_uri` in `create_media_from_file()`.
- `scripts/build-libobs.ps1` and `scripts/build-apk.ps1`: build `vlc-video` and package `libvlc-video.so`, its `data/locale/*` language files, and `libvlc.so` into the APK (extraction marker updated to `.obs-qt-assets-v3`).
- Includes the OBS Studio native media-control bar (`MediaControls`) and playlists for files/folders/URLs, looping, shuffle, audio tracks, and captions.

## 2. NDI™ source (`ndi_source`) — mDNS discovery + NDI v5/v6 ABI receiver + `libndi.so` installer

- **Native mDNS discovery (`android/app/src/main/java/org/obsandroid/port/NdiDiscoveryManager.java`):**
  - Adds `ACCESS_WIFI_STATE` and `CHANGE_WIFI_MULTICAST_STATE` permissions to `AndroidManifest.xml`.
  - Acquires `WifiManager.MulticastLock` (`obs-ndi-mdns`) and discovers `_ndi._tcp.` senders through `android.net.nsd.NsdManager`, resolving their names, IP addresses, and ports.
- **Native NDI receiver (`android/app/src/main/cpp/android-ndi.h` and `android-ndi.cpp`):**
  - Registered in OBS with ID **`ndi_source`** (`"NDI™ Source"`, `OBS_SOURCE_ASYNC_VIDEO | OBS_SOURCE_AUDIO | OBS_SOURCE_DO_NOT_DUPLICATE`).
  - Dynamically loads the plain C `NDIlib_*` symbols (`NDIlib_initialize`, `NDIlib_find_create_v2`, `NDIlib_recv_create_v3`, `NDIlib_recv_capture_v2`, etc.) from `libndi.so` (compatible with NDI v5/v6).
  - Supports video receive formats `UYVY`, `UYVA`, `BGRA`, `BGRX`, `RGBA`, `RGBX`, `NV12`, `I420`/`YV12`, and planar `AUDIO_FORMAT_FLOAT_PLANAR` audio (1 to 8 channels); bandwidth modes (*High Quality*, *Low Quality / Proxy*, *Audio Only*); and synchronization modes (*Internal* / *Network*).
- **Integrated ARM64 `libndi.so` installer:**
  - Because `libndi.so` is a proprietary library subject to Vizrt's **NDI SDK for Android** EULA, it is not redistributed in the APK.
  - In **NDI™ Source** properties, **"Install libndi.so Library (ARM64)..."** (or copy the file to `/storage/emulated/0/Android/media/org.obsandroid.port/ndi/libndi.so`) validates that the binary is ELF64 `arm64-v8a` (including when extracted from `.zip`/`.aar`/`.apk`), installs it with `0444` permissions, and reloads the NDI runtime at runtime (`NativeBridge.reloadNdiRuntime`) without rebuilding or restarting OBS.

## Verified evidence

- **16 KB ELF alignment (`0x4000`)**: `llvm-readelf -l` confirmed that **28/28 packaged `.so` libraries** are aligned to `0x4000` (`unaligned: 0`), including `libvlc.so` and `libvlc-video.so`.
- **Launch on Samsung SM-S931B (`files/obs-studio/logs/2026-11-23 15-51-00.txt`):**
  - `[vlc-video]: VLC 3.0.25 Vetinari found, VLC video source enabled`
  - `Loaded Modules:` includes `libvlc-video.so`, `libobs-colorbars.so`, `libobs-android-jni.so`, `libobs-ffmpeg.so`, `libobs-filters.so`, `libobs-outputs.so`, `libobs-transitions.so` and `libimage-source.so`.
- Logcat confirmed `ObsNdiDiscovery: mDNS NDI discovery started: _ndi._tcp.`.
- Physical-device screenshot: `out/phase10/p10_add_source.png`.
- **Patch series and reproducibility:**
  - `patches/obs-studio/0001`–`0008` applied cleanly from scratch to a temporary clone of `upstream/obs-studio`.
  - `upstream/obs-studio` remains unchanged (`git status --porcelain` empty).
  - `android/source-manifest.json` was updated with **67 files** and verified by `scripts/prepare-source.ps1`.

## Reproducible build commands

```powershell
& .\scripts\prepare-source.ps1
& .\scripts\build-frontend-dependencies.ps1
& .\scripts\build-libobs.ps1 -Frontend
& .\scripts\build-apk.ps1
```
