# Mobile plugins and automation

The ARM64 build with `-WithMobilePlugins` includes the optional OMT and Advanced Scene Switcher modules, plus Whisper's multilingual model. In Flutter, open the puzzle icon in the toolbar. The **Plugins and automation** panel applies to the local Studio session. The Director is stopped when the application is reopened. Filters added to a source are saved with that source.

## Controls

| Function | Where and how to use it | Limits |
| --- | --- | --- |
| Automatic Director | In Qt, **Tools → Automatic Director** opens the Advanced Scene Switcher module. In Flutter, the mobile Director alternates A and B at an interval from 3 to 3600 seconds. | The original macro editor belongs to the Qt frontend. The mobile Director changes the live Program, even in Studio mode. |
| Voice Director | Select two active microphones and the scene for each participant. | Uses mixer levels four times per second. It requires three consecutive readings with a minimum 5 dB difference and waits 2.5 seconds between changes. Noise and music can trigger it. |
| MIDI | Connect the controller before opening the panel. Select a port and two different MIDI numbers for A and B. | Supports Note On, Program Change, and Control Change from 64. It is an Android-native controller for two scenes, not a complete desktop action mapping. |
| Captions | Create a dedicated text source and leave it visible. In the microphone filters, add **LocalVocal · Local captions** and select the destination and language. | Adapts the transcription filter. It uses OBS text, with no translation, file export, or speaker identification. It overwrites the selected destination's text. |
| Shader | In video filters, select **GPU Shader Filter → Custom Shader** and test `float4(1.0 - src.rgb, src.a)`. | Accepts a color expression using OBS effect syntax with `src`, `uv`, `elapsed_time`, and `param_scale`. It does not import arbitrary files from the desktop plugin. If the build fails, the previous effect remains for that session. |
| Audio monitor | Add **Audio Monitor** as a source filter and choose the output and volume. | AAudio uses the selected device. Android may limit simultaneous paths. Recheck the selection after reconnecting headphones, because the device ID can change. |
| OMT | Add an OMT source with the sender address. To send, use **Tools → OMT Output Settings** in Qt. | Requires compatible equipment on the LAN. |
| SRTLA | Under **Production Tools → Outputs**, choose **SRTLA** and enter the host and port of the SRTLA v2 receiver. The receiver must forward to an SRT server. | Experimental. Requests Wi-Fi and mobile data while the output is enabled and may incur data charges. A single available path is a single connection. An ordinary SRT server does not understand SRTLA headers. |
| Fast reconnection | Enable the network availability notice in the Plugins panel. | Shortens recovery waits for SRT and RIST senders. RTMP retains libobs reconnection. It never starts transmissions that were stopped manually. |
| Black screen | Block the Studio and press **Black Screen**. Touch once to restore the controls; then use the normal unlock method. | Dims the window, suspends the local preview, and hides the clock. The screen remains on. Avoid it while sharing the phone's full screen. |
| Thermal notices | Enable them from the Plugins panel. | Android shows notices when the risk level rises. The bitrate policy remains optional. |

## Usage and quality

The voice filter loads the model only after receiving a sufficiently strong signal. It uses two inference threads, three-second windows, and a queue for one pending window. If the phone slows down, it preserves the newest window. The mixer does not wait for inference. The model is released after 20 seconds without work. Transcription errors, partial text, and delay are possible. To remove the inference cost, disable or remove the filter destination.

The application compiles the shader whenever the expression changes. Each frame's cost depends on the expression. The monitor releases the AAudio stream when it stops receiving audio. SRTLA transport uses one encoder for both links and reuses UDP buffers. Enabling both radios can increase usage and temperature. These changes do not guarantee a specific temperature.

## Build and tests

Prepare the dependencies from [OMT](../README.md) and [Advanced Scene Switcher](VERIFICACION-DIRECTOR-AUTOMATICO.md). The voice script requires Git, curl, CMake, Ninja, and the project's NDK. Download the model only on the build PC and verify its SHA-256.

```powershell
./scripts/build-apk.ps1 -WithMobilePlugins -RegressionApp
./scripts/test-mobile-plugins.ps1
python scripts/check-mobile-plugins.py --serial SERIAL
```

The Android test requires the regression APK to be installed and FFmpeg on the PC. It uses a voice sample from whisper.cpp. It runs with the engine idle and writes the result to `out/mobile-plugins/device-report.json`. Desktop tests use two local UDP paths and synthetic MIDI messages.

## Verification: December 17, 2026

Two ARM64 debug APKs were generated and signed; version `0.7.0+7044acb2022f` was verified. Only `org.obsandroid.port.egmtest` was installed. The main application retained version `0.7.0+64795218c226`.

On the Samsung SM-S931B, OMT input and output and the audio/caption filters were registered. A shader expression compiled on the GPU. LocalVocal converted a three-second English voice sample into OBS text. This test occurred before the transmission test. Voice recognition remained inactive during transmission measurement.

The 15 Flutter tests, Dart analysis, and MIDI message, level-decision, and SRTLA tests passed. These tests used two local sockets and path removal. Not verified: a physical MIDI controller, different headphone outputs, conversation between two people, advanced Qt macros in this version, an external OMT receiver, SRTLA over two physical networks, reconnection after operator changes, and real-use visibility of notices and the black screen.

### Hide and recover the web source

Both builds in this table include the plugins. The final setting shortens monitor waits after the audio source stops receiving audio. The synthetic scene changes the page size, hides it, and shows it again. It was recorded in MP4 and sent to two RTMP destinations through a local USB connection.

| 45-second indicator | Before the AAudio setting | Final |
| --- | ---: | ---: |
| Build | a9040a67e5f6 | 7044acb2022f |
| Main-process CPU, 100% per core | 39.97% | 39.64% |
| Phone GPU | 20.57% | 13.01% |
| GPU readings | 10 | 8 |
| Main-process mean PSS | 445.3 MB | 450.5 MB |
| Battery | 40.6 → 40.8 °C | 40.4 → 40.6 °C |
| Monitor mute during pauses | 2.12 s | 0.21 s |
| Minimum OBS FPS | 30 | 30 |
| Dropped frames at RTMP destinations | 0 | 0 |

Mute was calculated from the difference in AAudio `starved_frames` between samples 21 and 35, divided by 48,000. This estimates mute generated by the local monitor during source pauses. Both tests verified transparency and resume behavior, and the three files decoded without errors. Received duration can be shorter than the meter window due to destination startup. Global GPU usage depends on other applications and the sampling moment. These tests do not measure power in watts or demonstrate sustained thermal improvement.

## Technical sources

- [LocalVocal](https://github.com/royshil/obs-localvocal/tree/4905261e1d10f689c7d7cf26a46dab980ef7579d). The filter ID, destination/language properties, and caption write path for an OBS text source were adapted.
- [whisper.cpp 1.7.6](https://github.com/ggml-org/whisper.cpp/tree/a8d002cfd879315632a579e73f0148d06959de36) and [Whisper Tiny multilingual Q5_1](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-tiny-q5_1.bin). Their licenses are included in the voice package.
- [BELABOX SRTLA protocol](https://github.com/BELABOX/srtla/tree/37862da3d0c13b46956efd3f88877053293d97d6). The Android implementation records, maintains, and distributes packets across two paths. It does not include receiver software.
