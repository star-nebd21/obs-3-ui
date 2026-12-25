# Phase 1 verification — November 23, 2026

Observed result: **Phase 1 audit PASS**, on Windows with Android ARM64 as the target. Official commit `0c790bd0151fb9f574867e025ecf57e6eedc58e2`, with four submodules pinned. The OBS source and submodules remain unchanged.

## Checks performed

- The official repository was cloned with submodules; commits, remote, and clean checkout were verified.
- Portable CMake 3.30.8 was verified against its official SHA256. Ninja 1.10.2 and NDK r29/Clang 21 were run.
- Fourteen critical source locations were identified by file and line, including CMake, FFmpeg 8.0, SIMDe, Qt, X11, UUID, GLSL, and the FFmpeg helper.
- All 44 plugin directories containing `CMakeLists.txt` appear exactly once in `plugins.csv`.
- The **toolchain preflight** was configured, built, and linked for C17 and C++17, `arm64-v8a`, API 29. JNI, EGL, GLES, NDK media, camera, AAudio, and Pthreads headers were available to the build; this does not test their operation on a phone.
- ELF details for `out/phase1/ndk-toolchain/libandroid-toolchain-probe.so`: ELF64/AArch64, LOAD segments aligned to `0x4000`, and NDK plus `libc++_shared.so` dependencies. This is not libobs.
- Compatibility errors were reproduced and retained with nonzero exit codes, as detailed below.

## Reproduced errors

With SDK CMake 3.22.1 and the original OBS CMake configuration:

```text
CMake Error at CMakeLists.txt:1 (cmake_minimum_required):
  CMake 3.28 or higher is required.  You are running version
  3.22.1-g37088a8-dirty
```

With CMake 3.30.8 and the Android toolchain, the compiler identifies itself as Clang 21 and passes its checks. OBS then fails during platform selection:

```text
CMake Error at cmake/windows/compilerconfig.cmake:52 (message):
  OBS requires Windows SDK version 10.0.20348.0 or more recent.
```

Two small checks reproduce targeted incompatibilities found in the source. **These test headers/APIs; they do not build libobs source files in full**:

```text
fatal error: 'uuid/uuid.h' file not found
error: call to undeclared function 'glGetTexImage'; ISO C99 and later do not support implicit function declarations
```

Full logs and their exact arguments are in `out/phase1/logs/`. The script requires these expected failures and fails if the symptoms change, forcing the diagnosis to be reviewed rather than claiming that OBS works.

## Scope and limitations

`out/phase1/report.json` contains 26 passing checks and `libobsBuild: NOT_STARTED_PHASE_2`. The evidence report is `out/phase1/source-evidence.json`.

libobs, its media dependencies, and the Android backend have not been built. There is no OBS JNI harness, touch interface, APK, installation, device execution, GPU test, hardware MediaCodec test, capture, synchronization, RTMP/RTMPS/SRT streaming, recording, or thermal measurement. Those results require later phases.

Fetch, bootstrap, and audit scripts were added, but no libobs build script that falsely claims to work. The command and changes needed for Phase 2 are listed as pending in `PLAN-ANDROID.md`.

## Reproduce

```powershell
& .\scripts\fetch-source.ps1 -VerifyOnly
& .\scripts\bootstrap-tools.ps1
& .\scripts\audit-phase1.ps1 -SdkRoot $env:ANDROID_SDK_ROOT
Get-Content .\out\phase1\report.json
```

The commands may need network access to download source and tools. In this environment, the initial clone was blocked by network restrictions and succeeded after approval. `git submodule status` also had to run in a shell outside the sandbox; the audit verifies each submodule directly with Git and works under the current restrictions.
