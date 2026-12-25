# Native iOS probe

This target is a feasibility probe for testing AVFoundation camera capture and VideoToolbox H.264 encoding on iPhone and iPad before integrating them with libobs. It displays captured and encoded frames, resolution, and whether VideoToolbox reports hardware use. It does not change the Android app and is not yet an OBS app for iOS.

## Requirements

- macOS with Xcode and its iOS SDKs installed.
- Qt 6.9.3 for iOS and the corresponding Qt host tools.
- A simulator can verify that the app builds and opens; an iPhone or iPad is required to validate camera capture and hardware encoding.

Qt generates an iOS Xcode project from CMake; building and running it require Xcode on macOS. Configure the Qt kit and run:

```sh
export QT_IOS_ROOT="$HOME/Qt/6.9.3/ios"
bash ./ios/build-probe.sh
```

Open `out/ios-probe/TCStudioIOSProbe.xcodeproj` in Xcode, select an iOS destination, and run `tcstudio-ios-probe`. On a device, grant camera permission. The window displays input and output counters. `Encoder hardware: no / no informado` means that the system did not confirm acceleration or that the query was unavailable; it does not prove that the CPU was used.

## Scope of this probe

- Reads the native `CVPixelBuffer` from `AVCaptureVideoDataOutput` and sends it directly to `VTCompressionSession`.
- Populates the shared `VideoFrameMetadata` contract without copying the frame into an application-owned CPU buffer.
- Does not initialize libobs, start an RTMP output, capture the full screen, or implement the OBS frontend.

After building and inspecting the probe on an Apple device, the next step is to integrate the native buffer and H.264 packets with an OBS encoder/source, port libobs's graphics backend to Metal on iOS, and prepare a Broadcast Upload Extension target for screen capture. Full-screen ReplayKit capture requires separate validation of the extension flow.
