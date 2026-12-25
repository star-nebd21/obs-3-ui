# Recordings in custom folders, browser source (WebView), and real ARM64 plugin support: Phase 9 verification

November 23, 2026; Samsung SM-S931B (`RFCY71VX7YV`, Adreno 830, Android 17 / API 37, SELinux `Enforcing`) connected over ADB Wi-Fi.
- Archived APK: `artifacts/phase9/obs-android-phase9-arm64-debug.apk` (65.675.138 bytes / 62,63 MB), SHA256 `DA986D063C513B08999CF69CE1E1F43CC145F16CC5CAD874C31785F3CC89730C`.
- External ARM64 demonstration/test plugin: `artifacts/phase9/obs-colorbars-arm64.zip` (3.683 bytes), SHA256 `61A300E490AC9A05A38145E65DC85A4F9B2F1F650888857AEE76788837B208C0`.

## Implemented capabilities

### 1. Recording to any phone/SD folder and automatic Gallery indexing
- `android/app/src/main/AndroidManifest.xml`: adds permission `MANAGE_EXTERNAL_STORAGE` (with respaldo automatic without permission special toward `/storage/emulated/0/Android/media/org.obsandroid.port/Recordings`).
- `android/app/src/main/java/org/obsandroid/port/QtObsActivity.java`:
  - `getDefaultRecordingPath()`: selects `/storage/emulated/0/Movies/OBS Studio` when file access is enabled; otherwise, it uses `/storage/emulated/0/Android/media/org.obsandroid.port/Recordings` (visible in *My Files* and *MediaStore*).
  - `pickDirectory()`: opens Android's native folder picker (`Intent.ACTION_OPEN_DOCUMENT_TREE`), offers a shortcut for granting storage permission if needed, translates `content://.../tree/primary:...` URIs and SD/USB cards (`/storage/<UUID>/...`) to direct POSIX paths when write permission is available, or enables **automatic SAF export** from `Recordings/SAF-Export` when recording stops.
  - `onRecordingFinished()`: automatically exports SAF recordings when applicable and always calls `MediaScannerConnection.scanFile()` to index each `.mp4`/`.mkv` immediately in Android **Gallery**.
- `shared/qt/wrappers/qt-wrappers.cpp` (`SelectDirectory`), `frontend/utility/platform-android.cpp` (`GetDefaultVideoSavePath`), and `frontend/widgets/OBSBasic_Recording.cpp` (`RecordingStop`) are connected through symbols exported from `obs-session.cpp` (`obs_android_get_default_recording_path`, `obs_android_pick_directory`, `obs_android_on_recording_finished`).

### 2. Native browser source (`browser_source`) using Chromium / Android WebView
- `android/app/src/main/java/org/obsandroid/port/BrowserSourceManager.java` and `android/app/src/main/cpp/android-browser.cpp`:
  - Registered with the standard **`browser_source`** ID (`"Browser"`, `OBS_ICON_TYPE_BROWSER`), automatically enabling OBS's native `BrowserToolbar` context menu (**refresh without cache**), URL drag-and-drop, and compatibility with existing scenes.
  - Full properties: **URL** or **local file** (`.html`/`.htm` through the `content://` resolver), **width**, **height**, **FPS** (`1–60`), **transparent background (RGBA)**, **custom CSS** (injected in `onPageFinished` and when editing properties), **shutdown source when not visible** (`shutdown`), **refresh current page without cache** (`refreshnocache`), and **Interact with page** (`interact`).
  - A `WebView` container is attached behind the main view (index `0`, `alpha = 0.01`, ignores touches) to prevent Chromium from pausing `requestAnimationFrame` or CSS animations, with alpha un-premultiplication in `pushBrowserFrame` to `VIDEO_FORMAT_RGBA`.
  - **Interact** mode opens a native modal dialog that reuses the same live `WebView` instance (preserving session/cookies/DOM) for signing in or tapping buttons, then returns it to the compositor when closed.

### 3. ARM64 plugin system and installer (`.zip` / `.so`) in OBS Studio
- `frontend/plugin-manager/PluginModuleLoader_Android.cpp`: replaces the previous stub with real loading through `loadPluginsByInfo` from:
  - `$OBS_PLUGINS_PATH/%module%/`
  - `<filesDir>/obs-studio/plugins/%module%/` (and `bin/arm64-v8a/`)
  - `<filesDir>/obs-studio/plugins/*.so` (legacy mode)
- `android/app/src/main/java/org/obsandroid/port/PluginInstaller.java`:
  - Validates ELF64 `EM_AARCH64` (183) headers and 16 KB `PT_LOAD` alignment before installation; displays clear Spanish messages when a Windows `.dll` or PC (`x86_64`) `.so` is selected.
  - Installs `.so` files or `.zip` packages (preserving `data/`, `manifest.json`, `locale/`, and effects) with read-only `0444` permissions (compatible with Android 14–17 DCL).
  - Automatically synchronizes user-installed plugins placed in `/storage/emulated/0/Android/media/org.obsandroid.port/plugins/`.
- `frontend/plugin-manager/PluginManagerWindow.cpp`: adds an **"Install Plugin (.zip / .so)..."** button directly in **Tools → Plugin Manager**, with live loading (`obs_open_module` + `obs_init_module` + `obs_post_load_modules`) and immediate persistence to `modules.json`.

## Verified evidence

- **16 KB ELF alignment (`0x4000`)**: `llvm-readelf -l` confirmed **26/26 packaged `.so` libraries** in the archived APK are aligned to `0x4000` (`unaligned: 0`), as are **all 4 `LOAD` segments** in plugin `libobs-colorbars.so`.
- **Exported native symbols (`llvm-nm -D libobs-android-jni.so`)**: confirmed `obs_android_get_default_recording_path`, `obs_android_pick_directory`, `obs_android_on_recording_finished`, `obs_android_install_plugin`, `Java_org_obsandroid_port_NativeBridge_onDirectoryPicked`, `Java_org_obsandroid_port_NativeBridge_registerBrowserHost`, and `Java_org_obsandroid_port_NativeBridge_pushBrowserFrame`.
- **Real external plugin load on Android 17 with SELinux `Enforcing`** (`files/obs-studio/logs/2026-11-23 15-31-19.txt`):
  - `obs-colorbars-arm64.zip`, copied to `/storage/emulated/0/Android/media/org.obsandroid.port/plugins/`, was validated, extracted, and dynamically loaded through `dlopen`:
    - `[obs-colorbars] External Android ARM64 plugin loaded successfully!`
    - `Loaded Modules: libobs-colorbars.so`
  - Automatically registered by **Plugin Manager** in `files/obs-studio/plugin_manager/modules.json` (`display_name: "SMPTE Color Bars (External ARM64 Plugin)"`, `sources: ["android_demo_colorbars_plugin"]`, `version: "1.0.0"`).
- **Patch series and reproducibility**:
  - `patches/obs-studio/0001`–`0007` (`0007-android-phase9.patch`, 13.414 bytes) applied cleanly from scratch to a temporary clone of `upstream/obs-studio`.
  - `upstream/obs-studio` remains unchanged (`git status --porcelain` empty).
  - `android/source-manifest.json` was updated with **65 files** and verified by `scripts/prepare-source.ps1`.

## Reproducible build commands

```powershell
& .\scripts\prepare-source.ps1
& .\scripts\build-frontend-dependencies.ps1
& .\scripts\build-libobs.ps1 -Frontend
& .\scripts\build-apk.ps1
```
