# Firefox and idle behavior in OBS for Android

Flutter and Qt panels, Browser, HTML Source, web and floating chat, and the avatar viewer use GeckoView. Each page has its own session, while pages share a Firefox engine process. Android may show separate content, GPU, media, utility, and crash-reporting processes. The number of content processes is not the number of panels.

## Shared panels

Flutter and Qt store panels in `BasicWindow/ExtraBrowserDocks` in `user.ini`. The first time Qt opens after a panel was added in Flutter, it places the panel on the right or in a tab beside another web panel. The `qtPlaced` field indicates that Qt has added it to the layout. If you later close it, you can reopen it from **Panels**. Older panels created by Flutter with identifiers ending in `dock` are incorporated during the update.

When typing in a Flutter panel, the browser temporarily moves above the keyboard and returns to its previous position when the keyboard closes. For more room, use the panel's full-screen button.

## What stays loaded

- Panels load their page the first time they become visible. Automatic playback is blocked in control panels so the phone does not decode a second copy of the stream. Tap the playback button to view video. When a panel is hidden, the studio disables its session and asks Firefox to suspend media content. This policy applies only to panels, independently of Program sources.
- YouTube, Facebook, TikTok, and Streamlabs panels keep their pages loaded after first use, even while hidden. Android may still reclaim processes under memory pressure.
- Other panels are created when shown. After two minutes hidden, the page is released if no outputs are active. Reopening reloads the configured URL and may lose unsent changes.
- A browser source delays its first load if created hidden with the pause option enabled. Hiding an already-loaded source stops capture and honors the pause option.
- Native chat closes hidden connections after 30 seconds, unless the user interacts or floating chat is active. Reconnecting may lose messages from that interval. Hidden graphics release their buffers.
- After the studio has had no visible activity for 30 seconds, it checks for streaming, recording or other video output, screen capture, UVC, and expanded floating controls. If everything is inactive, the service suspends the camera and microphone, releases the CPU wake lock, and pauses chat and graphics. It retains the configuration and notification so capture can resume. Outputs that do not send a start notification are detected by periodic checks, which can take up to three seconds.
- Auxiliary threads start on demand. Capture threads are removed when the last source using them is deleted. The interface-switch process ends when no switching activities remain.

## Compatibility

The extension integrated in `android/app/src/main/assets/obs-gecko` uses messages associated with each source session. Panels do not receive the OBS API. The Firefox profile is retained. Credentials and cookies are not copied from Android WebView, so some sources may require a new sign-in.

HTML Source reconstructs alpha by comparing the document rendered over black and white backgrounds. For transparent browser sources, Firefox draws two copies of the pixels using an SVG filter. The document, its scripts, and its audio run only once. Internal capture requires twice the height. Pages that depend on the window height or apply their own filters to the body may change appearance. During direct interaction, the background temporarily switches to the reserved color `#0102fd` to preserve the touch area. In that mode, semitransparent edges may look different.

To send a source's audio to the mixer, enable **Capture audio from this page (Web audio)**. The engine allows automatic playback, and the source session permits audible audio when capture is enabled. The bridge uses the actual sample rate of the audio context. Origin restrictions and each site's script policies remain in effect.

## Local test on December 15, 2026

The isolated build `0.6.0+web-20261215-c` was verified on the Samsung SM-S931B. The 18-second test maintained 30 FPS and produced one MP4 recording and two local RTMP receives. Android decoded all three files without errors. At four seconds, a second FFmpeg decode reported RGB (254, 0, 0), (187, 0, 186), and (0, 0, 254) in the three files. A 440 Hz reference tone measured between 439 and 440 Hz using zero crossings over one second. Evidence: `out/performance-checks/smoke-20261215-083038/decoded-check.json`. The test used local synthetic content and did not stream to external providers.

## Tests

Multichat and visual-source tests use the isolated package `org.obsandroid.port.egmtest` and local servers. Reports are written to `out/multichat/multichat-test.json` and `out/visual-source-plugins/device-report.json`. They do not verify video delivery to public networks, provider sign-in state, or sustained battery use.

## Verification on December 14, 2026

The ARM64 debug build `0.6.0+firefox-20261214-2` was installed as an update to the main package. Native libraries, including NDI, were retained. Input counts for scene collections and profiles remained at 7 and 2, respectively. Individual files were not checked.

During the first test, relaunching OBS from its icon closed Qt. `CLEAR_TASK` was removed from the normal launcher so the `singleTask` editor could be reused. On replay, process 26219 retained the Facebook and YouTube panels; both inputs were suspended after 30 seconds, Android reported a warm start, and the camera, microphone, and chat extractor resumed. The report is `out/firefox-resume.txt`. No Chromium services were detected in the package. Public streaming, continuous recording during idle, switching between interfaces, web video calls, and VTuber models remain untested.

APK: `out/artifacts/OBS-Android-Firefox-20261214.apk`. SHA-256 `159F8861922524E530C2B591D1BCF4FF8498B1080C4845C3723B9AA0538AE5F8`.
