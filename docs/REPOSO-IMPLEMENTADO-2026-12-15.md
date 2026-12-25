# Qt studio idle behavior on the Samsung SM-S931B

Installed local version: `0.6.0+idle-20261215-main`. APK: `out/artifacts/OBS-Android-Reposo-20261215.apk`. The Qt and JNI libraries in the isolated test build and the main installation have matching SHA-256 hashes.

## behavior

After 15 seconds without interaction in Qt and with no active outputs, the application limits the horizontal and vertical previews and web-source captures to 6 FPS. Meters update at 5 Hz. Camera2 is asked to use a 15 FPS range when available, unless face tracking or manual exposure is active. Ordinary hidden web panels are unloaded after another 15 seconds if they remain inactive; streaming panels are kept alive. PCM16 audio and stereo monitoring use NEON on ARM64.

Touch input, the keyboard, and a streaming notification restore the usual limits. The output check queries all libobs mixers. If a plugin starts outputting without sending a notification, idle detection may take up to 500 ms plus device latency. Video settings and encoders are not changed. An active screen projection, UVC capture, or expanded floating panel prevents this interface from entering idle mode.

## Device verification

- In the user's scene and Eco mode, Qt dropped from 40,3–45,6 % of one CPU core to 20,0–23,0 % in two samples across three-second intervals. The interface surface went from 47–48 to 19–20 presentations per second. OBS's overall indicator reported 4,8 % CPU and 5 % GPU in the second set of measurements. Thread and application percentages use different denominators.
- Camera2 confirmed 30 → 15 → 30 → 15 FPS. A tap at 08:15:53,725 restored the normal camera range at 08:15:53,727; the second idle period began at 08:16:08,729. These are request times, not the arrival time of the sensor's first frame.
- With USB connected, the battery measured 41,1 °C at the start of the first measurement and 40,6 °C during the second. The initial thermal state was not controlled, and battery life was not measured. The CPU change cannot be extrapolated to battery use or sustained temperature.
- A local 24-second test with two horizontal RTMP destinations, two vertical destinations, and one recording maintained a minimum of 30 FPS and a maximum render time of 4,27 ms per frame. All five files decoded without errors. Evidence: `out/performance-checks/vertical-20261215-081339`.
- The synthetic web source produced silent audio, and the semitransparent pixel remained RGB (123, 1, 119). The same results appear in the previous and current tests, in `smoke-20261215-081432` and `smoke-20261215-081239`. The color check failed in both versions. Decoding does not validate audible output. Public streaming and real microphone audio over the network were not tested.
- Verification of all 40 patches and 129 manifest entries passed. ARM64 peak, energy, and audio-monitor tests matched the scalar reference. Evidence: `out/idle`.
