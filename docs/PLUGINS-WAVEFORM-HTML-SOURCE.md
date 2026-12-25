# Waveform and HTML Source on Android

Both plugins appear in the native source catalog used by Qt, Compose, and Flutter.
Add them from **Add Source** and configure them in **Properties**.

| Original plugin | Pinned revision | Adaptation |
| --- | --- | --- |
| [Waveform 1.9.1](https://github.com/phandasm/waveform) | `0af3367d5def951405264bcb71d14f2845c5e292` | Static float FFTW included in the original project, without AVX/x86 instructions; retains the analyzer, audio capture, modes, and original shaders. |
| [HTML Source 0.1.0](https://github.com/exeldro/obs-html-source) | `0e8101175e9bfab262b21061b1aab3a686304fa4` | Retains plugin inputs, properties, and update behavior; replaces QTextDocument with a private source in the Firefox GeckoView compositor so it works across all three interfaces. |

Waveform lets users choose an audio source or **Output Bus** (output mix). It
requires actual audio on that path to animate the graph. HTML Source supports
transparency, fonts, local documents, and HTTP/HTTPS URLs with relative assets.
Document scripts are blocked to preserve its use as an HTML document source; use
Browser for interactive pages. Size is capped at 3840 × 2160, with a minimum of
64 × 64, matching the shared Firefox GeckoView compositor. Automatic sizing
measures the document after it loads.

Revisions are recorded in `dependencies-lock.json`; Android patches are retained
under `patches/waveform`, `patches/html-source`, and OBS patch `0038`.
`scripts/prepare-visual-source-plugins.ps1` downloads and verifies these
revisions without overwriting local changes. `build-libobs.ps1 -Frontend`
prepares and builds both modules. `build-apk.ps1` includes their libraries,
assets, licenses, and the FFTW license. Waveform is distributed under
GPL-3.0-or-later; HTML Source and FFTW retain their respective licenses in the
APK.

`VisualSourcePluginTestActivity`, enabled only in the regression package, uses
isolated storage and a separate process, without camera or microphone access. It
verifies the Compose/Flutter catalog without Qt, inspects transparent HTML pixels
and automatic dimensions, changes files and a local HTTP URL, checks fonts, and
feeds 1 kHz PCM audio to Waveform. The runner is
`scripts/test-visual-source-plugins-device.ps1 -Serial <serial>` and requires an
APK built with `build-apk.ps1 -RegressionApp`, copied to
`out/visual-source-plugins/visual-plugins-test.apk`.

Evidence from this run is in `out/visual-source-plugins/`.

Validation on December 11, 2026, on Samsung SM-S931B: `pass: true` in
`device-report.json`; transparency, automatic sizing, fonts, and file/URL updates
were verified by inspecting pixels. Waveform changed from 0 active pixels in the
upper region while muted to 216 with 1 kHz PCM. The mobile catalog included both
plugins without loading Qt libraries. Qt startup also verified loading
`libwaveform.so` (1.9.1 ARM64) and `libhtml-source.so` (0.1.0). The final APK
installed through ADB with `Success`, opened Qt correctly, and contains the same
libraries verified in the test APK; `package-check.json` records the comparison.
Replay of all 38 OBS patches and verification of the manifest's 129 inputs also
passed.
