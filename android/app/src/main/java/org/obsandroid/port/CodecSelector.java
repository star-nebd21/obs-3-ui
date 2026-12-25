// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import org.json.JSONObject;

final class CodecSelector {
    private static volatile MediaCodecInfo[] sCachedCodecs;

    private static MediaCodecInfo[] getRegularCodecs() {
        MediaCodecInfo[] cached = sCachedCodecs;
        if (cached != null) return cached;
        cached = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        sCachedCodecs = cached;
        return cached;
    }

    static String videoConfig(String json) {
        JSONObject out = new JSONObject();
        try {
            JSONObject req = new JSONObject(json);
            String mime = req.getString("mime");
            int w = req.getInt("width"), h = req.getInt("height");
            double fps = req.getDouble("fps");
            int bitrate = req.getInt("bitrate");
            int mode = req.getInt("mode");
            boolean wantHardware = req.optBoolean("hardware", true);
            boolean wantHdr10 = req.optBoolean("hdr10", false);
            String requested = req.optString("codec", "");
            for (MediaCodecInfo codec : getRegularCodecs()) {
                if (!codec.isEncoder() || codec.isAlias()) continue;
                if (wantHardware != codec.isHardwareAccelerated()) continue;
                if (!requested.isEmpty() && !"auto".equals(requested) && !requested.equals(codec.getName())) continue;
                try {
                    MediaCodecInfo.CodecCapabilities caps = codec.getCapabilitiesForType(mime);
                    MediaCodecInfo.VideoCapabilities vc = caps.getVideoCapabilities();
                    if (vc == null) continue;
                    if (wantHardware) {
                        if (!vc.areSizeAndRateSupported(w, h, fps) || !vc.getBitrateRange().contains(bitrate)) continue;
                    } else {
                        // Android software H.264 (c2.android.avc.encoder) advertises nominal 30fps / 12Mbps caps
                        // in XML even when it handles 1080p60 on flagship CPUs; check size and clamp bitrate.
                        if (!vc.isSizeSupported(w, h)) continue;
                    }
                    boolean surface = false;
                    boolean supportsP010 = false;
                    for (int cf : caps.colorFormats) {
                        if (cf == MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface) surface = true;
                        if (cf == 0x36) supportsP010 = true; // COLOR_FormatYUVP010
                    }
                    if (!surface) continue;
                    if (wantHardware && !caps.getEncoderCapabilities().isBitrateModeSupported(mode)) continue;
                    int hdr10Profile = 0;
                    if (wantHdr10 && caps.profileLevels != null) {
                        for (MediaCodecInfo.CodecProfileLevel pl : caps.profileLevels) {
                            if ("video/hevc".equals(mime)) {
                                if (pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10) {
                                    hdr10Profile = pl.profile;
                                    break;
                                }
                                if (pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10) {
                                    hdr10Profile = pl.profile;
                                }
                            } else if ("video/av01".equals(mime)) {
                                if (pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10) {
                                    hdr10Profile = pl.profile;
                                    break;
                                }
                                if (pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10) {
                                    hdr10Profile = pl.profile;
                                }
                            }
                        }
                        if (hdr10Profile == 0) continue;
                    }
                    out.put("codec", codec.getName());
                    out.put("max_instances", Math.max(1, caps.getMaxSupportedInstances()));
                    out.put("max_bitrate", vc.getBitrateRange().getUpper());
                    out.put("hardware", codec.isHardwareAccelerated());
                    if (hdr10Profile != 0) out.put("hdr10_profile", hdr10Profile);
                    out.put("supports_p010", supportsP010);
                    return out.toString();
                } catch (IllegalArgumentException ignored) { }
            }
            out.put("error", wantHardware
                ? "No Surface hardware encoder supports the selected resolution, FPS, bitrate, and mode"
                : "No CPU software encoder supports the selected resolution, FPS, and bitrate");
        } catch (Exception e) {
            try { out.put("error", "Could not query encoder capabilities"); } catch (Exception ignored) { }
        }
        return out.toString();
    }

    static JSONObject settings(String server, String key, int bitrate, int keyint) throws Exception {
        return settings(server, key, bitrate, keyint, 160);
    }

    static JSONObject settings(String server, String key, int bitrate, int keyint, int audioBitrate) throws Exception {
        if (audioBitrate < 128 || audioBitrate > 320 || audioBitrate % 32 != 0)
            throw new IllegalArgumentException("AAC bitrate must be between 128 and 320 kbps, in increments of 32");
        JSONObject result = new JSONObject();
        MediaCodecInfo[] codecs = getRegularCodecs();
        for (MediaCodecInfo codec : codecs) {
            if (!codec.isEncoder() || !codec.isHardwareAccelerated() || codec.isAlias()) continue;
            try {
                MediaCodecInfo.CodecCapabilities caps = codec.getCapabilitiesForType("video/avc");
                if (!caps.getVideoCapabilities().areSizeAndRateSupported(1280, 720, 30) || !caps.getVideoCapabilities().getBitrateRange().contains(bitrate*1000)) continue;
                boolean baseline = false;
                for (MediaCodecInfo.CodecProfileLevel profile : caps.profileLevels) if (profile.profile == MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline) baseline = true;
                if (!baseline) continue;
                int color = 0;
                for (int supported : caps.colorFormats) if (supported == 21) color = 21;
                if (color == 0) for (int supported : caps.colorFormats) if (supported == 19) color = 19;
                if (color == 0) continue;
                MediaCodecInfo.EncoderCapabilities encoding = caps.getEncoderCapabilities();
                int mode = encoding.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) ? 2 :
                    encoding.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR) ? 1 : -1;
                if (mode < 0) continue;
                result.put("codec_name", codec.getName()); result.put("hardware", true);
                result.put("color_format", color); result.put("bitrate_mode", mode); break;
            } catch (IllegalArgumentException ignored) { }
        }
        if (!result.has("codec_name")) throw new IllegalStateException("No H.264 hardware encoder supports 720p30 with YUV buffers");
        MediaFormat audio = MediaFormat.createAudioFormat("audio/mp4a-latm", 48000, 2);
        audio.setInteger(MediaFormat.KEY_AAC_PROFILE, 2); audio.setInteger(MediaFormat.KEY_BIT_RATE, audioBitrate * 1000);
        // Prefer hardware AAC. Most phones expose AAC as an efficient system software codec.
        String aac = null; boolean hardware = false;
        for (MediaCodecInfo codec : codecs) {
            if (!codec.isEncoder() || codec.isAlias()) continue;
            try {
                if (codec.getCapabilitiesForType("audio/mp4a-latm").isFormatSupported(audio) && (aac == null || codec.isHardwareAccelerated())) {
                    aac = codec.getName(); hardware = codec.isHardwareAccelerated(); if (hardware) break;
                }
            } catch (IllegalArgumentException ignored) { }
        }
        if (aac == null) throw new IllegalStateException("The device does not support AAC LC stereo 48 kHz at " + audioBitrate + " kbps; try a lower bitrate");
        result.put("audio_codec", aac); result.put("audio_hardware", hardware);
        result.put("audio_bitrate", audioBitrate);
        result.put("server", server); result.put("key", key); result.put("bitrate", bitrate); result.put("keyint_sec", keyint);
        return result;
    }
}
