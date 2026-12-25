# GoldfishContext — Round 3

Read the listed files in addition to the frozen target, persona, and standard assigned to each reviewer. Use current paths as the source of truth.

## Objective and documented contract

- `README.md`
- `docs/ARQUITECTURA.md`
- `docs/DEPENDENCIAS.md`
- `docs/PLATAFORMAS-MOVILES.md`
- `docs/audits/2026-11-30/criterios.md`
- `docs/audits/2026-11-30/remediacion.md` (snapshot entregado by separado)

## Current implementation and regression

- `android/app/src/main/cpp/obs-flutter-engine.cpp`
- `android/app/src/main/cpp/obs-flutter-studio-ops.cpp`
- `android/app/src/debug/cpp/egm-regression.cpp`
- `android/app/src/debug/java/org/obsandroid/port/EgmRegressionActivity.java`
- `scripts/test-egm-device.ps1`
- `scripts/build-apk.ps1`

## Qt/libobs and RTMP contract

- `out/src/obs-studio/frontend/widgets/OBSBasic_SceneCollections.cpp`
- `out/src/obs-studio/libobs/obs-scene.c`
- `out/src/obs-studio/libobs/obs-output.c`
- `out/src/obs-studio/libobs/callback/signal.c`
- `out/src/obs-studio/plugins/obs-outputs/rtmp-stream.c`
- `out/src/obs-studio/plugins/obs-outputs/rtmp-stream.h`
- `patches/obs-studio/0015-android-egm-ui-switch-drain.patch`

## Evidence and history

- `docs/audits/2026-11-30/ronda-2/goldfish_review_report.md`
- `docs/audits/2026-11-30/ronda-2/device-regression-fixed.json`
- `docs/audits/2026-11-30/ronda-2/group-contract.c`
- `docs/audits/2026-11-30/ronda-2/group-contract.log`
- `docs/audits/2026-11-30/session-gate-original-result.log`
- `docs/audits/2026-11-30/ronda-2/session-gate-result.log`
- `docs/audits/2026-11-30/artefacto.json`
- `docs/audits/2026-11-30/ronda-2/final-gradle-build.log`
