# Multichat in the Live Chat source

The `android_chat_source` source retains its properties and individual URL.
Enabling **Multichat · combine several channels** reveals a 1–6 channel selector
and independent groups with a URL and enable checkbox. The first channel inherits
the saved individual URL until it has its own configuration. Disabling Multichat
restores the previous behavior.

All ten layouts and background, font, and size controls are retained. YouTube,
Twitch, and Kick icons and channel names can be hidden. Properties are native OBS
properties exposed in Qt, Compose, and Flutter.

**Chat resolution (native engine)** offers Normal (1×), High (2×, default), and
Ultra (3×). The source size, framing, and line breaks remain unchanged; only the
pixel density of the bitmap delivered to OBS increases. A 460 × 720 chat is
rendered at 920 × 1440 in High mode. Rendering is capped at 4096 pixels per side
and 8 294 400 pixels total.

Official Kick and Twitch emotes are rendered inline as images. GIFs retain
animation and transparency; Twitch requests 3× images. Positions are interpreted
by Unicode code point so a preceding emoji does not shift the emote. Downloads
share a 20 MiB cache, notify each chat waiting for an image, and use backoff after
failures. Visible animated emotes render at about 30 FPS; static chat updates
when content changes. Emotes from extensions such as 7TV, BTTV, and FFZ require
additional integration.

Each channel retains its own transport, connection generation, and extractor.
Existing sessions are reused when changing the layout or configuring another
channel. Duplicate URLs are deduplicated; recognized variants of the same
channel use a shared key. Message IDs include that key to prevent cross-platform
collisions. Messages enter a shared rendering queue limited to 36 items and 400
deduplication IDs. Pending events from closed sessions are discarded. Disabling
a channel removes its messages from the combined view.

Twitch uses its IRC/WebSocket TLS transport. Kick negotiates its current
Centrifugo service, requests a short-lived guest token, and confirms the
subscription before reporting a connection; the token is not saved. It loads up
to twelve recent messages and deduplicates subsequent live events. If a channel
cannot be resolved, the web extractor is used. YouTube uses the web extractor
with the app's browser sessions. Reconnection and errors are independent per
channel; temporary web failures use progressive backoff. **Interact** shows the
channels and lets users open any channel requiring access or verification. A
loaded page is not considered proof of message reception: diagnostic counters
increase only for real accepted messages.

The implementation does not send messages to platforms. Functionality and
access depend on connectivity and platform policies; the web fallback may
require a signed-in session or manual verification.

## Verification

`scripts/build-apk.ps1 -RegressionApp -WithNdi` generates the isolated package.
Copy its APK to `out/multichat/multichat-test.apk` and run:

```powershell
& .\scripts\test-multichat-device.ps1 -Serial '<serial>'
```

The test creates a real Chat source and serves two local DOM chats, including
matching message IDs. It checks combination, URL deduplication, independent
disable, connection preservation when changing layouts, HTTP 503 recovery,
icons for all three platforms in all ten layouts with transparent backgrounds,
and compatibility with individual mode.

The same runner accepts `-Live -YoutubeUrl <url> -KickUrl <url>` to read real
chats using the installed app's session. The test component exists only in debug
builds and requires the system DUMP permission for ADB invocation; it is absent
from distribution builds. The runner does not change permissions or component
state. `-SourceName` configures an existing Chat source with both channels and
saves the project; it refuses to do so while an output is active. Isolated tests
do not modify production data. Reports are written to `out/multichat/`.

Regression also checks Twitch Unicode positions, Kick tokens, GIFs with varying
frame counts and alpha, emotes in all ten layouts at 1×/2×/3×, allocation limits,
and native reception at double resolution. A page that sends one image-bearing
message verifies redraw after the image downloads without waiting for another
message. `-VerifyEmotes` adds checks using real images from the Kick and Twitch
CDNs; in `-Live` mode it waits for the emote to render.

Validation on December 11, 2026, on Samsung SM-S931B: all seven isolated checks
passed. The final APK was installed through ADB, and the existing
`Chat en Vivo (Diseños)` source was saved with the app's YouTube channel and Kick
`dfdf99`. The live test recorded one YouTube message and twelve Kick messages in
the same source, with 46 frames accepted by the native engine. The twelve Kick
messages include recent history received after subscription confirmation; this
test does not separately measure new WebSocket publications. The report is in
`out/multichat/multichat-live.json`. The normal Qt interface was restored
afterward.

The expanded validation on the same day passed all 17 checks, including download
and decoding of real emotes from both CDNs. In the user's source at logical size
762 × 720, High mode delivered 1524 × 1440 bitmaps and rendered two animated
Kick emotes. Saved YouTube messages were also received; live reception from the
user's Twitch channel was not tested. Its Unicode parser and the official Kappa
image were verified on the phone.
