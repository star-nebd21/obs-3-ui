# Documentation Index — OBS Android port

## 1. Core Documentation
- [Main README](../README.md) — Port overview and quick build guide.
- [Current architecture and glossary](ARQUITECTURA.md) — Frontends (`FlutterStudioActivity` by default and `QtObsActivity`), EGL/GLES 3.2 backend, JNI layer, and security.
- [Dependencies and build commands](DEPENDENCIAS.md) — Pinned toolchains, dependency table, `build-apk.ps1` flags, and complete build sequence.
- [Licenses and distribution](LICENCIAS.md) — `GPL-3.0-or-later` licensing for the combined work, full component inventory, and Release exclusions.
- [Shared Android/iOS foundation](PLATAFORMAS-MOVILES.md) — Media contract (`mobile-media-contract.h`) and cross-platform roadmap.

## 2. Feature Guides and Recent Reports
- [Zero-Copy OES, rotation, WebM alpha, and 10-minute thermal test (18/12/2026)](HANDOFF-GEMINI-2026-12-18.md) — Summary of patches `0048`–`0051`, thread profiles, and thermal results under dual output.
- [Multimedia verification, 56/56 (18/12/2026)](VERIFICACION-MULTIMEDIA-2026-12-18.md) — Rotation `0°/90°/180°/270°`, 9:16 preview before streaming, VP8/VP9 WebM alpha, RTMP/RTSP, and Flutter/Qt keyboard support.
- [OES and Flutter vertical-canvas technical handoff](HANDOFF-CODEX-2026-12-18.md) and [initial thermal plan](PLAN-GEMINI-NEON-2026-12-18.md).
- [Mobile plugins and automation](PLUGINS-MOVILES-2026-12-17.md) — Director, local captions, MIDI, shaders, audio monitoring, OMT, SRTLA, and black-screen mode.
- [Web capture and usage on Samsung](OPTIMIZACION-WEB-2026-12-16.md) — Combined process measurements and verification of motion received over RTMP.
- [Mobile profiles and performance tests](PERFILES-MOVILES-2026-12-16.md) — Preview, per-source diagnostics, one-handed controls, and isolated tests.
- [Waveform and HTML Source](PLUGINS-WAVEFORM-HTML-SOURCE.md) — Visualizador of espectro and source HTML on Firefox GeckoView.
- [Multichat](MULTICHAT.md) — Combine up to six YouTube, Twitch, and Kick channels.
- [Session-based capture](CAPTURA-POR-SESION.md) — Capture permissions and lifecycle.
- [Scene templates](PLANTILLAS-DE-ESCENAS.md) — Catalog of ready-made templates.
- [9:16 vertical studio](ESTUDIO-VERTICAL-2026-12-04.md) — Independent vertical canvas and backtrack.
- [USB UVC camera and FPS](CAMARA-USB-UVC-FPS-2026-12-15.md) — UVC USB capture devices and cameras.
- [Firefox GeckoView and idle behavior](FIREFOX-Y-REPOSO.md) / [reduced streaming load](AHORRO-EN-DIRECTO-2026-12-16.md) / [Android lifecycle settings](AJUSTES-CICLOS-ANDROID-2026-12-16.md).

## 3. Experimental Platforms
- [iOS feasibility probe (`ios/`)](../ios/README.md) — Native AVFoundation and VideoToolbox test (requires macOS/Xcode; does not integrate `libobs`).

## 4. Historical Documentation and Milestone Verifications
-- [Original Android plan](PLAN-ANDROID.md) and [upstream plugin classification](plugins.csv).
- [Mobile consolidation plan](PLAN-CONSOLIDACION-MOVIL-2026-12-04.md) and [consolidation verification](VERIFICACION-CONSOLIDACION-MOVIL-2026-12-04.md).
- Historical phase reports: `VERIFICACION-FASE1.md` through `VERIFICACION-FASE12.md`, plus `VERIFICACION-FASES2-3.md`.
- Focused technical reports: [performance](VERIFICACION-RENDIMIENTO-2026-11-25.md), [graphics and ADPF](VERIFICACION-GRAFICOS-ADPF-2026-12-01.md), [game improvements/PGO](VERIFICACION-MEJORAS-JUEGOS-2026-12-03.md), [touch cropping](VERIFICACION-RECORTE-TACTIL-2026-12-04.md), [thermal savings](VERIFICACION-AHORRO-TERMICO.md), [Move & Stinger](VERIFICACION-MOVE-STINGER.md), [automatic Director](VERIFICACION-DIRECTOR-AUTOMATICO.md), and [VDO.Ninja browser](VERIFICACION-NAVEGADOR-VDO-NINJA.md).
