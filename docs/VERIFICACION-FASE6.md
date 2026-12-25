# Scenes, filters, and original media: Phase 6 verification

November 23, 2026; Samsung SM-S931B connected over ADB. APK `artifacts/phase6/obs-android-editor-arm64-debug.apk`, SHA256 `B603981FC02930791C3A6A29E8A72C08DE1D06C6C077A752950FBB45CDB786F9`.

The original `obs-filters` module (`libobs-filters.so`) was built and linked, including RNNoise for noise suppression, color correction, crop/pad, mask/blend, compressor, limiter, expander, noise gate, and gain. The original `obs-ffmpeg` module (`libobs-ffmpeg.so` + `shared/media-playback`) was also built and registered `ffmpeg_source` for local/remote media playback.

## Technical findings and fixes in the GLES 3.2 graphics engine and `media-playback`

1. **GPU YUV -> RGB conversion in GLES 3.2 (`libobs-opengl`):**
   - On Android OpenGL ES 3.2, `GS_BGRX` uses the `GL_SRGB8_ALPHA8` internal format (4 channels), because three-channel `GL_SRGB8` cannot be rendered as a color attachment (`EXT_sRGB`).
   - YUV conversion shaders without an alpha channel in `libobs/data/format_conversion.effect` (`PSPlanar420_Reverse`, `PSNV12_Reverse`, `PSPlanar422_Reverse`, `PSPlanar444_Reverse`) return `float3 : TARGET`. In `gl-shaderparser.c` (`#ifdef __ANDROID__`), `float3 : TARGET` pixel-shader outputs are expanded to `out vec4` using `vec4(_main_wrap(...), 1.0)`. In `gl-subsystem.c` (`apply_swizzle`), `GL_TEXTURE_SWIZZLE_A = GL_ONE` is set for `GS_BGRX` / `GS_BGRX_UNORM`.
2. **Initial seek to the beginning of a file in `shared/media-playback` (`media.c`):**
   - `seek_to(mp_media_t *m, int64_t pos)` always searched stream `0` (`m->fmt->streams[0]`). In FLV containers where the audio sequence header precedes the video sequence header, `streams[0]` is the audio stream, and its first data packet (`Tag 4`) follows the first H.264 keyframe (`Tag 3`, `dts = 0`). As a result, `av_seek_frame` skipped the first video keyframe until `t = 2,000 s`.
   - Selecting `AVStream *stream = m->has_video ? m->v.stream : m->fmt->streams[0]` and passing `stream->index` to `av_seek_frame` positions the demuxer at the first video keyframe (`v_pts = 0`, `a_pts = 0`) and emits video from the first loop.

## `EditorProbeActivity` results on a physical device

evidence: `out/phase6/editor-probe.json` (`"pass": true`):
- Scene creation, selection, duplication (`Verified duplicate`), and deletion (`obs_scene_create`, `obs_scene_duplicate`).
- `color_source_v3` source (`Verified magenta`, `1280×720`) verified in GPU compositing (`probe_matches > 20`).
- Original `color_filter_v2` filter (`obs-filters`) with `brightness = 0.2`, verified by a changed pixel read from the GPU composition (`probe_pixel = 16086246`).
- Original `crop_filter` filter (`obs-filters`) with relative crop `left=100, right=100, top=20, bottom=20`, resizing the source to `1080×680`.
- `obs_sceneitem_t` transform (`pos`, `scale`, `rot`, `obs_sceneitem_crop` with `crop_left=16, crop_right=8`).
- `ffmpeg_source` source (`Verified media`) playing `test-media.flv` (`1280×720`, H.264 + AAC) and compositing on the GPU canvas (`probe_pixel = 2311026`, `R=35, G=67, B=114`, `probe_matches = 61`).
