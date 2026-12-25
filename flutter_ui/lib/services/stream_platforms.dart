// SPDX-License-Identifier: GPL-2.0-or-later
import 'package:flutter/material.dart';

class StreamPlatformPreset {
  final String id;
  final String label;
  final String defaultServer;
  final String serverHint;
  final Color accent;
  final IconData icon;

  const StreamPlatformPreset({
    required this.id,
    required this.label,
    required this.defaultServer,
    this.serverHint = 'rtmps://...',
    required this.accent,
    required this.icon,
  });
}

const List<StreamPlatformPreset> kStreamPlatforms = [
  StreamPlatformPreset(
    id: 'youtube',
    label: 'YouTube Live',
    defaultServer: 'rtmps://a.rtmps.youtube.com:443/live2',
    serverHint: 'rtmps://a.rtmps.youtube.com:443/live2',
    accent: Color(0xFFFF0000),
    icon: Icons.play_circle_filled_rounded,
  ),
  StreamPlatformPreset(
    id: 'facebook',
    label: 'Facebook Live',
    defaultServer: 'rtmps://live-api-s.facebook.com:443/rtmp/',
    serverHint: 'rtmps://live-api-s.facebook.com:443/rtmp/',
    accent: Color(0xFF1877F2),
    icon: Icons.public_rounded,
  ),
  StreamPlatformPreset(
    id: 'twitch',
    label: 'Twitch',
    defaultServer: 'rtmps://live.twitch.tv:443/app',
    serverHint: 'rtmps://live.twitch.tv:443/app',
    accent: Color(0xFF9146FF),
    icon: Icons.live_tv_rounded,
  ),
  StreamPlatformPreset(
    id: 'kick',
    label: 'Kick',
    defaultServer: 'rtmps://fa723fc1b171.global-contribute.live-video.net:443/app',
    serverHint: 'rtmps://fa723fc1b171.global-contribute.live-video.net:443/app',
    accent: Color(0xFF53FC18),
    icon: Icons.bolt_rounded,
  ),
  StreamPlatformPreset(
    id: 'tiktok',
    label: 'TikTok Live',
    defaultServer: '',
    serverHint: 'Paste the TikTok LIVE Studio server URL',
    accent: Color(0xFFFE2C55),
    icon: Icons.music_video_rounded,
  ),
  StreamPlatformPreset(
    id: 'custom_rtmp',
    label: 'RTMP / RTMPS',
    defaultServer: 'rtmp://',
    serverHint: 'rtmp:// o rtmps://...',
    accent: Color(0xFF38BDF8),
    icon: Icons.dns_rounded,
  ),
  StreamPlatformPreset(
    id: 'srt',
    label: 'SRT',
    defaultServer: 'srt://',
    serverHint: 'srt://host:puerto',
    accent: Color(0xFFF59E0B),
    icon: Icons.router_rounded,
  ),
  StreamPlatformPreset(
    id: 'rist',
    label: 'RIST',
    defaultServer: 'rist://',
    serverHint: 'rist://host:puerto?buffer=500',
    accent: Color(0xFF10B981),
    icon: Icons.settings_input_antenna_rounded,
  ),
  StreamPlatformPreset(
    id: 'whip',
    label: 'WHIP (WebRTC)',
    defaultServer: 'https://',
    serverHint: 'https://server/whip (Bearer token in Key)',
    accent: Color(0xFF06B6D4),
    icon: Icons.speed_rounded,
  ),
];

StreamPlatformPreset presetForId(String id) {
  return kStreamPlatforms.firstWhere(
    (p) => p.id == id,
    orElse: () => kStreamPlatforms[5],
  );
}

/// Repairs legacy/invalid preset URLs (e.g. YouTube RTMPS hostname mismatch on
/// `a.rtmp.youtube.com` instead of `a.rtmps.youtube.com:443`) and fills the
/// verified default URL when a known platform is selected with an empty server.
String normalizeStreamServer(String raw, {String? platformId}) {
  final s = raw.trim();
  if (s.isEmpty) {
    if (platformId != null) {
      final p = presetForId(platformId);
      if (p.defaultServer.isNotEmpty &&
          p.defaultServer != 'rtmp://' &&
          p.defaultServer != 'srt://' &&
          p.defaultServer != 'rist://' &&
          p.defaultServer != 'https://') {
        return p.defaultServer;
      }
    }
    return '';
  }
  final lower = s.toLowerCase();
  if (lower == 'rtmps://a.rtmp.youtube.com/live2' ||
      lower == 'rtmps://a.rtmp.youtube.com/live2/' ||
      lower == 'rtmps://a.rtmp.youtube.com:443/live2' ||
      lower == 'rtmps://a.rtmp.youtube.com:443/live2/' ||
      lower == 'rtmps://a.rtmps.youtube.com/live2') {
    return 'rtmps://a.rtmps.youtube.com:443/live2';
  }
  if (lower.startsWith('rtmps://b.rtmp.youtube.com/')) {
    return 'rtmps://b.rtmps.youtube.com:443/${s.substring('rtmps://b.rtmp.youtube.com/'.length)}';
  }
  if (lower == 'rtmps://live.twitch.tv/app' ||
      lower == 'rtmps://live.twitch.tv/app/') {
    return 'rtmps://live.twitch.tv:443/app';
  }
  if (lower == 'rtmps://fa723fc1b171.global-contribute.live-video.net/app' ||
      lower == 'rtmps://fa723fc1b171.global-contribute.live-video.net/app/') {
    return 'rtmps://fa723fc1b171.global-contribute.live-video.net:443/app';
  }
  return s;
}
