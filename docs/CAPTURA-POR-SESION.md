# Session-based screen capture

In the screen source properties (Android), tap **Authorize screen capture**. Qt, Compose, and Flutter launch the MediaProjection picker from their own editor without opening OBS's portrait activity. Android determines the available options; the app does not choose on the user's behalf and does not save or reuse the authorization response.

**Keep screen-capture authorization for the session** is enabled by default. Scene changes reuse the same projection. When OBS no longer marks any screen sources as visible, the video surface is detached after 350 ms while the projection and Android indicator remain active. Internal audio requested by a separate source can continue. If several sources are enabled, only one needs to request that the session be kept alive. The projection ends when the last screen source is removed and no internal-audio request remains.

To stop capturing, use **Stop screen** in the OBS notification or tap Android's indicator. Permission must be granted again for the next session, including after the phone is locked on recent Android versions. See the [MediaProjection documentation](https://developer.android.com/media/grow/media-projection).

## Device test

The installed build was 0.6.0+screen-session-20261214-2. The Android log confirmed that System UI opened MediaProjectionPermissionActivity when **Authorize** was tapped in Qt's properties. Video at 1280 × 590 was received, and internal audio capture started. The same session persisted while the source was hidden and shown, and while switching from Game to Welcome and back. The portrait view was restored.

The collection shares the source between Game and the portrait scene. No surface-detachment message was observed during this test. Permission continuity was verified, but the processing savings from hiding all references remain unmeasured. The system options list was not visually checked, and the flow was not repeated in Compose or Flutter.
