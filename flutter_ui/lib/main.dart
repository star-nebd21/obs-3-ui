// SPDX-License-Identifier: GPL-2.0-or-later
import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'services/obs_bridge.dart';
import 'services/stream_platforms.dart';
import 'theme/obs_theme.dart';
import 'widgets/studio_pro_widgets.dart';
import 'widgets/mobile_plugins.dart';
import 'widgets/studio_sheets.dart';
import 'widgets/vertical_studio.dart';
import 'widgets/text_prompt_dialog.dart';
import 'widgets/live_graphics_panel.dart';
import 'widgets/director_deck_sheet.dart';
import 'widgets/pc_remote_studio_screen.dart';
import 'widgets/production_tools_sheet.dart';
import 'widgets/mobile_performance.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
  runApp(const ObsMobileStudioApp());
}

/// Computes even SurfaceTexture dimensions matching the OBS base canvas aspect
/// ratio so native rendering fills the buffer edge-to-edge without pillarboxing
/// or Flutter Texture horizontal/vertical stretch distortion.
({int width, int height}) previewTextureSizeForCanvas(
  int baseW,
  int baseH, {
  int maxEdge = 1280,
}) {
  final bw = baseW > 0 ? baseW : 1920;
  final bh = baseH > 0 ? baseH : 1080;
  int even(double v) => ((v / 2).round() * 2).clamp(64, maxEdge);
  if (bw >= bh) {
    return (width: even(maxEdge.toDouble()), height: even(maxEdge * bh / bw));
  }
  return (width: even(maxEdge * bw / bh), height: even(maxEdge.toDouble()));
}

class ObsTransitionPreset {
  final String id;
  final String label;
  final IconData icon;
  const ObsTransitionPreset(this.id, this.label, this.icon);
}

const List<ObsTransitionPreset> kObsTransitions = [
  ObsTransitionPreset('fade_transition', 'Fundido', Icons.gradient_rounded),
  ObsTransitionPreset('cut_transition', 'Cut', Icons.content_cut_rounded),
  ObsTransitionPreset(
    'android_move_transition',
    'Move Transition',
    Icons.open_with_rounded,
  ),
  ObsTransitionPreset(
    'obs_stinger_transition',
    'Stinger (Video)',
    Icons.movie_filter_rounded,
  ),
  ObsTransitionPreset('swipe_transition', 'Deslizamiento', Icons.swipe_rounded),
  ObsTransitionPreset(
    'slide_transition',
    'Diapositiva',
    Icons.slideshow_rounded,
  ),
  ObsTransitionPreset(
    'fade_to_color_transition',
    'Fade to color',
    Icons.invert_colors_rounded,
  ),
  ObsTransitionPreset(
    'wipe_transition',
    'Luma Wipe',
    Icons.blur_linear_rounded,
  ),
];

class ObsMobileStudioApp extends StatefulWidget {
  const ObsMobileStudioApp({super.key});

  @override
  State<ObsMobileStudioApp> createState() => _ObsMobileStudioAppState();
}

class _ObsMobileStudioAppState extends State<ObsMobileStudioApp> {
  ObsThemePalette _palette = kObsThemes[0];

  void _setThemeById(String id) {
    final next = obsThemeForId(id);
    if (next.id != _palette.id && mounted) {
      setState(() => _palette = next);
    }
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'OBS Studio',
      debugShowCheckedModeBanner: false,
      theme: _palette.toMaterialTheme(),
      home: StudioHomeScreen(palette: _palette, onThemeChanged: _setThemeById),
    );
  }
}

class StudioHomeScreen extends StatefulWidget {
  final ObsThemePalette palette;
  final ValueChanged<String> onThemeChanged;

  const StudioHomeScreen({
    super.key,
    required this.palette,
    required this.onThemeChanged,
  });

  @override
  State<StudioHomeScreen> createState() => _StudioHomeScreenState();
}

class _StudioHomeScreenState extends State<StudioHomeScreen>
    with WidgetsBindingObserver, SingleTickerProviderStateMixin {
  final ObsBridge _bridge = ObsBridge();
  late final TabController _tabController;

  ObsStudioState _state = const ObsStudioState();
  int? _previewTextureId;
  int? _previewTexW;
  int? _previewTexH;
  bool _attachingPreview = false;
  int? _studioPreviewTextureId;
  int? _studioPreviewTexW;
  int? _studioPreviewTexH;
  bool _attachingStudioPreview = false;
  int? _selectedSourceId;
  final _audioLevels = ValueNotifier<Map<String, ObsAudioLevel>>(const {});
  final _statusBarState = ValueNotifier<ObsStudioState>(const ObsStudioState());
  Timer? _vuTimer;
  bool _vuBusy = false;
  bool _hasDesktopFallback = true;
  String _defaultUiMode = 'flutter';
  String _activeVtuberGesture = '';
  final _cropPreviewTexture = ValueNotifier<int?>(null);
  final Map<String, bool> _vtuberExpr = {
    'happy': false,
    'star': false,
    'gloom': false,
    'cry': false,
    'coat': false,
  };
  final Map<String, double> _draggingVolumes = {};
  Timer? _pollTimer;
  final _pollClock = Stopwatch()..start();
  Future<void>? _pollInFlight;
  int _lastPollMs = -3000;
  int _lastFullPollMs = -3000;
  bool _foreground = true;
  int _extraActiveStreams = 0;

  // Live HD PC OBS preview frames (ValueNotifiers update ONLY preview widget at high FPS)
  final ValueNotifier<Uint8List?> _pcProgramShot = ValueNotifier<Uint8List?>(null);
  final ValueNotifier<Uint8List?> _pcPreviewShot = ValueNotifier<Uint8List?>(null);
  bool _pcShotLoopActive = false;

  // Shared Custom Browser Docks (Mozilla GeckoView, synced with Qt user.ini)
  List<ObsBrowserDock> _browserDocks = [];
  int _selectedDockIndex = 0;
  bool _dockExpanded = false;
  bool _modalSuspended = false;
  final GlobalKey _browserSlotKey = GlobalKey();
  final Set<int> _startedDockIds = {};
  final _lastDockBounds = <int, (int, int, int, int, bool)>{};
  bool _dockSyncScheduled = false;
  bool _dockSyncRunning = false;
  bool _dockSyncRequested = false;

  // Safe Live Lock for long events
  bool _safeLockActive = false;
  bool _safeLockPausePreview = true;
  bool _safeLockDimScreen = true;
  bool _oneHand = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _tabController = TabController(length: 7, vsync: this);
    _tabController.addListener(_onTabChanged);
    unawaited(_restoreOneHand());
    _initSession();
  }

  Future<void> _restoreOneHand() async {
    try {
      final enabled = await _bridge.oneHand();
      if (mounted && enabled) setState(() => _oneHand = true);
    } on PlatformException {
      // Leave the standard layout available during a session change.
    } on MissingPluginException {
      // Widget preview without the Android host.
    }
  }

  Future<void> _openMobilePerformance() async {
    await _withDockSuspended(() async {
      if (!mounted) return;
      await showModalBottomSheet<void>(
        context: context, isScrollControlled: true, useSafeArea: true,
        backgroundColor: _p.bgBase,
        builder: (_) => MobilePerformanceSheet(
          palette: _p, bridge: _bridge, oneHand: _oneHand,
          onLayout: (enabled) { if (mounted) setState(() => _oneHand = enabled); },
        ),
      );
    });
  }

  Widget _thumbBar() => Material(
    color: _p.bgBase,
    child: SafeArea(top: false, child: Row(
      mainAxisAlignment: MainAxisAlignment.spaceEvenly,
      children: [
        for (final item in <(String,IconData,VoidCallback)>[
          ('Scenes', Icons.layers_outlined, () => _tabController.animateTo(0)),
          ('Audio', Icons.graphic_eq, () => _tabController.animateTo(2)),
          ('Director', Icons.grid_view_rounded, _openDirectorDeck),
          ('Performance', Icons.speed, _openMobilePerformance),
          ('Lock', Icons.lock_outline, _enterSafeLock),
        ])
          IconButton(tooltip: item.$1, onPressed: item.$3, color: _p.text,
            constraints: const BoxConstraints(minWidth: 48, minHeight: 48),
            icon: Icon(item.$2)),
      ],
    )),
  );

  void _onTabChanged() {
    if (!mounted) return;
    if (_tabController.index != 4 && _dockExpanded) {
      _setDockExpanded(false);
    }
    _syncVuMeterTimer();
    _scheduleBrowserDockSync();
  }

  void _setDockExpanded(bool expanded) {
    if (_dockExpanded == expanded) return;
    setState(() => _dockExpanded = expanded);
    _syncPreviewAttachments();
    _scheduleBrowserDockSync();
  }

  void _syncVuMeterTimer() {
    final wantVu = _foreground &&
        _tabController.index == 2 &&
        _state.connected &&
        !_safeLockActive;
    if (wantVu && _vuTimer == null) {
      _vuTimer = Timer.periodic(
        const Duration(milliseconds: 65),
        (_) => _pollAudioLevels(),
      );
    } else if (!wantVu && _vuTimer != null) {
      _vuTimer?.cancel();
      _vuTimer = null;
    }
  }

  Future<void> _enterSafeLock() async {
    if (_safeLockActive) return;
    setState(() => _safeLockActive = true);
    _syncVuMeterTimer();
    await _bridge.browserDockSuspend(true);
    await _bridge.setSafeLockMode(locked: true, dimScreen: _safeLockDimScreen);
    if (_safeLockPausePreview) {
      await _detachPreview();
    }
  }

  Future<void> _exitSafeLock() async {
    if (!_safeLockActive) return;
    setState(() => _safeLockActive = false);
    await _bridge.setSafeLockMode(locked: false, dimScreen: false);
    if (!_modalSuspended) {
      await _bridge.browserDockSuspend(false);
      _scheduleBrowserDockSync();
    }
    unawaited(_ensurePreviewAttached());
    if (_state.studioMode) {
      unawaited(_ensureStudioPreviewAttached());
    }
    _syncVuMeterTimer();
    _showSnack('Screen unlocked');
  }

  Future<void> _updateSafeLockOptions({
    bool? pausePreview,
    bool? dimScreen,
  }) async {
    final nextPause = pausePreview ?? _safeLockPausePreview;
    final nextDim = dimScreen ?? _safeLockDimScreen;
    setState(() {
      _safeLockPausePreview = nextPause;
      _safeLockDimScreen = nextDim;
    });
    if (_safeLockActive) {
      await _bridge.setSafeLockMode(locked: true, dimScreen: nextDim);
      if (nextPause) {
        await _detachPreview();
      } else {
        unawaited(_ensurePreviewAttached());
        if (_state.studioMode) {
          unawaited(_ensureStudioPreviewAttached());
        }
      }
    }
  }

  Future<void> _pollAudioLevels() async {
    if (_vuBusy || !mounted || !_foreground || _tabController.index != 2) {
      return;
    }
    _vuBusy = true;
    try {
      final levels = await _bridge.getAudioLevels();
      if (mounted && _foreground && _tabController.index == 2 && !_safeLockActive) {
        _audioLevels.value = levels;
      }
    } finally {
      _vuBusy = false;
    }
  }

  Future<void> _initSession() async {
    final mode = await _bridge.getDefaultUiMode();
    final hasDesktop = await _bridge.hasDesktopFallback();
    final docks = await _bridge.getBrowserDocks();
    if (mounted) {
      setState(() {
        _defaultUiMode = mode;
        _hasDesktopFallback = hasDesktop;
        _browserDocks = docks;
        if (_selectedDockIndex >= _browserDocks.length) _selectedDockIndex = 0;
      });
    }
    await _refreshState();
    if (!mounted) return;
    _syncStateTimer();
  }

  void _syncStateTimer() {
    if (!_foreground) {
      _pollTimer?.cancel();
      _pollTimer = null;
      return;
    }
    _pollTimer ??= Timer.periodic(const Duration(seconds: 1), (_) {
      if (_pollInFlight != null) return;
      final now = _pollClock.elapsedMilliseconds;
      final reducedPolling = _safeLockActive;
      if (reducedPolling && now - _lastPollMs < 2000) return;
      final full = !reducedPolling && now - _lastFullPollMs >= 3000;
      unawaited(_pollState(includeSceneDetails: full || !_state.connected));
    });
  }

  Future<T> _withDockSuspended<T>(Future<T> Function() fn) async {
    _modalSuspended = true;
    await _bridge.browserDockSuspend(true);
    try {
      return await fn();
    } finally {
      _modalSuspended = false;
      if (!_safeLockActive) {
        await _bridge.browserDockSuspend(false);
        _scheduleBrowserDockSync();
      }
    }
  }

  void _scheduleBrowserDockSync() {
    if (_dockSyncRunning) {
      _dockSyncRequested = true;
      return;
    }
    if (_dockSyncScheduled) return;
    _dockSyncScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _dockSyncScheduled = false;
      if (mounted) unawaited(_runBrowserDockSync());
    });
    WidgetsBinding.instance.ensureVisualUpdate();
  }

  Future<void> _runBrowserDockSync() async {
    _dockSyncRunning = true;
    try {
      await _syncBrowserDockBounds();
    } finally {
      _dockSyncRunning = false;
      if (_dockSyncRequested && mounted) {
        _dockSyncRequested = false;
        _scheduleBrowserDockSync();
      }
    }
  }

  Future<void> _sendBrowserDockBounds(
    int id,
    int x,
    int y,
    int width,
    int height,
    bool visible,
  ) async {
    final next = (x, y, width, height, visible);
    if (_lastDockBounds[id] == next) return;
    final sent = await _bridge.browserDockBounds(id, x, y, width, height, visible);
    if (sent && _startedDockIds.contains(id)) _lastDockBounds[id] = next;
  }

  bool get _canShowBrowserDock =>
      (_tabController.index == 4 || _dockExpanded) &&
      !_modalSuspended &&
      !_safeLockActive;

  Future<void> _syncBrowserDockBounds() async {
    if (!_canShowBrowserDock || _browserDocks.isEmpty) {
      for (final id in _startedDockIds.toList()) {
        await _sendBrowserDockBounds(id, 0, 0, 0, 0, false);
      }
      return;
    }
    if (_selectedDockIndex >= _browserDocks.length) {
      _selectedDockIndex = 0;
    }
    final active = _browserDocks[_selectedDockIndex];
    final activeId = active.nativeId;
    if (!_startedDockIds.contains(activeId)) {
      _startedDockIds.add(activeId);
      await _bridge.browserDockUpsert(activeId, active.url, active.desktop);
    }
    for (final id in _startedDockIds.toList()) {
      if (id != activeId) {
        await _sendBrowserDockBounds(id, 0, 0, 0, 0, false);
      }
    }
    if (!mounted ||
        !_canShowBrowserDock ||
        _selectedDockIndex >= _browserDocks.length ||
        _browserDocks[_selectedDockIndex].nativeId != activeId) {
      return;
    }
    final ctx = _browserSlotKey.currentContext;
    if (ctx == null || !ctx.mounted) return;
    final box = ctx.findRenderObject() as RenderBox?;
    if (box == null || !box.hasSize || !box.attached) return;
    final topLeft = box.localToGlobal(Offset.zero);
    final mq = MediaQuery.of(context);
    final dpr = mq.devicePixelRatio;
    // The editor stays behind the keyboard. Move the same GeckoView above
    // the IME instead of hiding it (GONE drops focus and dismisses the IME).
    var top = topLeft.dy;
    var height = box.size.height;
    if (mq.viewInsets.bottom > 0) {
      final bottom = mq.size.height - mq.viewInsets.bottom;
      final space = bottom - mq.viewPadding.top;
      if (space * dpr < 32) return;
      height = height.clamp(0.0, space);
      top = mq.viewPadding.top +
          (top - mq.viewPadding.top).clamp(0.0, space - height);
    }
    final x = (topLeft.dx * dpr).round();
    final y = (top * dpr).round();
    final w = (box.size.width * dpr).round();
    final h = (height * dpr).round();
    await _sendBrowserDockBounds(activeId, x, y, w, h, w >= 32 && h >= 32);
  }

  @override
  void didChangeMetrics() {
    if (_tabController.index == 4 || _dockExpanded) {
      _scheduleBrowserDockSync();
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    _foreground = state == AppLifecycleState.resumed;
    _syncStateTimer();
    if (_foreground) _syncPcShotLoop();
    _syncVuMeterTimer();
    if (state == AppLifecycleState.resumed) {
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
      _syncPreviewAttachments();
      _refreshState();
    } else if (state == AppLifecycleState.paused ||
        state == AppLifecycleState.inactive) {
      _detachPreview();
    }
  }

  bool _verticalEditorOpen = false;
  int _verticalRevision = 0;

  Future<void> _openVerticalEditor(String scene) async {
    if (_verticalEditorOpen) return;
    _verticalEditorOpen = true;
    try {
      await _detachPreview();
      if (!mounted) return;
      await Navigator.of(context).push<void>(MaterialPageRoute(
        builder: (_) => VerticalEditor(bridge: _bridge, palette: _p, scene: scene),
      ));
    } finally {
      await _bridge.detachStudioPreview();
      _verticalEditorOpen = false;
      if (mounted) _syncPreviewAttachments();
    }
  }

  bool get _canAttachPreviews =>
      !_verticalEditorOpen &&
      _foreground &&
      !_dockExpanded &&
      _state.connected &&
      !_state.pcRemoteMode &&
      !(_safeLockActive && _safeLockPausePreview);

  void _syncPreviewAttachments() {
    if (!_canAttachPreviews) {
      unawaited(_detachPreview());
      return;
    }
    unawaited(_ensurePreviewAttached());
    if (_state.studioMode) {
      unawaited(_ensureStudioPreviewAttached());
    } else {
      unawaited(_detachStudioPreview());
    }
  }

  Future<void> _ensurePreviewAttached() async {
    final target = previewTextureSizeForCanvas(
      _state.baseW,
      _state.baseH,
      maxEdge: 1280,
    );
    final matchesSize =
        _previewTextureId != null &&
        _previewTexW == target.width &&
        _previewTexH == target.height;
    if (matchesSize || _attachingPreview || !_canAttachPreviews) {
      return;
    }
    _attachingPreview = true;
    if (_previewTextureId != null && mounted) {
      setState(() {
        _previewTextureId = null;
        _previewTexW = null;
        _previewTexH = null;
      });
      if (!_state.studioMode) _cropPreviewTexture.value = null;
    }
    bool discarded = false;
    try {
      final id = await _bridge.attachPreview(
        width: target.width,
        height: target.height,
      );
      if (id == null || id < 0) return;
      final current = previewTextureSizeForCanvas(
        _state.baseW,
        _state.baseH,
        maxEdge: 1280,
      );
      if (!mounted ||
          !_canAttachPreviews ||
          current.width != target.width ||
          current.height != target.height) {
        discarded = true;
        await _bridge.detachPreview();
      } else {
        setState(() {
          _previewTextureId = id;
          _previewTexW = target.width;
          _previewTexH = target.height;
        });
        if (!_state.studioMode) _cropPreviewTexture.value = id;
      }
    } finally {
      _attachingPreview = false;
      if (discarded && mounted && _canAttachPreviews) {
        unawaited(_ensurePreviewAttached());
      }
    }
  }

  Future<void> _ensureStudioPreviewAttached() async {
    final target = previewTextureSizeForCanvas(
      _state.baseW,
      _state.baseH,
      maxEdge: 960,
    );
    final matchesSize =
        _studioPreviewTextureId != null &&
        _studioPreviewTexW == target.width &&
        _studioPreviewTexH == target.height;
    if (matchesSize ||
        _attachingStudioPreview ||
        !_canAttachPreviews ||
        !_state.studioMode) {
      return;
    }
    _attachingStudioPreview = true;
    if (_studioPreviewTextureId != null && mounted) {
      setState(() {
        _studioPreviewTextureId = null;
        _studioPreviewTexW = null;
        _studioPreviewTexH = null;
      });
      if (_state.studioMode) _cropPreviewTexture.value = null;
    }
    bool discarded = false;
    try {
      final id = await _bridge.attachStudioPreview(
        width: target.width,
        height: target.height,
      );
      if (id == null || id < 0) return;
      final current = previewTextureSizeForCanvas(
        _state.baseW,
        _state.baseH,
        maxEdge: 960,
      );
      if (!mounted ||
          !_canAttachPreviews ||
          !_state.studioMode ||
          current.width != target.width ||
          current.height != target.height) {
        discarded = true;
        // The vertical editor replaces this slot and releases it on exit.
        if (!_verticalEditorOpen) await _bridge.detachStudioPreview();
      } else {
        setState(() {
          _studioPreviewTextureId = id;
          _studioPreviewTexW = target.width;
          _studioPreviewTexH = target.height;
        });
        if (_state.studioMode) _cropPreviewTexture.value = id;
      }
    } finally {
      _attachingStudioPreview = false;
      if (discarded && mounted && _canAttachPreviews && _state.studioMode) {
        unawaited(_ensureStudioPreviewAttached());
      }
    }
  }

  Future<void> _detachStudioPreview() async {
    if (_studioPreviewTextureId == null) return;
    setState(() {
      _studioPreviewTextureId = null;
      _studioPreviewTexW = null;
      _studioPreviewTexH = null;
    });
    await _bridge.detachStudioPreview();
  }

  Future<void> _detachPreview() async {
    final programAttached = _previewTextureId != null;
    final studioAttached = _studioPreviewTextureId != null;
    if (!programAttached && !studioAttached) return;
    setState(() {
      _previewTextureId = null;
      _previewTexW = null;
      _previewTexH = null;
      _studioPreviewTextureId = null;
      _studioPreviewTexW = null;
      _studioPreviewTexH = null;
    });
    await Future.wait<void>([
      if (programAttached) _bridge.detachPreview(),
      if (studioAttached) _bridge.detachStudioPreview(),
    ]);
  }

  Future<void> _refreshState() async {
    // An action arriving during a scheduled poll still needs a fresh snapshot.
    while (mounted) {
      final pending = _pollInFlight;
      if (pending == null) {
        await _pollState(includeSceneDetails: true);
        return;
      }
      await pending;
    }
  }

  Future<void> _pollState({required bool includeSceneDetails}) async {
    _lastPollMs = _pollClock.elapsedMilliseconds;
    final pending = _readState(includeSceneDetails: includeSceneDetails);
    _pollInFlight = pending;
    try {
      await pending;
    } finally {
      _pollInFlight = null;
    }
  }

  int _consecutivePollFailures = 0;

  Future<void> _readState({required bool includeSceneDetails}) async {
    final next = await _bridge.getState(
      includeSceneDetails: includeSceneDetails,
      previous: _state,
    );
    if (!next.connected && _state.connected) {
      _consecutivePollFailures++;
      if (_consecutivePollFailures < 3) {
        return;
      }
    } else if (next.connected) {
      _consecutivePollFailures = 0;
    }
    // Older hosts do not provide the live target count in the state snapshot.
    final extra = !next.connected || next.pcRemoteMode
        ? 0
        : next.extraActiveCount ??
            (includeSceneDetails
                ? (await _bridge.getMultistream()).extraActiveCount
                : _extraActiveStreams);
    if (!mounted) return;
    if (includeSceneDetails && next.connected) {
      _lastFullPollMs = _pollClock.elapsedMilliseconds;
    }
    final selected = _selectedSourceId;
    final keepSelection = selected != null && next.sources.any((s) => s.id == selected);
    final editorChanged = next.editorState != _state.editorState ||
        extra != _extraActiveStreams ||
        (selected != null && !keepSelection);
    if (editorChanged) {
      setState(() {
        _state = next;
        _extraActiveStreams = extra;
        if (!keepSelection) _selectedSourceId = null;
      });
    } else {
      _state = next;
    }
    if (_statusBarKey(next) != _statusBarKey(_statusBarState.value)) {
      _statusBarState.value = next;
    }
    _cropPreviewTexture.value = next.studioMode
        ? _studioPreviewTextureId
        : _previewTextureId;
    if (!next.pcRemoteMode) {
      _pcProgramShot.value = null;
      _pcPreviewShot.value = null;
    }
    if (next.connected && !next.pcRemoteMode && next.theme.isNotEmpty) {
      widget.onThemeChanged(next.theme);
    }
    _syncPreviewAttachments();
    _syncPcShotLoop();
    _syncVuMeterTimer();
  }

  int _streamHealth(ObsStudioState state) {
    if (state.totalStreamFrames <= 0) return 0;
    final loss = state.droppedFrames / state.totalStreamFrames;
    if (loss >= 0.05) return 2;
    return loss >= 0.01 ? 1 : 0;
  }

  Object _statusBarKey(ObsStudioState state) => (
    state.connected,
    state.pcRemoteMode,
    state.pcRemoteHost,
    state.streaming,
    state.recording,
    state.reconnecting,
    state.streamSec,
    state.recSec,
    state.fps.toStringAsFixed(0),
    state.streamBitrateKbps.toStringAsFixed(0),
    state.tempC.toStringAsFixed(1),
    state.ramMb,
    state.battery,
    state.charging,
    _streamHealth(state),
  );

  void _syncPcShotLoop() {
    // Let an outstanding screenshot finish on pause. Keeping the busy flag
    // until the loop exits prevents two loops after a fast pause/resume.
    if (!_foreground) return;
    final wantShots = _state.pcRemoteMode && !_safeLockActive;
    if (wantShots && !_pcShotLoopActive) {
      _pcShotLoopActive = true;
      unawaited(_runPcShotLoop());
    } else if (!wantShots) {
      _pcShotLoopActive = false;
    }
  }

  Future<void> _runPcShotLoop() async {
    while (_pcShotLoopActive && mounted && _foreground && _state.pcRemoteMode && !_safeLockActive) {
      final sw = Stopwatch()..start();
      final progScene = _state.activeScene;
      final studio = _state.studioMode;
      final prevScene = studio ? _state.previewScene : '';
      try {
        if (studio && progScene.isNotEmpty && prevScene.isNotEmpty && prevScene != progScene) {
          final results = await Future.wait<Uint8List?>([
            _bridge.pcRemoteGetScreenshotBytes(progScene, width: 960, height: 0, quality: 84),
            _bridge.pcRemoteGetScreenshotBytes(prevScene, width: 960, height: 0, quality: 84),
          ]);
          if (mounted && _state.pcRemoteMode) {
            if (results[0] != null && results[0]!.isNotEmpty) {
              _pcProgramShot.value = results[0];
            }
            if (results[1] != null && results[1]!.isNotEmpty) {
              _pcPreviewShot.value = results[1];
            }
          }
        } else if (progScene.isNotEmpty) {
          final bytes = await _bridge.pcRemoteGetScreenshotBytes(
            progScene,
            width: 1280,
            height: 0,
            quality: 88,
          );
          if (mounted && _state.pcRemoteMode && bytes != null && bytes.isNotEmpty) {
            _pcProgramShot.value = bytes;
            if (prevScene.isNotEmpty) _pcPreviewShot.value = bytes;
          }
        } else {
          await Future<void>.delayed(const Duration(milliseconds: 120));
          continue;
        }
      } catch (_) {
        await Future<void>.delayed(const Duration(milliseconds: 120));
        continue;
      }
      final waitMs = (100 - sw.elapsedMilliseconds).clamp(0, 100);
      if (waitMs > 0) {
        await Future<void>.delayed(Duration(milliseconds: waitMs));
      }
    }
    _pcShotLoopActive = false;
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _pollTimer?.cancel();
    _pcShotLoopActive = false;
    _pcProgramShot.dispose();
    _pcPreviewShot.dispose();
    _vuTimer?.cancel();
    _audioLevels.dispose();
    _statusBarState.dispose();
    _tabController.dispose();
    _cropPreviewTexture.dispose();
    unawaited(_bridge.setSafeLockMode(locked: false, dimScreen: false));
    _bridge.detachStudioPreview();
    _bridge.detachPreview();
    super.dispose();
  }

  void _showSnack(String msg, {bool isError = false}) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).clearSnackBars();
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(msg),
        duration: Duration(milliseconds: isError ? 2600 : 1500),
        behavior: SnackBarBehavior.floating,
        backgroundColor: isError
            ? const Color(0xFF991B1B)
            : const Color(0xFF1E293B),
      ),
    );
  }

  Future<void> _confirmAndSwitchToDesktop() =>
      _confirmAndSwitchToMode('qt', 'Desktop (Qt)');

  Future<void> _confirmAndSwitchToMode(String targetMode, String label) async {
    final outputs = await _bridge.getMultistream();
    if (!mounted) return;
    if (_state.streaming ||
        _state.recording ||
        outputs.extraActiveCount > 0 ||
        outputs.vertical.active) {
      final go = await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          scrollable: true,
          insetPadding: const EdgeInsets.symmetric(
            horizontal: 20,
            vertical: 12,
          ),
          backgroundColor: const Color(0xFF111827),
          title: const Text('Streaming or recording in progress'),
          content: Text(
            'The $label interface runs in a separate process without Flutter. '
            'If you switch now, the current stream/recording will stop.\n\n'
            'Stop it and open $label?',
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('Cancel'),
            ),
            FilledButton(
              style: FilledButton.styleFrom(
                backgroundColor: const Color(0xFFDC2626),
              ),
              onPressed: () => Navigator.pop(ctx, true),
              child: Text('Stop and go to $label'),
            ),
          ],
        ),
      );
      if (go != true) return;
    }
    try {
      if (_state.pcRemoteMode) {
        await _bridge.pcRemoteDisconnect();
      }
      final stopped = await _bridge.multistreamAction({'action': 'stop_all'});
      if (!stopped.ok) throw StateError(stopped.error);
      final state = await _bridge.getState();
      if (state.recording && !state.pcRemoteMode) {
        final recording = await _bridge.executeAction({
          'action': 'stop_record',
        });
        if (!recording.ok) throw StateError(recording.error);
      }
      await _bridge.switchToDesktop();
    } catch (error) {
      _showSnack('Could not open $label: $error', isError: true);
      await _ensurePreviewAttached();
    }
  }

  Future<void> _handleLiveButtonTap() async {
    if (_state.pcRemoteMode) {
      final res = await _bridge.executeAction({'action': 'toggle_stream'});
      await _refreshState();
      if (!res.ok && res.error.isNotEmpty) {
        _showSnack(res.error, isError: true);
      }
      return;
    }
    await _withDockSuspended(() async {
      await showMultistreamGoLiveSheet(
        context: context,
        bridge: _bridge,
        palette: _p,
        studioState: _state,
        onStateChanged: _refreshState,
        onSnack: _showSnack,
      );
    });
    if (mounted) setState(() => _verticalRevision++);
  }

  Future<String?> _showTextPromptDialog({
    required String title,
    required String labelText,
    required String initialValue,
    required String confirmLabel,
  }) {
    return showDialog<String>(
      context: context,
      builder: (_) => ObsTextPromptDialog(
        title: title,
        labelText: labelText,
        initialValue: initialValue,
        confirmLabel: confirmLabel,
      ),
    );
  }

  Future<void> _promptCreateScene() async {
    await _withDockSuspended(() async {
      if (!_state.pcRemoteMode) {
        final profile = await showDialog<String>(
          context: context,
          builder: (ctx) => SimpleDialog(
            title: const Text('Prepare scene'),
            children: [
              const Padding(
                padding: EdgeInsets.all(16),
                child: Text(
                  '1. Prepare the sources. 2. Configure the destination in Streaming. 3. Check the video and audio before starting. The camera uses 720p30; the current canvas is preserved.',
                ),
              ),
              SimpleDialogOption(
                onPressed: () => Navigator.pop(ctx, 'camera'),
                child: const SizedBox(
                  height: 48,
                  child: Center(child: Text('Create Camera + Microphone')),
                ),
              ),
              SimpleDialogOption(
                onPressed: () => Navigator.pop(ctx, 'screen_camera'),
                child: const SizedBox(
                  height: 48,
                  child: Center(
                    child: Text('Create Screen + Camera + Microphone'),
                  ),
                ),
              ),
              SimpleDialogOption(
                onPressed: () => Navigator.pop(ctx, 'empty'),
                child: const SizedBox(
                  height: 48,
                  child: Center(child: Text('Create empty scene')),
                ),
              ),
              TextButton(
                onPressed: () => Navigator.pop(ctx),
                child: const Text('Cancel'),
              ),
            ],
          ),
        );
        if (profile == null) return;
        if (profile != 'empty') {
          final result = await _bridge.sceneSourceAction({
            'action': 'prepare_mobile_profile',
            'profile': profile,
          });
          await _refreshState();
          _showSnack(
            result['ok'] == true
                ? 'Scene prepared. Check permissions and configure the destination in Streaming.'
                : (result['error'] as String? ?? 'Could not prepare scene'),
            isError: result['ok'] != true,
          );
          return;
        }
      }
      final name = await _showTextPromptDialog(
        title: 'New scene',
        labelText: 'Scene name',
        initialValue: 'Scene ${_state.scenes.length + 1}',
        confirmLabel: 'Create',
      );
      if (name != null && name.isNotEmpty) {
        final res = await _bridge.sceneSourceAction({
          'action': 'create_scene',
          'name': name,
        });
        await _refreshState();
        if (res['ok'] == true) {
          _showSnack('Scene "${res['name'] ?? name}" created');
        } else if (res['error'] is String) {
          _showSnack(res['error'] as String, isError: true);
        }
      }
    });
  }

  Future<void> _promptRenameScene(String currentName) async {
    if (currentName.isEmpty) return;
    await _withDockSuspended(() async {
      final next = await _showTextPromptDialog(
        title: 'Rename scene',
        labelText: 'New name',
        initialValue: currentName,
        confirmLabel: 'Rename',
      );
      if (next != null && next.isNotEmpty && next != currentName) {
        final res = await _bridge.sceneSourceAction({
          'action': 'rename_scene',
          'oldName': currentName,
          'newName': next,
        });
        await _refreshState();
        if (res['ok'] == true) {
          _showSnack('Scene renamed to "$next"');
        } else if (res['error'] is String) {
          _showSnack(res['error'] as String, isError: true);
        }
      }
    });
  }

  Future<void> _confirmDeleteScene(String sceneName) async {
    if (sceneName.isEmpty) return;
    await _withDockSuspended(() async {
      final ok = await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          scrollable: true,
          insetPadding: const EdgeInsets.symmetric(
            horizontal: 20,
            vertical: 12,
          ),
          title: const Text(
            'Delete scene',
            style: TextStyle(fontSize: 15, fontWeight: FontWeight.w800),
          ),
          content: Text('Are you sure you want to delete the scene "$sceneName"?'),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('Cancel'),
            ),
            FilledButton(
              style: FilledButton.styleFrom(backgroundColor: _p.liveRed),
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('Delete'),
            ),
          ],
        ),
      );
      if (ok == true) {
        final res = await _bridge.sceneSourceAction({
          'action': 'delete_scene',
          'name': sceneName,
        });
        await _refreshState();
        if (res['ok'] == true) {
          _showSnack('Scene "$sceneName" deleted');
        } else if (res['error'] is String) {
          _showSnack(res['error'] as String, isError: true);
        }
      }
    });
  }

  Future<void> _openAddSource() async {
    await _withDockSuspended(() async {
      final created = await showAddSourceSheet(
        context: context,
        bridge: _bridge,
        palette: _p,
      );
      await _refreshState();
      if (created != null && created.isNotEmpty && mounted) {
        _showSnack('Source "$created" added');
        await showDynamicPropertiesSheet(
          context: context,
          bridge: _bridge,
          palette: _p,
          sourceName: created,
        );
        await _refreshState();
      }
    });
  }

  Future<void> _openFullSettingsDialog() async {
    await _withDockSuspended(() async {
      final cfg = await _bridge.getSettings();
      if (!mounted) return;
      await Navigator.of(context).push(
        MaterialPageRoute<void>(
          fullscreenDialog: true,
          builder: (_) => ObsSettingsScreen(
            bridge: _bridge,
            palette: widget.palette,
            initialSettings: cfg,
            initialUiMode: _defaultUiMode,
            state: _state,
            hasDesktopFallback: _hasDesktopFallback,
            onUiModeChanged: (m) => setState(() => _defaultUiMode = m),
            onThemeChanged: widget.onThemeChanged,
            onSwitchDesktop: _confirmAndSwitchToDesktop,
            onOpenSafeLock: _enterSafeLock,
            onOpenPcRemote: _openPcRemoteStudio,
          ),
        ),
      );
      await _refreshState();
    });
  }

  ObsSourceItem? get _selectedSource {
    if (_selectedSourceId == null) return null;
    for (final s in _state.sources) {
      if (s.id == _selectedSourceId) return s;
    }
    return null;
  }

  Widget _buildSelectedTransformBar() {
    final sel = _selectedSource;
    if (sel == null) return const SizedBox.shrink();
    return CanvasTransformToolbar(
      source: sel,
      palette: _p,
      onToggleLock: () async {
        await _bridge.sceneSourceAction({
          'action': 'set_source_locked',
          'id': sel.id,
          'locked': !sel.locked,
        });
        await _refreshState();
      },
      onPreset: (preset) async {
        await _bridge.sceneSourceAction({
          'action': 'transform_preset',
          'id': sel.id,
          'preset': preset,
        });
        await _refreshState();
      },
      onFineTune: () => _withDockSuspended(() async {
        _cropPreviewTexture.value = _state.studioMode
            ? _studioPreviewTextureId
            : _previewTextureId;
        await showTransformEditorSheet(
          context: context,
          bridge: _bridge,
          palette: _p,
          source: sel,
          scene: _state.studioMode ? _state.previewScene : _state.activeScene,
          preview: _state.pcRemoteMode
              ? ValueListenableBuilder<Uint8List?>(
                  valueListenable: _state.studioMode
                      ? _pcPreviewShot
                      : _pcProgramShot,
                  builder: (_, bytes, _) => (bytes == null || bytes.isEmpty)
                      ? const Center(child: Text('OBS PC preview...'))
                      : Center(
                          child: AspectRatio(
                            aspectRatio: _state.baseH > 0
                                ? _state.baseW / _state.baseH
                                : 16 / 9,
                            child: Image.memory(
                              bytes,
                              fit: BoxFit.contain,
                              gaplessPlayback: true,
                              filterQuality: FilterQuality.medium,
                            ),
                          ),
                        ),
                )
              : ValueListenableBuilder<int?>(
                  valueListenable: _cropPreviewTexture,
                  builder: (_, id, _) => id == null
                      ?                       const Center(child: Text('Preview unavailable'))
                      : Center(
                          child: AspectRatio(
                            aspectRatio: _state.baseH > 0
                                ? _state.baseW / _state.baseH
                                : 16 / 9,
                            child: Texture(
                              textureId: id,
                              filterQuality: FilterQuality.medium,
                            ),
                          ),
                        ),
                ),
          onUpdated: _refreshState,
        );
      }),
      onUndo: !_state.canUndo
          ? null
          : () async {
              await _bridge.sceneSourceAction({'action': 'undo_transform'});
              await _refreshState();
            },
      onRedo: !_state.canRedo
          ? null
          : () async {
              await _bridge.sceneSourceAction({'action': 'redo_transform'});
              await _refreshState();
            },
      onClose: () => setState(() => _selectedSourceId = null),
    );
  }

  @override
  Widget build(BuildContext context) {
    final size = MediaQuery.of(context).size;
    final isLandscape = size.width > size.height * 1.15;
    final hasSel = _selectedSource != null;
    if (_tabController.index == 4 || _dockExpanded) {
      _scheduleBrowserDockSync();
    }

    return PopScope(
      canPop: !_safeLockActive,
      child: Stack(
        children: [
          Scaffold(
            resizeToAvoidBottomInset: false,
            bottomNavigationBar: _oneHand && !_dockExpanded && size.height >= 480 && size.width >= 260
                ? _thumbBar() : null,
            body: SafeArea(
              child: _dockExpanded
                  ? Column(
                      children: [
                        _buildTopBar(),
                        if (![
                          'stopped',
                          'active',
                        ].contains(_state.screenCaptureStatus))
                          _buildScreenCaptureBanner(),
                        Expanded(
                          child: Padding(
                            padding: const EdgeInsets.all(8),
                            child: _buildBrowserDocksTab(),
                          ),
                        ),
                      ],
                    )
                  : Column(
                      children: [
                        _buildTopBar(),
                        if (![
                          'stopped',
                          'active',
                        ].contains(_state.screenCaptureStatus))
                          _buildScreenCaptureBanner(),
                        Expanded(
                          child: isLandscape
                              ? Row(
                                  children: [
                                    Expanded(
                                      flex: 11,
                                      child: Padding(
                                        padding: const EdgeInsets.fromLTRB(
                                          10,
                                          6,
                                          6,
                                          10,
                                        ),
                                        child: Column(
                                          children: [
                                            Expanded(
                                              child: _buildPreviewCard(),
                                            ),
                                            if (hasSel) ...[
                                              const SizedBox(height: 5),
                                              _buildSelectedTransformBar(),
                                            ],
                                            const SizedBox(height: 6),
                                            _buildMoscasBar(),
                                            const SizedBox(height: 6),
                                            _buildTransportBar(),
                                          ],
                                        ),
                                      ),
                                    ),
                                    Expanded(
                                      flex: 10,
                                      child: Padding(
                                        padding: const EdgeInsets.fromLTRB(
                                          6,
                                          6,
                                          10,
                                          10,
                                        ),
                                        child: _buildControlDeck(),
                                      ),
                                    ),
                                  ],
                                )
                              : Column(
                                  children: [
                                    Padding(
                                      padding: const EdgeInsets.fromLTRB(
                                        10,
                                        6,
                                        10,
                                        6,
                                      ),
                                      child: _state.baseW > 0 &&
                                              _state.baseH > _state.baseW
                                          ? LayoutBuilder(
                                              builder: (_, constraints) {
                                                final w = constraints.maxWidth;
                                                final maxH = size.height * 0.34;
                                                final h = (w / 1.28)
                                                    .clamp(170.0, maxH < 170.0 ? 170.0 : maxH);
                                                return SizedBox(
                                                  width: w,
                                                  height: h,
                                                  child: _buildPreviewCard(),
                                                );
                                              },
                                            )
                                          : AspectRatio(
                                              aspectRatio: 16 / 9,
                                              child: _buildPreviewCard(),
                                            ),
                                    ),
                                    if (hasSel)
                                      Padding(
                                        padding: const EdgeInsets.fromLTRB(
                                          10,
                                          0,
                                          10,
                                          6,
                                        ),
                                        child: _buildSelectedTransformBar(),
                                      ),
                                    Padding(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 10,
                                      ),
                                      child: _buildMoscasBar(),
                                    ),
                                    const SizedBox(height: 6),
                                    if (!_oneHand || size.height < 640) Padding(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 10,
                                      ),
                                      child: _buildTransportBar(),
                                    ),
                                    const SizedBox(height: 8),
                                    Expanded(
                                      child: Padding(
                                        padding: const EdgeInsets.fromLTRB(
                                          10,
                                          0,
                                          10,
                                          10,
                                        ),
                                        child: _buildControlDeck(),
                                      ),
                                    ),
                                    if (_oneHand && size.height >= 640)
                                      Padding(padding: const EdgeInsets.symmetric(horizontal: 10),
                                          child: _buildTransportBar()),
                                  ],
                                ),
                        ),
                      ],
                    ),
            ),
          ),
          if (_safeLockActive)
            Positioned.fill(
              child: ValueListenableBuilder<ObsStudioState>(
                valueListenable: _statusBarState,
                builder: (_, _, _) => _SafeLiveLockOverlay(
                  state: _state,
                  extraLiveCount: _extraActiveStreams,
                  pausePreview: _safeLockPausePreview,
                  dimScreen: _safeLockDimScreen,
                  onPausePreviewChanged: (v) =>
                      _updateSafeLockOptions(pausePreview: v),
                  onDimScreenChanged: (v) => _updateSafeLockOptions(dimScreen: v),
                  onUnlock: _exitSafeLock,
                ),
              ),
            ),
        ],
      ),
    );
  }

  ObsThemePalette get _p => widget.palette;

  Widget _buildScreenCaptureBanner() => Material(
    color: _p.bgBase,
    child: ListTile(
      dense: true,
      leading: const Icon(Icons.screen_share),
      title: const Text('The Screen source requires authorization'),
      trailing: TextButton(
        onPressed: _state.screenCaptureStatus == 'requesting'
            ? null
            : () async {
                await _bridge.requestScreenCapture();
              },
        child: Text(
          _state.screenCaptureStatus == 'requesting'
              ? 'Waiting for permission'
              : 'Enable screen',
        ),
      ),
    ),
  );

  Widget _buildTopBar() => ValueListenableBuilder<ObsStudioState>(
    valueListenable: _statusBarState,
    builder: (_, _, _) => _buildTopBarContent(),
  );

  Widget _buildTopBarContent() {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: _p.bgBase,
        border: Border(bottom: BorderSide(color: _p.border)),
      ),
      child: Row(
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(4),
            child: Image.asset(
              'assets/obs_logo.png',
              width: 24,
              height: 24,
              fit: BoxFit.contain,
            ),
          ),
          if (MediaQuery.sizeOf(context).width >= 700 ||
              (!_state.streaming && !_state.recording)) ...[
            const SizedBox(width: 7),
            Text(
              'OBS Studio',
              style: TextStyle(
                fontWeight: FontWeight.w700,
                fontSize: 14,
                color: _p.text,
                letterSpacing: 0.1,
              ),
            ),
          ],
          const SizedBox(width: 8),
          if (_state.streaming)
            _statusPill(
              _state.reconnecting
                  ? 'RECONNECTING'
                  : 'LIVE ${_state.streamSec > 0 ? formatDurationHms(_state.streamSec) : ""}'
                        .trim(),
              _p.liveRed,
            ),
          if (_state.recording) ...[
            const SizedBox(width: 5),
            _statusPill(
              'REC ${_state.recSec > 0 ? formatDurationHms(_state.recSec) : ""}'
                  .trim(),
              _p.recAmber,
            ),
          ],
          const SizedBox(width: 8),
          if (_state.connected)
            Expanded(
              child: InkWell(
                borderRadius: BorderRadius.circular(4),
                onTap: () => _withDockSuspended(() async {
                  await showStatsSheet(
                    context: context,
                    palette: _p,
                    stateProvider: () => _state,
                  );
                }),
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    vertical: 4,
                    horizontal: 2,
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      if (_state.streaming) ...[
                        Container(
                          width: 7,
                          height: 7,
                          margin: const EdgeInsets.only(right: 5),
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            color: switch (_streamHealth(_state)) {
                              2 => _p.liveRed,
                              1 => _p.recAmber,
                              _ => const Color(0xFF22C55E),
                            },
                          ),
                        ),
                      ],
                      Flexible(
                        child: Text(
                          '${_state.fps.toStringAsFixed(0)} FPS'
                          '${_state.streaming && _state.streamBitrateKbps > 0 ? " · ${_state.streamBitrateKbps.toStringAsFixed(0)}k" : ""}'
                          '${_state.tempC > 0 ? " · ${_state.tempC.toStringAsFixed(0)}°C" : ""}'
                          '${_state.ramMb > 0 ? " · OBS ${_state.ramMb} MB RAM" : ""}',
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(color: _p.textMuted, fontSize: 11.5),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            )
          else
            const Expanded(
              child: Text(
                'Iniciando libobs...',
                overflow: TextOverflow.ellipsis,
                style: TextStyle(color: Color(0xFFE5AF24), fontSize: 11.5),
              ),
            ),
          Flexible(
            flex: MediaQuery.sizeOf(context).width < 700 ? 2 : 0,
            child: ConstrainedBox(
              constraints: BoxConstraints(
                maxWidth: MediaQuery.sizeOf(context).width * 0.72,
              ),
              child: SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    if (_hasDesktopFallback)
                      OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                          backgroundColor: _p.bgButton,
                          foregroundColor: _p.text,
                          side: BorderSide(color: _p.borderStrong),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(4),
                          ),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 7,
                            vertical: 4,
                          ),
                          minimumSize: const Size(0, 28),
                          tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                        ),
                        onPressed: _confirmAndSwitchToDesktop,
                        icon: Icon(
                          Icons.desktop_windows_rounded,
                          size: 13,
                          color: _p.primaryLight,
                        ),
                        label: Text(
                          MediaQuery.sizeOf(context).width < 420
                              ? 'Qt'
                              : 'Desktop',
                          style: const TextStyle(
                            fontSize: 11,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    const SizedBox(width: 2),
                    IconButton(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.all(4),
                      constraints: const BoxConstraints(
                        minWidth: 32,
                        minHeight: 32,
                      ),
                      tooltip: 'Safe Live Mode (Lock screen)',
                      onPressed: _enterSafeLock,
                      icon: Icon(
                        Icons.lock_outline_rounded,
                        size: 18,
                        color: _p.recAmber,
                      ),
                    ),
                    IconButton(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.all(4),
                      constraints: const BoxConstraints(
                        minWidth: 32,
                        minHeight: 32,
                      ),
                      tooltip: 'Performance and one-handed mode',
                      onPressed: _openMobilePerformance,
                      icon: Icon(Icons.speed, size: 19, color: _p.primaryLight),
                    ),
                    IconButton(
                      tooltip: 'Live Director Deck',
                      onPressed: _openDirectorDeck,
                      icon: Icon(
                        Icons.grid_view_rounded,
                        size: 18,
                        color: _p.primaryLight,
                      ),
                    ),
                    IconButton(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.all(4),
                      constraints: const BoxConstraints(
                        minWidth: 32,
                        minHeight: 32,
                      ),
                      tooltip: _state.pcRemoteMode
                          ? 'Connected to PC OBS (${_state.pcRemoteHost})'
                          : 'Connect to OBS Studio on PC (Scenes, Audio, Filters, and Settings)',
                      onPressed: _openPcRemoteStudio,
                      icon: Icon(
                        Icons.desktop_windows_rounded,
                        size: 18,
                        color: _state.pcRemoteMode ? _p.activeGreen : _p.text,
                      ),
                    ),
                    IconButton(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.all(4),
                      constraints: const BoxConstraints(
                        minWidth: 32,
                        minHeight: 32,
                      ),
                      tooltip: 'Plugins and automation',
                      onPressed: () => _withDockSuspended(() => showMobilePlugins(context,
                        _state.scenes.toList(), _state.audio.map((a) => a.name).toList())),
                      icon: Icon(Icons.extension_outlined, size: 18, color: _p.text),
                    ),
                    IconButton(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.all(4),
                      constraints: const BoxConstraints(minWidth: 32, minHeight: 32),
                      tooltip:
                          'Production Tools (Diagnostics, Replay, ISO, SRT, NDI, HDMI, PTZ)',
                      onPressed: _openProductionTools,
                      icon: Icon(
                        Icons.handyman_rounded,
                        size: 18,
                        color: _p.text,
                      ),
                    ),
                    IconButton(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.all(4),
                      constraints: const BoxConstraints(
                        minWidth: 32,
                        minHeight: 32,
                      ),
                      tooltip: 'Web / WS v5 Remote Control (QR)',
                      onPressed: _bridge.openWebRemoteQr,
                      icon: Icon(
                        Icons.qr_code_2_rounded,
                        size: 18,
                        color: _p.text,
                      ),
                    ),
                    IconButton(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.all(4),
                      constraints: const BoxConstraints(
                        minWidth: 32,
                        minHeight: 32,
                      ),
                      tooltip: 'Settings',
                      onPressed: _openFullSettingsDialog,
                      icon: Icon(
                        Icons.settings_rounded,
                        size: 18,
                        color: _p.text,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _openProductionTools() async {
    await _withDockSuspended(() async {
      await showProductionToolsSheet(
        context: context,
        bridge: _bridge,
        palette: _p,
        sceneSources: _state.sources.map((s) => s.name).toList(),
        onOpenWebRemoteQr: _bridge.openWebRemoteQr,
      );
    });
  }

  Future<void> _openPcRemoteStudio() async {
    await _withDockSuspended(() async {
      final res = await showPcRemoteConnectDialog(
        context: context,
        bridge: _bridge,
        palette: _p,
        state: _state,
      );
      if (res == true) {
        await _refreshState();
        _syncPcShotLoop();
        _showSnack('Connected to OBS Studio on PC');
      } else if (res == false) {
        _pcShotLoopActive = false;
        _pcProgramShot.value = null;
        _pcPreviewShot.value = null;
        await _refreshState();
        unawaited(_ensurePreviewAttached());
        _showSnack('Disconnected from OBS PC · Returned to mobile');
      }
    });
  }

  Future<void> _openDirectorDeck() async {
    await _withDockSuspended(() async {
      await showModalBottomSheet<void>(
        context: context,
        isScrollControlled: true,
        backgroundColor: Colors.transparent,
        builder: (sheetCtx) => StatefulBuilder(
          builder: (ctx, setSheetState) {
            Future<void> runDeckAction(Map<String, dynamic> payload) async {
              await _bridge.executeAction(payload);
              await _refreshState();
              if (ctx.mounted) setSheetState(() {});
            }

            return DirectorDeckSheet(
              palette: _p,
              state: _state,
              onSelectScene: (name) =>
                  runDeckAction({'action': 'switch_scene', 'scene': name}),
              onTransition: () => runDeckAction({'action': 'transition'}),
              onToggleStudioMode: () =>
                  runDeckAction({'action': 'toggle_studio'}),
              onToggleStream: () => runDeckAction({'action': 'toggle_stream'}),
              onToggleRecord: () => runDeckAction({'action': 'toggle_record'}),
              onToggleMute: (name, muted) => runDeckAction({
                'action': 'set_mute',
                'source': name,
                'muted': muted,
              }),
              onOpenWebRemoteQr: _bridge.openWebRemoteQr,
            );
          },
        ),
      );
    });
  }

  Widget _statusPill(String text, Color bg) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(3),
      ),
      child: Text(
        text,
        style: const TextStyle(
          fontSize: 10,
          fontWeight: FontWeight.w800,
          color: Colors.white,
        ),
      ),
    );
  }

  Widget _buildSingleCanvasBox({
    required int? textureId,
    ValueNotifier<Uint8List?>? remoteNotifier,
    required String label,
    required Color badgeColor,
    required Color borderColor,
    required double borderWidth,
    required bool editable,
  }) {
    final double aspect = (_state.baseW > 0 && _state.baseH > 0)
        ? (_state.baseW / _state.baseH)
        : (16 / 9);
    Widget buildPlaceholder() => Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const SizedBox(
            width: 24,
            height: 24,
            child: CircularProgressIndicator(strokeWidth: 2.2),
          ),
          const SizedBox(height: 8),
          Text(
            _state.pcRemoteMode
                ? 'Receiving HD preview from OBS PC...'
                : (_state.connected
                      ? 'Connecting to GPU preview...'
                      : 'Loading the direct libobs engine...'),
            style: TextStyle(color: _p.textMuted, fontSize: 11.5),
          ),
        ],
      ),
    );
    Widget buildAspectLayer(Widget visual) => Center(
      child: AspectRatio(
        aspectRatio: aspect,
        child: Stack(
          fit: StackFit.expand,
          children: [
            visual,
            if (editable)
              CanvasTransformOverlay(
                sources: _state.sources,
                baseW: _state.baseW,
                baseH: _state.baseH,
                selectedId: _selectedSourceId,
                onSelect: (id) => setState(() => _selectedSourceId = id),
                onTransformDelta: (id, dx, dy, sf, save) async {
                  await _bridge.sceneSourceAction({
                    'action': 'transform_delta',
                    'id': id,
                    'dx': dx,
                    'dy': dy,
                    'scaleFactor': sf,
                    'save': save,
                  });
                  if (save) await _refreshState();
                },
                onCameraZoom: (id, zoom, save) async {
                  await _bridge.sceneSourceAction({
                    'action': 'camera_zoom',
                    'id': id,
                    'zoom': zoom,
                    'save': save,
                  });
                  if (save) await _refreshState();
                },
              ),
          ],
        ),
      ),
    );
    return Container(
      decoration: BoxDecoration(
        color: _p.bgPreview,
        borderRadius: BorderRadius.circular(5),
        border: Border.all(color: borderColor, width: borderWidth),
      ),
      clipBehavior: Clip.antiAlias,
      child: Stack(
        fit: StackFit.expand,
        children: [
          if (_state.pcRemoteMode && remoteNotifier != null)
            ValueListenableBuilder<Uint8List?>(
              valueListenable: remoteNotifier,
              builder: (_, bytes, _) {
                if (bytes == null || bytes.isEmpty) {
                  return buildPlaceholder();
                }
                return buildAspectLayer(
                  Image.memory(
                    bytes,
                    fit: BoxFit.contain,
                    gaplessPlayback: true,
                    filterQuality: FilterQuality.medium,
                  ),
                );
              },
            )
          else if (textureId != null)
            buildAspectLayer(
              Texture(
                textureId: textureId,
                filterQuality: FilterQuality.medium,
              ),
            )
          else
            buildPlaceholder(),
          Positioned(
            left: 6,
            top: 5,
            child: IgnorePointer(
              child: Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 7,
                  vertical: 2.5,
                ),
                decoration: BoxDecoration(
                  color: Colors.black.withValues(alpha: 0.72),
                  borderRadius: BorderRadius.circular(3),
                  border: Border.all(color: _p.border),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(Icons.videocam_rounded, size: 12, color: badgeColor),
                    const SizedBox(width: 4),
                    Text(
                      label,
                      style: const TextStyle(
                        fontSize: 10.5,
                        fontWeight: FontWeight.w700,
                        color: Colors.white,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildPreviewCard() {
    if (_state.studioMode) {
      return Row(
        children: [
          Expanded(
            child: _buildSingleCanvasBox(
              textureId: _studioPreviewTextureId ?? _previewTextureId,
              remoteNotifier: _pcPreviewShot,
              label:
                  'PREVIEW · ${_state.previewScene.isNotEmpty ? _state.previewScene : _state.activeScene}',
              badgeColor: _p.primaryLight,
              borderColor: _p.primaryLight,
              borderWidth: 1.5,
              editable: true,
            ),
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 4),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                FilledButton(
                  style: FilledButton.styleFrom(
                    backgroundColor: _p.primary,
                    foregroundColor: Colors.white,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 10,
                    ),
                    minimumSize: const Size(0, 38),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(4),
                    ),
                  ),
                  onPressed: () async {
                    await _bridge.executeAction({'action': 'transition'});
                    await _refreshState();
                  },
                  child: const Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(Icons.compare_arrows_rounded, size: 17),
                      SizedBox(height: 2),
                      Text(
                        'CUT/TR',
                        style: TextStyle(
                          fontSize: 9.5,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          Expanded(
            child: _buildSingleCanvasBox(
              textureId: _previewTextureId,
              remoteNotifier: _pcProgramShot,
              label:
                  'PROGRAM · ${_state.activeScene.isNotEmpty ? _state.activeScene : "Live"}',
              badgeColor: _p.liveRed,
              borderColor: _state.streaming ? _p.liveRed : _p.borderStrong,
              borderWidth: _state.streaming ? 2 : 1,
              editable: false,
            ),
          ),
        ],
      );
    }

    return _buildSingleCanvasBox(
      textureId: _previewTextureId,
      remoteNotifier: _pcProgramShot,
      label: _state.activeScene.isNotEmpty ? _state.activeScene : 'Program',
      badgeColor: _p.primaryLight,
      borderColor: _state.streaming ? _p.liveRed : _p.borderStrong,
      borderWidth: _state.streaming ? 2 : 1,
      editable: true,
    );
  }

  Widget _buildMoscasBar() {
    final slots = _state.bugs.length == 4
        ? _state.bugs
        : List<ObsBugSlot>.generate(
            4,
            (i) => ObsBugSlot(
              index: i,
              assigned: false,
              visible: false,
              label: 'Unassigned',
              uuid: '',
              sourceName: '',
              filePath: '',
              isVideo: false,
              x: 86,
              y: 12,
              width: 20,
              height: 20,
            ),
          );
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: _p.bgBase,
        borderRadius: BorderRadius.circular(4),
        border: Border.all(color: _p.border),
      ),
      child: Row(
        children: [
          Text(
            'Overlays',
            style: TextStyle(
              fontSize: 11.5,
              fontWeight: FontWeight.w700,
              color: _p.textMuted,
            ),
          ),
          const SizedBox(width: 6),
          for (final slot in slots) ...[
            GestureDetector(
              onLongPress: _state.connected
                  ? () => _openBugConfigSheet(slot)
                  : null,
              child: InkWell(
                borderRadius: BorderRadius.circular(4),
                onTap: !_state.connected
                    ? null
                    : () async {
                        if (!slot.assigned) {
                          await _openBugConfigSheet(slot);
                          return;
                        }
                        final res = await _bridge.executeAction({
                          'action': 'toggle_bug',
                          'index': slot.index,
                        });
                        await _refreshState();
                        if (!res.ok && res.error.isNotEmpty) {
                          _showSnack(res.error, isError: true);
                        }
                      },
                child: AnimatedContainer(
                  duration: const Duration(milliseconds: 120),
                  margin: const EdgeInsets.symmetric(horizontal: 2),
                  width: 30,
                  height: 28,
                  decoration: BoxDecoration(
                    color: slot.visible
                        ? _p.activeGreen
                        : (slot.assigned ? _p.bgButton : _p.bgWindow),
                    borderRadius: BorderRadius.circular(4),
                    border: Border.all(
                      color: slot.visible
                          ? const Color(0xFF37D247)
                          : (slot.assigned ? _p.borderStrong : _p.border),
                    ),
                  ),
                  child: Center(
                    child: Text(
                      '${slot.index + 1}',
                      style: TextStyle(
                        fontSize: 11.5,
                        fontWeight: FontWeight.w800,
                        color: slot.visible
                            ? Colors.white
                            : (slot.assigned ? _p.text : _p.textMuted),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
          const SizedBox(width: 8),
          Container(width: 1, height: 22, color: _p.border),
          const SizedBox(width: 8),
          Expanded(
            child: InkWell(
              borderRadius: BorderRadius.circular(4),
              onTap: _state.connected ? _openTransitionsSheet : null,
              child: Container(
                height: 28,
                padding: const EdgeInsets.symmetric(horizontal: 8),
                decoration: BoxDecoration(
                  color: _p.bgButton,
                  borderRadius: BorderRadius.circular(4),
                  border: Border.all(color: _p.borderStrong),
                ),
                child: Row(
                  children: [
                    Icon(
                      Icons.auto_awesome_motion_rounded,
                      size: 14,
                      color: _p.primaryLight,
                    ),
                    const SizedBox(width: 5),
                    Expanded(
                      child: Text(
                        _state.transitionId == 'cut_transition'
                            ? _state.transitionName
                            : '${_state.transitionName} · ${_state.transitionDuration}ms',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          fontSize: 11.5,
                          fontWeight: FontWeight.w700,
                          color: _p.text,
                        ),
                      ),
                    ),
                    Icon(
                      Icons.arrow_drop_down_rounded,
                      size: 18,
                      color: _p.textMuted,
                    ),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _openTransitionsSheet() async {
    await _withDockSuspended(() async {
      String selectedId = _state.transitionId;
      double duration = _state.transitionDuration.toDouble().clamp(50, 3000);
      String stingerPath = _state.stingerPath;
      double stingerPoint = _state.stingerPointMs.toDouble().clamp(0, 5000);

      await showModalBottomSheet<void>(
        context: context,
        isScrollControlled: true,
        backgroundColor: _p.bgBase,
        shape: RoundedRectangleBorder(
          borderRadius: const BorderRadius.vertical(top: Radius.circular(8)),
          side: BorderSide(color: _p.borderStrong),
        ),
        builder: (ctx) {
          return StatefulBuilder(
            builder: (ctx, setSheet) {
              final stingerName = stingerPath.isNotEmpty
                  ? stingerPath.split('/').last
                  : 'No Stinger video selected';
              final mq = MediaQuery.of(ctx);
              final kb = mq.viewInsets.bottom;
              final maxH = (mq.size.height - kb - mq.viewPadding.top - 16)
                  .clamp(120.0, mq.size.height * 0.88);
              return Padding(
                padding: EdgeInsets.only(bottom: kb),
                child: SafeArea(
                  top: false,
                  child: ConstrainedBox(
                    constraints: BoxConstraints(maxHeight: maxH),
                    child: SingleChildScrollView(
                      padding: const EdgeInsets.fromLTRB(16, 14, 16, 16),
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Icon(
                                Icons.auto_awesome_motion_rounded,
                                color: _p.primaryLight,
                                size: 20,
                              ),
                              const SizedBox(width: 8),
                              Text(
                                'Scene transitions',
                                style: TextStyle(
                                  fontSize: 15.5,
                                  fontWeight: FontWeight.w800,
                                  color: _p.text,
                                ),
                              ),
                              const Spacer(),
                              IconButton(
                                visualDensity: VisualDensity.compact,
                                onPressed: () => Navigator.pop(ctx),
                                icon: Icon(
                                  Icons.close_rounded,
                                  color: _p.textMuted,
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 10),
                          Wrap(
                            spacing: 6,
                            runSpacing: 6,
                            children: [
                              for (final tr in kObsTransitions)
                                InkWell(
                                  borderRadius: BorderRadius.circular(4),
                                  onTap: () =>
                                      setSheet(() => selectedId = tr.id),
                                  child: Container(
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 10,
                                      vertical: 8,
                                    ),
                                    decoration: BoxDecoration(
                                      color: selectedId == tr.id
                                          ? _p.primary
                                          : _p.bgButton,
                                      borderRadius: BorderRadius.circular(4),
                                      border: Border.all(
                                        color: selectedId == tr.id
                                            ? _p.primaryLight
                                            : _p.borderStrong,
                                      ),
                                    ),
                                    child: Row(
                                      mainAxisSize: MainAxisSize.min,
                                      children: [
                                        Icon(
                                          tr.icon,
                                          size: 15,
                                          color: selectedId == tr.id
                                              ? Colors.white
                                              : _p.textMuted,
                                        ),
                                        const SizedBox(width: 6),
                                        Text(
                                          tr.label,
                                          style: TextStyle(
                                            fontSize: 12,
                                            fontWeight: FontWeight.w700,
                                            color: selectedId == tr.id
                                                ? Colors.white
                                                : _p.text,
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                            ],
                          ),
                          if (selectedId == 'obs_stinger_transition') ...[
                            const SizedBox(height: 14),
                            Text(
                              'Stinger video file (MP4 / WebM / MOV)',
                              style: TextStyle(
                                fontSize: 12,
                                fontWeight: FontWeight.w700,
                                color: _p.textMuted,
                              ),
                            ),
                            const SizedBox(height: 6),
                            SizedBox(
                              width: double.infinity,
                              child: OutlinedButton.icon(
                                onPressed: () async {
                                  final picked = await _bridge.pickBugMedia();
                                  if (picked != null) {
                                    setSheet(() => stingerPath = picked.path);
                                  }
                                },
                                icon: const Icon(Icons.movie_rounded, size: 17),
                                label: Text(
                                  stingerPath.isNotEmpty
                                      ? 'Video: $stingerName (Change…)'
                                      : 'Select Stinger video…',
                                  overflow: TextOverflow.ellipsis,
                                ),
                              ),
                            ),
                            const SizedBox(height: 8),
                            Row(
                              children: [
                                Text(
                                  'Transition point: ${stingerPoint.round()} ms',
                                  style: TextStyle(
                                    fontSize: 12,
                                    color: _p.text,
                                  ),
                                ),
                              ],
                            ),
                            Slider(
                              value: stingerPoint,
                              min: 0,
                              max: 5000,
                              divisions: 100,
                              onChanged: (v) =>
                                  setSheet(() => stingerPoint = v),
                            ),
                          ],
                          if (selectedId != 'cut_transition' &&
                              selectedId != 'obs_stinger_transition') ...[
                            const SizedBox(height: 14),
                            Row(
                              children: [
                                Text(
                                  'Duration: ${duration.round()} ms',
                                  style: TextStyle(
                                    fontSize: 12.5,
                                    fontWeight: FontWeight.w700,
                                    color: _p.text,
                                  ),
                                ),
                                const Spacer(),
                                for (final preset in [150, 300, 500, 800, 1200])
                                  Padding(
                                    padding: const EdgeInsets.only(left: 4),
                                    child: InkWell(
                                      borderRadius: BorderRadius.circular(3),
                                      onTap: () => setSheet(
                                        () => duration = preset.toDouble(),
                                      ),
                                      child: Container(
                                        padding: const EdgeInsets.symmetric(
                                          horizontal: 7,
                                          vertical: 3,
                                        ),
                                        decoration: BoxDecoration(
                                          color: duration.round() == preset
                                              ? _p.primary
                                              : _p.bgButton,
                                          borderRadius: BorderRadius.circular(
                                            3,
                                          ),
                                          border: Border.all(
                                            color: _p.borderStrong,
                                          ),
                                        ),
                                        child: Text(
                                          '$preset',
                                          style: TextStyle(
                                            fontSize: 11,
                                            fontWeight: FontWeight.w700,
                                            color: duration.round() == preset
                                                ? Colors.white
                                                : _p.textMuted,
                                          ),
                                        ),
                                      ),
                                    ),
                                  ),
                              ],
                            ),
                            Slider(
                              value: duration,
                              min: 50,
                              max: 3000,
                              divisions: 59,
                              onChanged: (v) => setSheet(() => duration = v),
                            ),
                          ],
                          const SizedBox(height: 12),
                          SizedBox(
                            width: double.infinity,
                            child: FilledButton.icon(
                              onPressed: () async {
                                final payload = <String, dynamic>{
                                  'action': 'set_transition',
                                  'id': selectedId,
                                  'duration': duration.round(),
                                };
                                if (selectedId == 'obs_stinger_transition') {
                                  payload['stingerPath'] = stingerPath;
                                  payload['stingerPointMs'] = stingerPoint
                                      .round();
                                }
                                final res = await _bridge.executeAction(
                                  payload,
                                );
                                if (ctx.mounted) Navigator.pop(ctx);
                                await _refreshState();
                                if (res.ok) {
                                  _showSnack(
                                    'Active transition: ${_state.transitionName}',
                                  );
                                } else if (res.error.isNotEmpty) {
                                  _showSnack(res.error, isError: true);
                                }
                              },
                              icon: const Icon(Icons.check_rounded, size: 18),
                              label: const Text('Apply transition'),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              );
            },
          );
        },
      );
    });
  }

  Future<void> _openBugConfigSheet(ObsBugSlot slot) async {
    await _withDockSuspended(() async {
      await _openBugConfigSheetInner(slot);
    });
  }

  Future<void> _openBugConfigSheetInner(ObsBugSlot slot) async {
    String selectedUuid = slot.uuid;
    String selectedSourceName = slot.sourceName;
    String selectedFilePath = slot.filePath;
    bool selectedIsVideo = slot.isVideo;
    double x = slot.x.toDouble();
    double y = slot.y.toDouble();
    double w = slot.width.toDouble();
    double h = slot.height.toDouble();
    bool visible = slot.assigned ? slot.visible : true;
    final sources = _state.allVideoSources;

    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      backgroundColor: _p.bgBase,
      shape: RoundedRectangleBorder(
        borderRadius: const BorderRadius.vertical(top: Radius.circular(8)),
        side: BorderSide(color: _p.borderStrong),
      ),
      builder: (ctx) {
        return StatefulBuilder(
          builder: (ctx, setSheet) {
            final fileLabel = selectedFilePath.isNotEmpty
                ? selectedFilePath.split('/').last
                : 'No file selected';
            final mq = MediaQuery.of(ctx);
            final kb = mq.viewInsets.bottom;
            final maxH = (mq.size.height - kb - mq.viewPadding.top - 16).clamp(
              120.0,
              mq.size.height * 0.9,
            );
            return Padding(
              padding: EdgeInsets.only(bottom: kb),
              child: SafeArea(
                top: false,
                child: ConstrainedBox(
                  constraints: BoxConstraints(maxHeight: maxH),
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.fromLTRB(18, 14, 18, 18),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            const Icon(
                              Icons.layers_rounded,
                              color: Color(0xFF38BDF8),
                            ),
                            const SizedBox(width: 8),
                            Text(
                              'Global overlay ${slot.index + 1}',
                              style: const TextStyle(
                                fontSize: 17,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                            const Spacer(),
                            if (slot.assigned)
                              TextButton.icon(
                                onPressed: () async {
                                  await _bridge.executeAction({
                                    'action': 'configure_bug',
                                    'index': slot.index,
                                    'clear': true,
                                  });
                                  if (ctx.mounted) Navigator.pop(ctx);
                                  await _refreshState();
                                  _showSnack(
                                    'Overlay ${slot.index + 1} cleared',
                                  );
                                },
                                icon: const Icon(
                                  Icons.delete_outline_rounded,
                                  size: 17,
                                  color: Color(0xFFEF4444),
                                ),
                                label: const Text(
                                  'Remove',
                                  style: TextStyle(color: Color(0xFFEF4444)),
                                ),
                              ),
                            IconButton(
                              onPressed: () => Navigator.pop(ctx),
                              icon: const Icon(Icons.close_rounded),
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        const Text(
                          'Existing OBS source',
                          style: TextStyle(
                            fontSize: 12,
                            fontWeight: FontWeight.w700,
                            color: Color(0xFF94A3B8),
                          ),
                        ),
                        const SizedBox(height: 6),
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: [
                            for (final src in sources)
                              ChoiceChip(
                                label: Text(
                                  src.name,
                                  style: const TextStyle(fontSize: 12),
                                ),
                                selected:
                                    selectedFilePath.isEmpty &&
                                    ((selectedUuid.isNotEmpty &&
                                            selectedUuid == src.uuid) ||
                                        (selectedSourceName.isNotEmpty &&
                                            selectedSourceName == src.name)),
                                onSelected: (_) => setSheet(() {
                                  selectedUuid = src.uuid;
                                  selectedSourceName = src.name;
                                  selectedFilePath = '';
                                  selectedIsVideo = false;
                                }),
                              ),
                          ],
                        ),
                        const SizedBox(height: 12),
                        OutlinedButton.icon(
                          onPressed: () async {
                            final picked = await _bridge.pickBugMedia();
                            if (picked != null) {
                              setSheet(() {
                                selectedFilePath = picked.path;
                                selectedIsVideo = picked.isVideo;
                                selectedUuid = '';
                                selectedSourceName = '';
                              });
                            }
                          },
                          icon: const Icon(Icons.image_rounded, size: 18),
                          label: Text(
                            selectedFilePath.isNotEmpty
                                ? 'File: $fileLabel (Change…)'
                                : 'Load image or video (PNG / MP4)…',
                          ),
                        ),
                        const SizedBox(height: 12),
                        SwitchListTile(
                          dense: true,
                          contentPadding: EdgeInsets.zero,
                          title: const Text(
                            'Visible in Program',
                            style: TextStyle(fontSize: 13),
                          ),
                          value: visible,
                          onChanged: (v) => setSheet(() => visible = v),
                        ),
                        _bugSlider(
                          'Center X',
                          x,
                          0,
                          100,
                          (v) => setSheet(() => x = v),
                        ),
                        _bugSlider(
                          'Center Y',
                          y,
                          0,
                          100,
                          (v) => setSheet(() => y = v),
                        ),
                        _bugSlider(
                          'Width',
                          w,
                          1,
                          100,
                          (v) => setSheet(() => w = v),
                        ),
                        _bugSlider(
                          'Height',
                          h,
                          1,
                          100,
                          (v) => setSheet(() => h = v),
                        ),
                        const SizedBox(height: 12),
                        SizedBox(
                          width: double.infinity,
                          child: FilledButton.icon(
                            onPressed: () async {
                              final payload = <String, dynamic>{
                                'action': 'configure_bug',
                                'index': slot.index,
                                'x': x.round(),
                                'y': y.round(),
                                'width': w.round(),
                                'height': h.round(),
                                'visible': visible,
                              };
                              if (selectedFilePath.isNotEmpty) {
                                payload['filePath'] = selectedFilePath;
                                payload['isVideo'] = selectedIsVideo;
                              } else if (selectedUuid.isNotEmpty ||
                                  selectedSourceName.isNotEmpty) {
                                payload['uuid'] = selectedUuid;
                                payload['sourceName'] = selectedSourceName;
                              }
                              final res = await _bridge.executeAction(payload);
                              if (ctx.mounted) Navigator.pop(ctx);
                              await _refreshState();
                              if (res.ok) {
                                _showSnack(
                                  'Overlay ${slot.index + 1} saved (synced with Desktop)',
                                );
                              } else if (res.error.isNotEmpty) {
                                _showSnack(res.error, isError: true);
                              }
                            },
                            icon: const Icon(Icons.check_rounded),
                            label: const Text('Save overlay'),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            );
          },
        );
      },
    );
  }

  Widget _bugSlider(
    String label,
    double value,
    double min,
    double max,
    ValueChanged<double> onChanged,
  ) {
    return Row(
      children: [
        SizedBox(
          width: 72,
          child: Text(
            '$label ${value.round()}%',
            style: const TextStyle(fontSize: 12, color: Color(0xFFCBD5E1)),
          ),
        ),
        Expanded(
          child: Slider(
            value: value.clamp(min, max),
            min: min,
            max: max,
            onChanged: onChanged,
          ),
        ),
      ],
    );
  }

  Widget _buildTransportBar() {
    final plat = presetForId(_state.platform);
    final totalLive = (_state.streaming ? 1 : 0) + _extraActiveStreams;
    final anyLive = totalLive > 0;
    return Row(
      children: [
        Expanded(
          child: FilledButton.icon(
            style: FilledButton.styleFrom(
              backgroundColor: anyLive ? _p.liveRed : _p.bgButton,
              foregroundColor: anyLive ? Colors.white : _p.text,
              side: BorderSide(
                color: anyLive ? const Color(0xFFE85E75) : _p.borderStrong,
              ),
              padding: const EdgeInsets.symmetric(vertical: 10),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(5),
              ),
            ),
            onPressed: _state.connected ? _handleLiveButtonTap : null,
            icon: Icon(
              anyLive ? Icons.sensors_rounded : Icons.sensors_rounded,
              size: 17,
              color: anyLive ? Colors.white : plat.accent,
            ),
            label: Text(
              anyLive
                  ? (totalLive > 1 ? 'LIVE ($totalLive)' : 'LIVE')
                  : 'Start streaming',
              style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 12),
            ),
          ),
        ),
        const SizedBox(width: 6),
        Expanded(
          child: FilledButton.icon(
            style: FilledButton.styleFrom(
              backgroundColor: _state.recording ? _p.recAmber : _p.bgButton,
              foregroundColor: _state.recording ? Colors.white : _p.text,
              side: BorderSide(
                color: _state.recording
                    ? const Color(0xFFE5AF24)
                    : _p.borderStrong,
              ),
              padding: const EdgeInsets.symmetric(vertical: 10),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(5),
              ),
            ),
            onPressed: _state.connected
                ? () async {
                    final res = await _bridge.executeAction({
                      'action': 'toggle_record',
                    });
                    await _refreshState();
                    if (!res.ok && res.error.isNotEmpty) {
                      _showSnack(res.error, isError: true);
                    }
                  }
                : null,
            icon: Icon(
              _state.recording
                  ? Icons.stop_rounded
                  : Icons.fiber_manual_record_rounded,
              size: 16,
              color: _state.recording ? Colors.white : _p.liveRed,
            ),
            label: Text(
              _state.recording ? 'Stop recording' : 'Start recording',
              style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 12),
            ),
          ),
        ),
        const SizedBox(width: 6),
        IconButton.filledTonal(
          style: IconButton.styleFrom(
            backgroundColor: _state.replayActive ? _p.activeGreen : _p.bgButton,
            foregroundColor: _state.replayActive ? Colors.white : _p.text,
            side: BorderSide(
              color: _state.replayActive
                  ? const Color(0xFF37D247)
                  : _p.borderStrong,
            ),
            minimumSize: const Size(40, 40),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(5),
            ),
          ),
          tooltip: _state.replayActive
              ? 'Stop Replay Buffer'
              : 'Start Replay Buffer (30s)',
          onPressed: _state.connected
              ? () async {
                  final res = await _bridge.executeAction({
                    'action': 'toggle_replay',
                  });
                  await _refreshState();
                  if (!res.ok && res.error.isNotEmpty) {
                    _showSnack(res.error, isError: true);
                  } else {
                    _showSnack(
                      _state.replayActive
                          ? 'Replay Buffer (30s) active'
                          : 'Buffer stopped',
                    );
                  }
                }
              : null,
          icon: const Icon(Icons.replay_30_rounded, size: 19),
        ),
        if (_state.replayActive) ...[
          const SizedBox(width: 4),
          IconButton.filledTonal(
            style: IconButton.styleFrom(
              backgroundColor: _p.primary,
              foregroundColor: Colors.white,
              side: BorderSide(color: _p.primaryLight),
              minimumSize: const Size(40, 40),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(5),
              ),
            ),
            tooltip: 'Save instant replay clip (30s)',
            onPressed: () async {
              final res = await _bridge.executeAction({
                'action': 'save_replay',
              });
              if (res.ok) {
                _showSnack('Replay clip saved as MP4');
              } else {
                _showSnack(
                  res.error.isNotEmpty ? res.error : 'Could not save clip',
                  isError: true,
                );
              }
            },
            icon: const Icon(Icons.save_alt_rounded, size: 19),
          ),
        ],
        const SizedBox(width: 6),
        IconButton.filledTonal(
          style: IconButton.styleFrom(
            backgroundColor: _state.studioMode ? _p.primary : _p.bgButton,
            foregroundColor: _state.studioMode ? Colors.white : _p.text,
            side: BorderSide(
              color: _state.studioMode ? _p.primaryLight : _p.borderStrong,
            ),
            minimumSize: const Size(40, 40),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(5),
            ),
          ),
          tooltip: 'Studio Mode (dual view)',
          onPressed: _state.connected
              ? () async {
                  await _bridge.executeAction({'action': 'toggle_studio'});
                  await _refreshState();
                }
              : null,
          icon: const Icon(Icons.view_column_rounded, size: 19),
        ),
      ],
    );
  }

  Widget _buildControlDeck() {
    return Container(
      decoration: BoxDecoration(
        color: _p.bgBase,
        borderRadius: BorderRadius.circular(5),
        border: Border.all(color: _p.borderStrong),
      ),
      child: Column(
        children: [
          Container(
            decoration: BoxDecoration(
              color: _p.bgWindow,
              border: Border(bottom: BorderSide(color: _p.border)),
            ),
            child: TabBar(
              controller: _tabController,
              isScrollable: true,
              tabAlignment: TabAlignment.start,
              indicatorColor: _p.primaryLight,
              indicatorWeight: 2.5,
              labelColor: _p.text,
              unselectedLabelColor: _p.textMuted,
              labelStyle: const TextStyle(
                fontSize: 11.5,
                fontWeight: FontWeight.w700,
              ),
              tabs: const [
                Tab(
                  height: 44,
                  icon: Icon(Icons.grid_view_rounded, size: 16),
                  text: 'Scenes',
                ),
                Tab(
                  height: 44,
                  icon: Icon(Icons.layers_rounded, size: 16),
                  text: 'Sources',
                ),
                Tab(
                  height: 44,
                  icon: Icon(Icons.graphic_eq_rounded, size: 16),
                  text: 'Audio',
                ),
                Tab(
                  height: 44,
                  icon: Icon(Icons.face_retouching_natural_rounded, size: 16),
                  text: 'VTuber',
                ),
                Tab(
                  height: 44,
                  icon: Icon(Icons.language_rounded, size: 16),
                  text: 'Panels',
                ),
                Tab(
                  height: 44,
                  icon: Icon(Icons.auto_awesome_motion_rounded, size: 16),
                  text: 'Graphics',
                ),
                Tab(
                  height: 44,
                  icon: Icon(Icons.stay_current_portrait_rounded, size: 16),
                  text: 'Vertical',
                ),
              ],
            ),
          ),
          Expanded(
            child: TabBarView(
              controller: _tabController,
              physics: const NeverScrollableScrollPhysics(),
              children: [
                _buildScenesTab(),
                _buildSourcesTab(),
                _buildAudioTab(),
                _buildVtuberTab(),
                _buildBrowserDocksTab(),
                LiveGraphicsPanel(palette: _p),
                VerticalOutputPanel(
                  bridge: _bridge,
                  palette: _p,
                  openEditor: _openVerticalEditor,
                  program: _state.activeScene,
                  scenes: _state.scenes,
                  revision: _verticalRevision,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildScenesTab() {
    final currentTarget = (_state.studioMode && _state.previewScene.isNotEmpty)
        ? _state.previewScene
        : _state.activeScene;
    return Column(
      children: [
        Expanded(
          child: _state.scenes.isEmpty
              ? Center(
                  child: Text(
                    'Loading scene collection...',
                    style: TextStyle(color: _p.textMuted),
                  ),
                )
              : GridView.builder(
                  padding: const EdgeInsets.all(8),
                  gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                    maxCrossAxisExtent: 170,
                    childAspectRatio: 2.45,
                    crossAxisSpacing: 6,
                    mainAxisSpacing: 6,
                  ),
                  itemCount: _state.scenes.length,
                  itemBuilder: (ctx, i) {
                    final name = _state.scenes[i];
                    final isActive =
                        name == _state.activeScene ||
                        (_state.studioMode && name == _state.previewScene);
                    return Material(
                      color: isActive ? _p.primary : _p.bgButton,
                      borderRadius: BorderRadius.circular(4),
                      child: InkWell(
                        borderRadius: BorderRadius.circular(4),
                        onTap: () async {
                          await _bridge.executeAction({
                            'action': 'switch_scene',
                            'scene': name,
                          });
                          await _refreshState();
                        },
                        onLongPress: () => _promptRenameScene(name),
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 9,
                            vertical: 6,
                          ),
                          decoration: BoxDecoration(
                            borderRadius: BorderRadius.circular(4),
                            border: Border.all(
                              color: isActive
                                  ? _p.primaryLight
                                  : _p.borderStrong,
                              width: isActive ? 1.5 : 1,
                            ),
                          ),
                          child: Row(
                            children: [
                              Icon(
                                isActive
                                    ? Icons.play_arrow_rounded
                                    : Icons.video_label_rounded,
                                size: 16,
                                color: isActive ? Colors.white : _p.textMuted,
                              ),
                              const SizedBox(width: 6),
                              Expanded(
                                child: Text(
                                  name,
                                  maxLines: 2,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    fontSize: 12,
                                    fontWeight: isActive
                                        ? FontWeight.w700
                                        : FontWeight.w600,
                                    color: isActive ? Colors.white : _p.text,
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    );
                  },
                ),
        ),
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
          decoration: BoxDecoration(
            color: _p.bgWindow,
            border: Border(top: BorderSide(color: _p.border)),
          ),
          child: Row(
            children: [
              OutlinedButton.icon(
                style: OutlinedButton.styleFrom(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 9,
                    vertical: 4,
                  ),
                  minimumSize: const Size(0, 30),
                ),
                onPressed: _state.connected ? _promptCreateScene : null,
                icon: Icon(Icons.add_rounded, size: 16, color: _p.primaryLight),
                label: const Text('Scene', style: TextStyle(fontSize: 11.5)),
              ),
              const SizedBox(width: 6),
              IconButton(
                visualDensity: VisualDensity.compact,
                tooltip: 'Rename current scene',
                onPressed: _state.connected && currentTarget.isNotEmpty
                    ? () => _promptRenameScene(currentTarget)
                    : null,
                icon: Icon(
                  Icons.drive_file_rename_outline_rounded,
                  size: 18,
                  color: _p.textMuted,
                ),
              ),
              IconButton(
                visualDensity: VisualDensity.compact,
                tooltip: 'Delete current scene',
                onPressed:
                    _state.connected &&
                        _state.scenes.length > 1 &&
                        currentTarget.isNotEmpty
                    ? () => _confirmDeleteScene(currentTarget)
                    : null,
                icon: Icon(
                  Icons.delete_outline_rounded,
                  size: 18,
                  color: _p.liveRed,
                ),
              ),
              const Spacer(),
              OutlinedButton.icon(
                style: OutlinedButton.styleFrom(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 4,
                  ),
                  minimumSize: const Size(0, 30),
                ),
                onPressed: _state.connected
                    ? () => _withDockSuspended(() async {
                        await showCollectionsSheet(
                          context: context,
                          bridge: _bridge,
                          palette: _p,
                          onSwitched: _refreshState,
                          onSnack: _showSnack,
                        );
                      })
                    : null,
                icon: Icon(
                  Icons.folder_special_rounded,
                  size: 15,
                  color: _p.primaryLight,
                ),
                label: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 110),
                  child: Text(
                    _state.sceneCollection.isNotEmpty
                        ? _state.sceneCollection
                        : 'Collection',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(fontSize: 11),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }

  Widget _buildSourcesTab() {
    return Column(
      children: [
        Expanded(
          child: _state.sources.isEmpty
              ? Center(
                  child: Text(
                    'There are no sources in this scene',
                    style: TextStyle(color: _p.textMuted),
                  ),
                )
              : ListView.separated(
                  padding: const EdgeInsets.all(8),
                  itemCount: _state.sources.length,
                  separatorBuilder: (_, _) => const SizedBox(height: 4),
                  itemBuilder: (ctx, i) {
                    // Engine enumeration is bottom-to-top; present the layer
                    // stack top-to-bottom, matching Qt and Compose.
                    final src = _state.sources[_state.sources.length - 1 - i];
                    final isSelected = src.id == _selectedSourceId;
                    return Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 6,
                        vertical: 3,
                      ),
                      decoration: BoxDecoration(
                        color: isSelected
                            ? _p.primary.withValues(alpha: 0.22)
                            : _p.bgButton,
                        borderRadius: BorderRadius.circular(4),
                        border: Border.all(
                          color: isSelected
                              ? _p.liveRed
                              : (src.visible ? _p.borderStrong : _p.border),
                          width: isSelected ? 1.5 : 1,
                        ),
                      ),
                      child: Row(
                        children: [
                          IconButton(
                            visualDensity: VisualDensity.compact,
                            tooltip: src.visible ? 'Hide' : 'Show',
                            onPressed: () async {
                              await _bridge.executeAction({
                                'action': 'set_source_visible',
                                'id': src.id,
                                'visible': !src.visible,
                              });
                              await _refreshState();
                            },
                            icon: Icon(
                              src.visible
                                  ? Icons.visibility_rounded
                                  : Icons.visibility_off_rounded,
                              size: 18,
                              color: src.visible
                                  ? _p.primaryLight
                                  : _p.textMuted,
                            ),
                          ),
                          Expanded(
                            child: InkWell(
                              onTap: () {
                                setState(() {
                                  _selectedSourceId = isSelected
                                      ? null
                                      : src.id;
                                });
                              },
                              onDoubleTap: () => _withDockSuspended(() async {
                                await showDynamicPropertiesSheet(
                                  context: context,
                                  bridge: _bridge,
                                  palette: _p,
                                  sourceName: src.name,
                                );
                                await _refreshState();
                              }),
                              child: Padding(
                                padding: const EdgeInsets.symmetric(
                                  vertical: 6,
                                ),
                                child: Text(
                                  src.name,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    fontSize: 12.5,
                                    fontWeight: isSelected
                                        ? FontWeight.w800
                                        : FontWeight.w600,
                                    color: src.visible ? _p.text : _p.textMuted,
                                  ),
                                ),
                              ),
                            ),
                          ),
                          IconButton(
                            visualDensity: VisualDensity.compact,
                            tooltip: src.locked
                                ? 'Unlock position'
                                : 'Lock position',
                            onPressed: () async {
                              await _bridge.sceneSourceAction({
                                'action': 'set_source_locked',
                                'id': src.id,
                                'locked': !src.locked,
                              });
                              await _refreshState();
                            },
                            icon: Icon(
                              src.locked
                                  ? Icons.lock_rounded
                                  : Icons.lock_open_rounded,
                              size: 16,
                              color: src.locked
                                  ? const Color(0xFFF59E0B)
                                  : _p.textMuted,
                            ),
                          ),
                          IconButton(
                            visualDensity: VisualDensity.compact,
                            tooltip: 'Properties',
                            onPressed: () => _withDockSuspended(() async {
                              await showDynamicPropertiesSheet(
                                context: context,
                                bridge: _bridge,
                                palette: _p,
                                sourceName: src.name,
                              );
                              await _refreshState();
                            }),
                            icon: Icon(
                              Icons.tune_rounded,
                              size: 17,
                              color: _p.text,
                            ),
                          ),
                          IconButton(
                            visualDensity: VisualDensity.compact,
                            tooltip: 'Filters',
                            onPressed: () => _withDockSuspended(() async {
                              await showSourceFiltersSheet(
                                context: context,
                                bridge: _bridge,
                                palette: _p,
                                sourceName: src.name,
                              );
                              await _refreshState();
                            }),
                            icon: Icon(
                              Icons.auto_fix_high_rounded,
                              size: 17,
                              color: _p.primaryLight,
                            ),
                          ),
                          PopupMenuButton<String>(
                            padding: EdgeInsets.zero,
                            icon: Icon(
                              Icons.more_vert_rounded,
                              size: 18,
                              color: _p.textMuted,
                            ),
                            onSelected: (cmd) async {
                              if (cmd == 'up' || cmd == 'down') {
                                await _bridge.sceneSourceAction({
                                  'action': 'move_source_order',
                                  'id': src.id,
                                  'direction': cmd,
                                });
                              } else if (cmd == 'fit') {
                                await _bridge.sceneSourceAction({
                                  'action': 'fit_source',
                                  'id': src.id,
                                });
                              } else if (cmd == 'remove') {
                                await _bridge.sceneSourceAction({
                                  'action': 'remove_source',
                                  'id': src.id,
                                });
                              }
                              await _refreshState();
                            },
                            itemBuilder: (_) => const [
                              PopupMenuItem(
                                value: 'up',
                                child: Text('Move layer up'),
                              ),
                              PopupMenuItem(
                                value: 'down',
                                child: Text('Move layer down'),
                              ),
                              PopupMenuItem(
                                value: 'fit',
                                child: Text('Fit to screen'),
                              ),
                              PopupMenuItem(
                                value: 'remove',
                                child: Text('Remove from scene'),
                              ),
                            ],
                          ),
                        ],
                      ),
                    );
                  },
                ),
        ),
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
          decoration: BoxDecoration(
            color: _p.bgWindow,
            border: Border(top: BorderSide(color: _p.border)),
          ),
          child: Row(
            children: [
              Expanded(
                child: OutlinedButton.icon(
                  style: OutlinedButton.styleFrom(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    minimumSize: const Size(0, 32),
                  ),
                  onPressed: _state.connected ? _openAddSource : null,
                  icon: Icon(
                    Icons.add_rounded,
                    size: 16,
                    color: _p.primaryLight,
                  ),
                  label: const Text(
                    'Add source',
                    style: TextStyle(fontSize: 12),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }

  Widget _buildAudioTab() {
    if (_state.audio.isEmpty) {
      return const Center(
        child: Text(
          'No active audio tracks',
          style: TextStyle(color: Color(0xFF94A3B8)),
        ),
      );
    }
    return ListView.separated(
      padding: const EdgeInsets.all(10),
      itemCount: _state.audio.length,
      separatorBuilder: (_, _) => const SizedBox(height: 8),
      itemBuilder: (ctx, i) {
        final ch = _state.audio[i];
        final vol = _draggingVolumes[ch.name] ?? ch.volume;
        return Container(
          padding: const EdgeInsets.fromLTRB(10, 6, 8, 4),
          decoration: BoxDecoration(
            color: _p.bgButton,
            borderRadius: BorderRadius.circular(4),
            border: Border.all(color: ch.muted ? _p.liveRed : _p.borderStrong),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      ch.name,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        fontSize: 12.5,
                        fontWeight: FontWeight.w700,
                        color: _p.text,
                      ),
                    ),
                  ),
                  if (ch.syncOffsetMs != 0)
                    Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: Text(
                        '${ch.syncOffsetMs}ms',
                        style: TextStyle(fontSize: 10.5, color: _p.textMuted),
                      ),
                    ),
                  Text(
                    ch.muted ? 'MUTE' : '${(vol * 100).round()}%',
                    style: TextStyle(
                      fontSize: 11.5,
                      fontWeight: FontWeight.w700,
                      color: ch.muted ? _p.liveRed : _p.primaryLight,
                    ),
                  ),
                  IconButton(
                    visualDensity: VisualDensity.compact,
                    tooltip: 'Advanced audio (Monitor / Sync / Balance)',
                    onPressed: () => _withDockSuspended(() async {
                      await showAdvancedAudioSheet(
                        context: context,
                        bridge: _bridge,
                        palette: _p,
                        channel: ch,
                        onUpdated: _refreshState,
                      );
                    }),
                    icon: Icon(
                      Icons.tune_rounded,
                      size: 17,
                      color: _p.textMuted,
                    ),
                  ),
                  IconButton(
                    visualDensity: VisualDensity.compact,
                    tooltip: 'Audio filters',
                    onPressed: () => _withDockSuspended(() async {
                      await showSourceFiltersSheet(
                        context: context,
                        bridge: _bridge,
                        palette: _p,
                        sourceName: ch.name,
                        audioOnly: true,
                      );
                    }),
                    icon: Icon(
                      Icons.auto_fix_high_rounded,
                      size: 17,
                      color: _p.primaryLight,
                    ),
                  ),
                  IconButton(
                    visualDensity: VisualDensity.compact,
                    tooltip: ch.muted ? 'Unmute audio' : 'Mute',
                    onPressed: () async {
                      await _bridge.executeAction({
                        'action': 'set_mute',
                        'source': ch.name,
                        'muted': !ch.muted,
                      });
                      await _refreshState();
                    },
                    icon: Icon(
                      ch.muted
                          ? Icons.volume_off_rounded
                          : Icons.volume_up_rounded,
                      color: ch.muted ? _p.liveRed : const Color(0xFF22C55E),
                      size: 19,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 3),
              RepaintBoundary(
                child: ValueListenableBuilder<Map<String, ObsAudioLevel>>(
                  valueListenable: _audioLevels,
                  builder: (_, levels, _) => ObsVuMeterBar(
                    level: levels[ch.name] ?? const ObsAudioLevel(),
                    muted: ch.muted,
                    height: 10,
                  ),
                ),
              ),
              SliderTheme(
                data: SliderTheme.of(context).copyWith(
                  trackHeight: 3.5,
                  thumbShape: const RoundSliderThumbShape(
                    enabledThumbRadius: 6.5,
                  ),
                  overlayShape: const RoundSliderOverlayShape(
                    overlayRadius: 13,
                  ),
                ),
                child: Slider(
                  value: vol.clamp(0.0, 1.0),
                  activeColor: ch.muted ? _p.textMuted : _p.primaryLight,
                  inactiveColor: _p.bgWindow,
                  onChanged: (v) {
                    setState(() => _draggingVolumes[ch.name] = v);
                    unawaited(
                      _bridge.executeAction({
                        'action': 'set_volume',
                        'source': ch.name,
                        'volume': v,
                      }),
                    );
                  },
                  onChangeEnd: (v) async {
                    await _bridge.executeAction({
                      'action': 'set_volume',
                      'source': ch.name,
                      'volume': v,
                    });
                    if (mounted) {
                      setState(() => _draggingVolumes.remove(ch.name));
                    }
                    await _refreshState();
                  },
                ),
              ),
            ],
          ),
        );
      },
    );
  }

  Widget _buildVtuberTab() {
    const gestures = [
      ('wave', 'Saludar', Icons.waving_hand_rounded),
      ('happy', 'Feliz', Icons.sentiment_very_satisfied_rounded),
      ('peace', 'Victoria', Icons.emoji_emotions_rounded),
      ('clap', 'Clap', Icons.celebration_rounded),
      ('think', 'Think', Icons.psychology_rounded),
      ('dance', 'Dance', Icons.music_note_rounded),
    ];
    const exprs = [
      ('happy', 'Sparkles'),
      ('star', 'Stars'),
      ('gloom', 'Gloom'),
      ('cry', 'Tears'),
      ('coat', 'Cape'),
    ];
    const framings = [
      ('full', 'Full body'),
      ('bust', 'Bust'),
      ('closeup', 'Close-up'),
    ];

    return ListView(
      padding: const EdgeInsets.all(10),
      children: [
        const Text(
          'Quick gestures (1 tap)',
          style: TextStyle(
            fontSize: 12,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: gestures.map((g) {
            final selected = _activeVtuberGesture == g.$1;
            return ChoiceChip(
              avatar: Icon(
                g.$3,
                size: 16,
                color: selected ? Colors.white : const Color(0xFF38BDF8),
              ),
              label: Text(
                g.$2,
                style: const TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                ),
              ),
              selected: selected,
              selectedColor: const Color(0xFF2563EB),
              backgroundColor: const Color(0xFF1A2336),
              onSelected: (_) async {
                setState(() => _activeVtuberGesture = g.$1);
                await _bridge.triggerVtuberGesture(g.$1, durationMs: 4500);
              },
            );
          }).toList(),
        ),
        const SizedBox(height: 12),
        const Text(
          'Expresiones Live2D (Toggle)',
          style: TextStyle(
            fontSize: 12,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            ...exprs.map((e) {
              final on = _vtuberExpr[e.$1] ?? false;
              return FilterChip(
                label: Text(
                  e.$2,
                  style: const TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                selected: on,
                selectedColor: const Color(0xFF7C3AED),
                backgroundColor: const Color(0xFF1A2336),
                onSelected: (val) async {
                  setState(() => _vtuberExpr[e.$1] = val);
                  await _bridge.setVtuberExpression(e.$1, val);
                },
              );
            }),
            ActionChip(
              avatar: const Icon(Icons.refresh_rounded, size: 16),
              label: const Text('Neutral', style: TextStyle(fontSize: 12)),
              backgroundColor: const Color(0xFF334155),
              onPressed: () async {
                setState(() {
                  _activeVtuberGesture = '';
                  for (final k in _vtuberExpr.keys) {
                    _vtuberExpr[k] = false;
                  }
                });
                await _bridge.triggerVtuberGesture('reset', durationMs: 500);
              },
            ),
          ],
        ),
        const SizedBox(height: 12),
        const Text(
          'VTuber camera framing',
          style: TextStyle(
            fontSize: 12,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 6),
        Row(
          children: framings.map((f) {
            return Expanded(
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 3),
                child: OutlinedButton(
                  style: OutlinedButton.styleFrom(
                    foregroundColor: Colors.white,
                    backgroundColor: const Color(0xFF1A2336),
                    side: const BorderSide(color: Color(0xFF2B3A55)),
                    padding: const EdgeInsets.symmetric(vertical: 10),
                  ),
                  onPressed: () async {
                    await _bridge.setVtuberFraming(f.$1);
                    _showSnack('Framing: ${f.$2}');
                  },
                  child: Text(f.$2, style: const TextStyle(fontSize: 11.5)),
                ),
              ),
            );
          }).toList(),
        ),
      ],
    );
  }

  Widget _buildBrowserDocksTab() {
    final hasDocks = _browserDocks.isNotEmpty;
    final active = hasDocks
        ? _browserDocks[_selectedDockIndex.clamp(0, _browserDocks.length - 1)]
        : null;

    return Column(
      children: [
        // Saved docks selector + add button
        Container(
          padding: const EdgeInsets.fromLTRB(8, 5, 8, 4),
          color: _p.bgWindow,
          child: Row(
            children: [
              if (_dockExpanded) ...[
                OutlinedButton.icon(
                  style: OutlinedButton.styleFrom(
                    backgroundColor: _p.bgButton,
                    foregroundColor: _p.text,
                    side: BorderSide(color: _p.borderStrong),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(4),
                    ),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 4,
                    ),
                    minimumSize: const Size(0, 30),
                  ),
                  onPressed: () => _setDockExpanded(false),
                  icon: Icon(
                    Icons.close_fullscreen_rounded,
                    size: 14,
                    color: _p.primaryLight,
                  ),
                  label: const Text(
                    'Back',
                    style: TextStyle(
                      fontSize: 11.5,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
                const SizedBox(width: 6),
              ],
              Expanded(
                child: SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: [
                      for (int i = 0; i < _browserDocks.length; i++) ...[
                        Padding(
                          padding: const EdgeInsets.only(right: 5),
                          child: ChoiceChip(
                            visualDensity: VisualDensity.compact,
                            label: Text(
                              _browserDocks[i].title,
                              style: TextStyle(
                                fontSize: 11.5,
                                fontWeight: FontWeight.w700,
                                color: i == _selectedDockIndex
                                    ? Colors.white
                                    : _p.text,
                              ),
                            ),
                            selected: i == _selectedDockIndex,
                            selectedColor: _p.primary,
                            backgroundColor: _p.bgButton,
                            onSelected: (_) {
                              setState(() => _selectedDockIndex = i);
                              _scheduleBrowserDockSync();
                            },
                          ),
                        ),
                      ],
                      ActionChip(
                        visualDensity: VisualDensity.compact,
                        avatar: Icon(
                          Icons.add_rounded,
                          size: 15,
                          color: _p.primaryLight,
                        ),
                        label: Text(
                          'New',
                          style: TextStyle(
                            fontSize: 11.5,
                            fontWeight: FontWeight.w700,
                            color: _p.text,
                          ),
                        ),
                        backgroundColor: _p.bgButton,
                        onPressed: () => _openBrowserDockEditor(null),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
        if (active != null) ...[
          // Browser controls bar (Back, Forward, Reload, PC/Mobile, Edit, Expand)
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
            decoration: BoxDecoration(
              color: _p.bgBase,
              border: Border(bottom: BorderSide(color: _p.border)),
            ),
            child: Row(
              children: [
                IconButton(
                  visualDensity: VisualDensity.compact,
                  tooltip: 'Back',
                  onPressed: () =>
                      _bridge.browserDockNavigate(active.nativeId, 1),
                  icon: const Icon(Icons.arrow_back_rounded, size: 18),
                ),
                IconButton(
                  visualDensity: VisualDensity.compact,
                  tooltip: 'Forward',
                  onPressed: () =>
                      _bridge.browserDockNavigate(active.nativeId, 2),
                  icon: const Icon(Icons.arrow_forward_rounded, size: 18),
                ),
                IconButton(
                  visualDensity: VisualDensity.compact,
                  tooltip: 'Reload',
                  onPressed: () =>
                      _bridge.browserDockNavigate(active.nativeId, 0),
                  icon: const Icon(Icons.refresh_rounded, size: 18),
                ),
                TextButton(
                  style: TextButton.styleFrom(
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    minimumSize: const Size(0, 30),
                  ),
                  onPressed: () async {
                    setState(() => active.desktop = !active.desktop);
                    if (await _bridge.saveBrowserDocks(_browserDocks)) {
                      await _bridge.browserDockNavigate(active.nativeId, 3);
                    } else if (mounted) {
                      setState(() => active.desktop = !active.desktop);
                      _showSnack('Could not save the panel mode.',
                          isError: true);
                    }
                  },
                  child: Text(
                    active.desktop ? 'PC' : 'Mobile',
                    style: const TextStyle(
                      fontSize: 11.5,
                      fontWeight: FontWeight.w800,
                      color: Color(0xFF38BDF8),
                    ),
                  ),
                ),
                const Spacer(),
                IconButton(
                  visualDensity: VisualDensity.compact,
                  tooltip: 'Edit panel',
                  onPressed: () => _openBrowserDockEditor(_selectedDockIndex),
                  icon: const Icon(Icons.edit_rounded, size: 17),
                ),
                IconButton(
                  visualDensity: VisualDensity.compact,
                  tooltip: _dockExpanded ? 'Minimize' : 'Full screen',
                  onPressed: () => _setDockExpanded(!_dockExpanded),
                  icon: Icon(
                    _dockExpanded
                        ? Icons.close_fullscreen_rounded
                        : Icons.open_in_full_rounded,
                    size: 17,
                    color: const Color(0xFF38BDF8),
                  ),
                ),
              ],
            ),
          ),
          // Native Mozilla GeckoView renders into this exact rectangle!
          Expanded(
            child: Container(
              key: _browserSlotKey,
              color: const Color(0xFF181A20),
              alignment: Alignment.center,
              // The native view covers this slot. An indeterminate progress
              // indicator here keeps Flutter rasterizing behind it forever.
              child: const Text(
                'Browser panel',
                style: TextStyle(fontSize: 12, color: Color(0xFF94A3B8)),
              ),
            ),
          ),
        ] else
          Expanded(
            child: Center(
              child: Padding(
                padding: const EdgeInsets.all(20),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(
                      Icons.language_rounded,
                      size: 42,
                      color: Color(0xFF475569),
                    ),
                    const SizedBox(height: 10),
                    const Text(
                      'You have no saved browser panels',
                      style: TextStyle(
                        fontSize: 14,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 6),
                    const Text(
                      'Add YouTube Studio, Facebook, Twitch, or your chat (synced with Desktop and powered by Firefox GeckoView).',
                      textAlign: TextAlign.center,
                      style: TextStyle(fontSize: 12, color: Color(0xFF94A3B8)),
                    ),
                    const SizedBox(height: 14),
                    FilledButton.icon(
                      onPressed: () => _openBrowserDockEditor(null),
                      icon: const Icon(Icons.add_rounded),
                      label: const Text('Add browser panel'),
                    ),
                  ],
                ),
              ),
            ),
          ),
      ],
    );
  }

  Future<void> _openBrowserDockEditor(int? editIndex) async {
    await _withDockSuspended(() async {
      final existing =
          (editIndex != null &&
              editIndex >= 0 &&
              editIndex < _browserDocks.length)
          ? _browserDocks[editIndex]
          : null;
      final titleCtrl = TextEditingController(text: existing?.title ?? '');
      final urlCtrl = TextEditingController(text: existing?.url ?? 'https://');
      bool desktop = existing?.desktop ?? true;
      bool saving = false;
      String? saveError;

      await showModalBottomSheet<void>(
        context: context,
        isScrollControlled: true,
        backgroundColor: const Color(0xFF0E1525),
        shape: const RoundedRectangleBorder(
          borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
        ),
        builder: (ctx) {
          return StatefulBuilder(
            builder: (ctx, setSheet) {
              final mq = MediaQuery.of(ctx);
              final kb = mq.viewInsets.bottom;
              final maxH = (mq.size.height - kb - mq.viewPadding.top - 16)
                  .clamp(110.0, mq.size.height * 0.9);
              return Padding(
                padding: EdgeInsets.only(bottom: kb),
                child: SafeArea(
                  top: false,
                  child: ConstrainedBox(
                    constraints: BoxConstraints(maxHeight: maxH),
                    child: SingleChildScrollView(
                      padding: const EdgeInsets.fromLTRB(18, 14, 18, 18),
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              const Icon(
                                Icons.language_rounded,
                                color: Color(0xFF38BDF8),
                              ),
                              const SizedBox(width: 8),
                              Text(
                                existing == null
                                    ? 'New browser panel'
                                    : 'Edit browser panel',
                                style: const TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                              const Spacer(),
                              if (existing != null)
                                TextButton.icon(
                                  onPressed: saving ? null : () async {
                                    final delId = existing.nativeId;
                                    setSheet(() => saving = true);
                                    final next = [..._browserDocks]..remove(existing);
                                    final ok = await _bridge.saveBrowserDocks(next);
                                    if (!mounted) return;
                                    if (!ok) {
                                      if (ctx.mounted) {
                                        setSheet(() {
                                          saving = false;
                                          saveError = 'Could not delete panel.';
                                        });
                                      }
                                      return;
                                    }
                                    setState(() {
                                      _browserDocks = next;
                                      _startedDockIds.remove(delId);
                                      _lastDockBounds.remove(delId);
                                      if (_selectedDockIndex >=
                                          _browserDocks.length) {
                                        _selectedDockIndex =
                                            _browserDocks.isEmpty
                                            ? 0
                                            : _browserDocks.length - 1;
                                      }
                                    });
                                    await _bridge.browserDockDestroy(delId);
                                    if (ctx.mounted) Navigator.pop(ctx);
                                    _showSnack('Panel deleted');
                                  },
                                  icon: const Icon(
                                    Icons.delete_outline_rounded,
                                    size: 17,
                                    color: Color(0xFFEF4444),
                                  ),
                                  label: const Text(
                                    'Delete',
                                    style: TextStyle(color: Color(0xFFEF4444)),
                                  ),
                                ),
                              IconButton(
                                onPressed: () => Navigator.pop(ctx),
                                icon: const Icon(Icons.close_rounded),
                              ),
                            ],
                          ),
                          const SizedBox(height: 10),
                          TextField(
                            controller: titleCtrl,
                            decoration: InputDecoration(
                              labelText:
                                  'Panel name (e.g., YouTube, Chat, Facebook)',
                              filled: true,
                              fillColor: const Color(0xFF0B1220),
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(10),
                              ),
                              isDense: true,
                            ),
                          ),
                          const SizedBox(height: 10),
                          TextField(
                            controller: urlCtrl,
                            keyboardType: TextInputType.url,
                            decoration: InputDecoration(
                              labelText: 'URL (ej. https://studio.youtube.com)',
                              filled: true,
                              fillColor: const Color(0xFF0B1220),
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(10),
                              ),
                              isDense: true,
                            ),
                          ),
                          const SizedBox(height: 8),
                          SwitchListTile(
                            dense: true,
                            contentPadding: EdgeInsets.zero,
                            title: const Text(
                              'Desktop mode (PC)',
                              style: TextStyle(fontSize: 13),
                            ),
                            subtitle: const Text(
                              'Recommended for YouTube Studio and web panels',
                              style: TextStyle(
                                fontSize: 11,
                                color: Color(0xFF94A3B8),
                              ),
                            ),
                            value: desktop,
                            onChanged: (v) => setSheet(() => desktop = v),
                          ),
                          if (saveError != null)
                            Text(saveError!, style: TextStyle(color: _p.liveRed)),
                          const SizedBox(height: 10),
                          SizedBox(
                            width: double.infinity,
                            child: FilledButton.icon(
                              onPressed: saving ? null : () async {
                                final t = titleCtrl.text.trim();
                                final u = urlCtrl.text.trim();
                                if (t.isEmpty || u.isEmpty) {
                                  _showSnack(
                                    'Enter a name and URL',
                                    isError: true,
                                  );
                                  return;
                                }
                                final dock = ObsBrowserDock(
                                  uuid: existing?.uuid ??
                                      '${DateTime.now().microsecondsSinceEpoch.toRadixString(16)}dock',
                                  title: t,
                                  url: u,
                                  desktop: desktop,
                                  qtPlaced: existing?.qtPlaced ?? false,
                                );
                                final next = [..._browserDocks];
                                if (existing == null) {
                                  next.add(dock);
                                } else {
                                  next[editIndex!] = dock;
                                }
                                setSheet(() => saving = true);
                                final ok = await _bridge.saveBrowserDocks(next);
                                if (!mounted) return;
                                if (!ok) {
                                  if (ctx.mounted) {
                                    setSheet(() {
                                      saving = false;
                                      saveError = 'Could not save panel.';
                                    });
                                  }
                                  return;
                                }
                                setState(() {
                                  _browserDocks = next;
                                  _selectedDockIndex = next.indexOf(dock);
                                });
                                if (existing != null) {
                                  await _bridge.browserDockUpsert(
                                    dock.nativeId, dock.url, dock.desktop,
                                  );
                                }
                                if (ctx.mounted) Navigator.pop(ctx);
                                _showSnack('Panel saved for Flutter and Qt');
                              },
                              icon: const Icon(Icons.check_rounded),
                              label: const Text('Save panel'),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              );
            },
          );
        },
      );
      Future<void>.delayed(const Duration(milliseconds: 600), () {
        titleCtrl.dispose();
        urlCtrl.dispose();
      });
    });
  }
}

/// Full OBS Studio Settings screen (shared directly with OBS basic.ini & service.json).
class ObsSettingsScreen extends StatefulWidget {
  final ObsBridge bridge;
  final ObsThemePalette palette;
  final ObsDirectSettings initialSettings;
  final String initialUiMode;
  final ObsStudioState state;
  final bool hasDesktopFallback;
  final ValueChanged<String> onUiModeChanged;
  final ValueChanged<String> onThemeChanged;
  final Future<void> Function() onSwitchDesktop;
  final Future<void> Function() onOpenSafeLock;
  final Future<void> Function() onOpenPcRemote;

  const ObsSettingsScreen({
    super.key,
    required this.bridge,
    required this.palette,
    required this.initialSettings,
    required this.initialUiMode,
    required this.state,
    required this.hasDesktopFallback,
    required this.onUiModeChanged,
    required this.onThemeChanged,
    required this.onSwitchDesktop,
    required this.onOpenSafeLock,
    required this.onOpenPcRemote,
  });

  @override
  State<ObsSettingsScreen> createState() => _ObsSettingsScreenState();
}

class _ObsSettingsScreenState extends State<ObsSettingsScreen>
    with SingleTickerProviderStateMixin {
  late final TabController _tabs;
  late ObsDirectSettings _cfg;
  late String _uiMode;
  late TextEditingController _serverCtrl;
  late TextEditingController _keyCtrl;
  late TextEditingController _recPathCtrl;
  bool _obscureKey = true;
  bool _saving = false;
  bool _ndiBusy = false;

  @override
  void initState() {
    super.initState();
    _tabs = TabController(length: 4, vsync: this);
    _cfg = widget.initialSettings;
    _uiMode = widget.initialUiMode;
    _cfg.server = normalizeStreamServer(_cfg.server, platformId: _cfg.platform);
    _serverCtrl = TextEditingController(text: _cfg.server);
    _keyCtrl = TextEditingController(text: _cfg.key);
    _recPathCtrl = TextEditingController(text: _cfg.recPath);
  }

  @override
  void dispose() {
    _tabs.dispose();
    _serverCtrl.dispose();
    _keyCtrl.dispose();
    _recPathCtrl.dispose();
    super.dispose();
  }

  Future<void> _saveAll() async {
    setState(() => _saving = true);
    _cfg.server = normalizeStreamServer(
      _serverCtrl.text,
      platformId: _cfg.platform,
    );
    _serverCtrl.text = _cfg.server;
    _cfg.key = _keyCtrl.text.trim();
    _cfg.recPath = _recPathCtrl.text.trim();
    final ok = await widget.bridge.saveSettings(_cfg);
    await widget.bridge.setDefaultUiMode(_uiMode);
    widget.onUiModeChanged(_uiMode);
    if (!mounted) return;
    setState(() => _saving = false);
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          ok
              ? 'Settings saved to OBS profile'
              : 'Error saving settings',
        ),
        backgroundColor: ok ? const Color(0xFF065F46) : const Color(0xFF991B1B),
      ),
    );
    if (ok) Navigator.pop(context);
  }

  Future<void> _installNdiRuntime() async {
    final file = await widget.bridge.pickFile(
      extensions: const ['so', 'zip', 'aar', 'apk'],
    );
    if (file == null || !mounted) return;
    setState(() => _ndiBusy = true);
    final result = await widget.bridge.installNdiRuntime(file.path);
    if (!mounted) return;
    setState(() => _ndiBusy = false);
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(result.message),
        backgroundColor: result.ok
            ? const Color(0xFF065F46)
            : const Color(0xFF991B1B),
        duration: const Duration(seconds: 5),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final pal = obsThemeForId(_cfg.theme);
    return Scaffold(
      backgroundColor: pal.bgWindow,
      appBar: AppBar(
        backgroundColor: pal.bgBase,
        foregroundColor: pal.text,
        title: Row(
          children: [
            Image.asset('assets/obs_logo.png', width: 22, height: 22),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                widget.state.pcRemoteMode
                    ? 'OBS PC settings (${widget.state.pcRemoteHost})'
                    : 'OBS Studio settings',
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
              ),
            ),
          ],
        ),
        actions: [
          Padding(
            padding: const EdgeInsets.only(right: 10),
            child: FilledButton.icon(
              onPressed: _saving ? null : _saveAll,
              icon: const Icon(Icons.save_rounded, size: 16),
              label: Text(_saving ? 'Saving...' : 'Apply'),
            ),
          ),
        ],
        bottom: TabBar(
          controller: _tabs,
          indicatorColor: const Color(0xFF38BDF8),
          labelColor: const Color(0xFF38BDF8),
          unselectedLabelColor: const Color(0xFF94A3B8),
          tabs: const [
            Tab(icon: Icon(Icons.sensors_rounded, size: 18), text: 'Streaming'),
            Tab(icon: Icon(Icons.tune_rounded, size: 18), text: 'Output'),
            Tab(
              icon: Icon(Icons.aspect_ratio_rounded, size: 18),
              text: 'Video',
            ),
            Tab(
              icon: Icon(Icons.settings_applications_rounded, size: 18),
              text: 'Audio / App',
            ),
          ],
        ),
      ),
      body: TabBarView(
        controller: _tabs,
        children: [
          _buildStreamTab(),
          _buildOutputTab(),
          _buildVideoTab(),
          _buildAudioAndGeneralTab(),
        ],
      ),
    );
  }

  Widget _buildStreamTab() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        const Text(
          'Streaming platform',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: kStreamPlatforms.map((p) {
            final active = _cfg.platform == p.id;
            return ChoiceChip(
              avatar: Icon(
                p.icon,
                size: 16,
                color: active ? Colors.white : p.accent,
              ),
              label: Text(
                p.label,
                style: const TextStyle(
                  fontSize: 12.5,
                  fontWeight: FontWeight.w700,
                ),
              ),
              selected: active,
              selectedColor: p.accent.withValues(alpha: 0.85),
              backgroundColor: const Color(0xFF1A2336),
              onSelected: (_) {
                setState(() {
                  _cfg.platform = p.id;
                  _cfg.server = p.defaultServer;
                  _serverCtrl.value = TextEditingValue(
                    text: p.defaultServer,
                    selection: TextSelection.collapsed(
                      offset: p.defaultServer.length,
                    ),
                  );
                });
              },
            );
          }).toList(),
        ),
        const SizedBox(height: 16),
        TextField(
          controller: _serverCtrl,
          decoration: InputDecoration(
            labelText: 'Server (RTMP / RTMPS / SRT / RIST / WHIP)',
            hintText: presetForId(_cfg.platform).serverHint,
            filled: true,
            fillColor: const Color(0xFF131B2B),
            border: OutlineInputBorder(borderRadius: BorderRadius.circular(10)),
          ),
        ),
        const SizedBox(height: 12),
        TextField(
          controller: _keyCtrl,
          obscureText: _obscureKey,
          decoration: InputDecoration(
            labelText: 'Stream key',
            filled: true,
            fillColor: const Color(0xFF131B2B),
            border: OutlineInputBorder(borderRadius: BorderRadius.circular(10)),
            suffixIcon: IconButton(
              onPressed: () => setState(() => _obscureKey = !_obscureKey),
              icon: Icon(
                _obscureKey
                    ? Icons.visibility_rounded
                    : Icons.visibility_off_rounded,
              ),
            ),
          ),
        ),
        const SizedBox(height: 12),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Automatic reconnection'),
          subtitle: const Text('Automatically retry if the network drops'),
          value: _cfg.reconnect,
          onChanged: (v) => setState(() => _cfg.reconnect = v),
        ),
      ],
    );
  }

  Widget _buildOutputTab() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        const Text(
          'Hardware video encoder',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final opt in const [
              ('android_mediacodec_h264', 'H.264 (MediaCodec GPU)'),
              ('android_mediacodec_hevc', 'HEVC / H.265 (GPU)'),
              ('android_mediacodec_av1', 'AV1 (MediaCodec GPU)'),
              ('android_cpu_h264', 'H.264 (CPU Android)'),
              ('obs_x264', 'x264 (CPU PC)'),
            ])
              ChoiceChip(
                label: Text(opt.$2),
                selected: _cfg.encoder == opt.$1,
                onSelected: (_) => setState(() => _cfg.encoder = opt.$1),
              ),
          ],
        ),
        const SizedBox(height: 18),
        Row(
          children: [
            const Text(
              'Video bitrate',
              style: TextStyle(fontWeight: FontWeight.w700),
            ),
            const Spacer(),
            Text(
              '${_cfg.vBitrate} kbps',
              style: const TextStyle(
                color: Color(0xFF38BDF8),
                fontWeight: FontWeight.w800,
              ),
            ),
          ],
        ),
        Slider(
          min: 1000,
          max: 20000,
          divisions: 38,
          value: _cfg.vBitrate.toDouble().clamp(1000, 20000),
          onChanged: (v) =>
              setState(() => _cfg.vBitrate = (v / 500).round() * 500),
        ),
        const SizedBox(height: 12),
        const Text(
          'Audio bitrate (AAC)',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          children: [96, 128, 160, 192, 256, 320].map((b) {
            return ChoiceChip(
              label: Text('$b kbps'),
              selected: _cfg.aBitrate == b,
              onSelected: (_) => setState(() => _cfg.aBitrate = b),
            );
          }).toList(),
        ),
        const SizedBox(height: 18),
        const Text(
          'Recording format',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        SegmentedButton<String>(
          segments: const [
            ButtonSegment(value: 'mp4', label: Text('Hybrid MP4')),
            ButtonSegment(value: 'mov', label: Text('MOV')),
            ButtonSegment(value: 'flv', label: Text('FLV')),
            ButtonSegment(value: 'mkv', label: Text('MKV')),
            ButtonSegment(value: 'ts', label: Text('TS')),
          ],
          selected: {
            ({'mov', 'flv', 'mkv', 'ts'}.contains(_cfg.recFormat))
                ? _cfg.recFormat
                : 'mp4',
          },
          onSelectionChanged: (s) => setState(() => _cfg.recFormat = s.first),
        ),
        const SizedBox(height: 14),
        const Text(
          'Recording audio tracks',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 4,
          children: [
            for (int i = 0; i < 6; i++)
              FilterChip(
                visualDensity: VisualDensity.compact,
                label: Text(
                  'Track ${i + 1}',
                  style: const TextStyle(fontSize: 11),
                ),
                selected: (_cfg.recTracks & (1 << i)) != 0,
                onSelected: _cfg.recFormat == 'flv' && i > 0
                    ? null
                    : (selected) => setState(() {
                        if (selected) {
                          _cfg.recTracks |= 1 << i;
                        } else {
                          _cfg.recTracks &= ~(1 << i);
                          if (_cfg.recTracks == 0) _cfg.recTracks = 1;
                        }
                      }),
              ),
          ],
        ),
        const SizedBox(height: 4),
        Text(
          _cfg.recFormat == 'flv'
              ? 'FLV only supports Track 1.'
              : 'Enable multiple tracks to record separate mixes. Assign sources under Audio > Advanced Audio.',
          style: const TextStyle(fontSize: 10.5, color: Color(0xFF94A3B8)),
        ),
        const SizedBox(height: 14),
        TextField(
          controller: _recPathCtrl,
          decoration: InputDecoration(
            labelText: 'Recording folder',
            suffixIcon: IconButton(
              tooltip: 'Choose folder',
              icon: const Icon(Icons.folder_open),
              onPressed: () async {
                final path = await widget.bridge.pickRecordingDirectory();
                if (mounted && path != null && path.isNotEmpty) {
                  _recPathCtrl.text = path;
                }
              },
            ),
            filled: true,
            fillColor: const Color(0xFF131B2B),
            border: OutlineInputBorder(borderRadius: BorderRadius.circular(10)),
          ),
        ),
      ],
    );
  }

  Widget _buildVideoTab() {
    const resolutions = [
      (1920, 1080, '1080p Horizontal (1920×1080)'),
      (1280, 720, '720p Horizontal (1280×720)'),
      (1080, 1920, '1080p Vertical (1080×1920)'),
      (720, 1280, '720p Vertical (720×1280)'),
    ];
    final locked = widget.state.streaming || widget.state.recording;
    final renderer = _cfg.graphicsRenderer.trim();

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        if (Theme.of(context).platform == TargetPlatform.android) ...[
          const Text(
            'Active graphics driver',
            style: TextStyle(
              fontSize: 13,
              fontWeight: FontWeight.w700,
              color: Color(0xFF94A3B8),
            ),
          ),
          const SizedBox(height: 4),
          Text(renderer.isEmpty ? 'No graphics engine data' : renderer),
          Align(
            alignment: Alignment.centerLeft,
            child: TextButton.icon(
              onPressed: locked
                  ? null
                  : () async {
                      final opened = await widget.bridge
                          .openGraphicsDriverSettings();
                      if (opened || !mounted) return;
                      ScaffoldMessenger.of(context).showSnackBar(
                        const SnackBar(
                          content: Text(
                            'Could not open the graphics driver selector.',
                          ),
                        ),
                      );
                    },
              icon: const Icon(Icons.settings_rounded, size: 17),
              label: const Text('Change graphics driver'),
            ),
          ),
          const Text(
            'OBS will restart to apply the selected driver.',
            style: TextStyle(fontSize: 11, color: Color(0xFF94A3B8)),
          ),
          const Divider(height: 24),
        ],
        if (locked)
          Container(
            margin: const EdgeInsets.only(bottom: 12),
            padding: const EdgeInsets.all(10),
            decoration: BoxDecoration(
              color: const Color(0xFF78350F).withValues(alpha: 0.4),
              borderRadius: BorderRadius.circular(10),
              border: Border.all(color: const Color(0xFFF59E0B)),
            ),
            child: const Text(
              'Stop streaming/recording to apply resolution or FPS changes while live.',
              style: TextStyle(fontSize: 12, color: Color(0xFFFDE68A)),
            ),
          ),
        const Text(
          'Canvas resolution (Base)',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        ...resolutions.map((r) {
          final sel = _cfg.baseW == r.$1 && _cfg.baseH == r.$2;
          return ListTile(
            dense: true,
            leading: Icon(
              sel ? Icons.radio_button_checked : Icons.radio_button_off,
              color: sel ? const Color(0xFF3B82F6) : const Color(0xFF64748B),
              size: 20,
            ),
            title: Text(r.$3, style: const TextStyle(fontSize: 13)),
            onTap: () => setState(() {
              _cfg.baseW = r.$1;
              _cfg.baseH = r.$2;
            }),
          );
        }),
        const Divider(height: 24),
        const Text(
          'Output resolution (Stream / Recording)',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        ...resolutions.map((r) {
          final sel = _cfg.outW == r.$1 && _cfg.outH == r.$2;
          return ListTile(
            dense: true,
            leading: Icon(
              sel ? Icons.radio_button_checked : Icons.radio_button_off,
              color: sel ? const Color(0xFF3B82F6) : const Color(0xFF64748B),
              size: 20,
            ),
            title: Text(r.$3, style: const TextStyle(fontSize: 13)),
            onTap: () => setState(() {
              _cfg.outW = r.$1;
              _cfg.outH = r.$2;
            }),
          );
        }),
        const Divider(height: 24),
        const Text(
          'Frames per second (FPS)',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        SegmentedButton<int>(
          segments: const [
            ButtonSegment(value: 30, label: Text('30 FPS')),
            ButtonSegment(value: 60, label: Text('60 FPS')),
          ],
          selected: {_cfg.fps >= 45 ? 60 : 30},
          onSelectionChanged: (s) => setState(() => _cfg.fps = s.first),
        ),
      ],
    );
  }

  Widget _buildAudioAndGeneralTab() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        if (widget.state.pcRemoteMode && _cfg.profiles.isNotEmpty) ...[
          const Text(
            'Active profile on OBS Studio for PC',
            style: TextStyle(
              fontSize: 13,
              fontWeight: FontWeight.w700,
              color: Color(0xFF38BDF8),
            ),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final prof in _cfg.profiles)
                ChoiceChip(
                  label: Text(prof),
                  selected: _cfg.profile == prof,
                  onSelected: (_) => setState(() => _cfg.profile = prof),
                ),
            ],
          ),
          const Divider(height: 28),
        ],
        const Text(
          'Audio sample rate',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        SegmentedButton<int>(
          segments: const [
            ButtonSegment(value: 48000, label: Text('48 kHz')),
            ButtonSegment(value: 44100, label: Text('44.1 kHz')),
          ],
          selected: {_cfg.sampleRate == 44100 ? 44100 : 48000},
          onSelectionChanged: (s) => setState(() => _cfg.sampleRate = s.first),
        ),
        const SizedBox(height: 16),
        const Text(
          'Audio channels',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        SegmentedButton<String>(
          segments: const [
            ButtonSegment(value: 'Stereo', label: Text('Stereo')),
            ButtonSegment(value: 'Mono', label: Text('Mono')),
          ],
          selected: {_cfg.channels == 'Mono' ? 'Mono' : 'Stereo'},
          onSelectionChanged: (s) => setState(() => _cfg.channels = s.first),
        ),
        const Divider(height: 28),
        const Text(
          'NDI',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 4),
        const Text(
          'Install the ARM64 runtime to receive NDI sources over the network. Select libndi.so or a ZIP, AAR, or APK that includes it.',
          style: TextStyle(fontSize: 11.5, color: Color(0xFF94A3B8)),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: _ndiBusy ? null : _installNdiRuntime,
          icon: _ndiBusy
              ? const SizedBox(
                  width: 16,
                  height: 16,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              : const Icon(Icons.install_mobile_rounded),
          label: Text(_ndiBusy ? 'Installing NDI…' : 'Install NDI runtime'),
        ),
        const Divider(height: 28),
        Text(
          'OBS Studio theme (synced with Desktop)',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: obsThemeForId(_cfg.theme).textMuted,
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final th in kObsThemes)
              InkWell(
                borderRadius: BorderRadius.circular(5),
                onTap: () async {
                  setState(() => _cfg.theme = th.id);
                  widget.onThemeChanged(th.id);
                  await widget.bridge.executeAction({
                    'action': 'set_theme',
                    'theme': th.id,
                  });
                },
                child: Container(
                  width: 112,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 8,
                  ),
                  decoration: BoxDecoration(
                    color: th.bgBase,
                    borderRadius: BorderRadius.circular(5),
                    border: Border.all(
                      color: obsThemeForId(_cfg.theme).id == th.id
                          ? th.primaryLight
                          : th.borderStrong,
                      width: obsThemeForId(_cfg.theme).id == th.id ? 2 : 1,
                    ),
                  ),
                  child: Row(
                    children: [
                      Container(
                        width: 14,
                        height: 14,
                        decoration: BoxDecoration(
                          color: th.primary,
                          borderRadius: BorderRadius.circular(3),
                          border: Border.all(color: th.primaryLight),
                        ),
                      ),
                      const SizedBox(width: 7),
                      Expanded(
                        child: Text(
                          th.label,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            fontSize: 11.5,
                            fontWeight: FontWeight.w700,
                            color: th.text,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
          ],
        ),
        const Divider(height: 28),
        const Text(
          'Default interface when opening OBS',
          style: TextStyle(
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: Color(0xFF94A3B8),
          ),
        ),
        const SizedBox(height: 8),
        SegmentedButton<String>(
          segments: const [
            ButtonSegment(
              value: 'flutter',
              icon: Icon(Icons.phone_android_rounded),
              label: Text('Flutter'),
            ),
            ButtonSegment(
              value: 'qt',
              icon: Icon(Icons.desktop_windows_rounded),
              label: Text('Qt'),
            ),
          ],
          selected: {_uiMode == 'qt' ? 'qt' : 'flutter'},
          onSelectionChanged: (s) => setState(() => _uiMode = s.first),
        ),
        const SizedBox(height: 16),
        FilledButton.tonalIcon(
          onPressed: () async {
            Navigator.pop(context);
            await widget.onOpenSafeLock();
          },
          icon: const Icon(Icons.lock_outline_rounded),
          label: const Text('Safe Live Mode (Lock screen)'),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: () async {
            Navigator.pop(context);
            await widget.onOpenPcRemote();
          },
          icon: const Icon(Icons.desktop_windows_rounded),
          label: Text(
            widget.state.pcRemoteMode
                ? 'OBS Studio PC connection (${widget.state.pcRemoteHost})'
                : 'Connect to OBS Studio on PC (Wi-Fi)',
          ),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: widget.bridge.openWebRemoteQr,
          icon: const Icon(Icons.qr_code_2_rounded),
          label: const Text('Web Remote Control (Wi-Fi QR)'),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: widget.bridge.toggleFloatingOverlay,
          icon: const Icon(Icons.picture_in_picture_alt_rounded),
          label: const Text('Show / hide floating overlay'),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: widget.bridge.openFloatingChat,
          icon: const Icon(Icons.chat_bubble_outline_rounded),
          label: const Text('Floating chat (Gaming Mode)'),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: () => widget.bridge.openPictureInPicture(mode: 0),
          icon: const Icon(Icons.picture_in_picture_rounded),
          label: const Text('Floating PiP view (Program / Camera)'),
        ),
        const SizedBox(height: 12),
        if (widget.hasDesktopFallback)
          FilledButton.tonalIcon(
            onPressed: () async {
              Navigator.pop(context);
              await widget.onSwitchDesktop();
            },
            icon: const Icon(Icons.desktop_windows_rounded),
            label: const Text(
              'Switch to Desktop mode now (standalone Qt)',
            ),
          ),
        const SizedBox(height: 18),
        Container(
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: const Color(0xFF0B1220),
            borderRadius: BorderRadius.circular(12),
            border: Border.all(color: const Color(0xFF1F2D45)),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'Engine status (separate process)',
                style: TextStyle(
                  fontWeight: FontWeight.w700,
                  fontSize: 12.5,
                  color: Color(0xFF38BDF8),
                ),
              ),
              const SizedBox(height: 6),
              Text(
                'Architecture: direct libobs (Qt6 disabled · 0 MB Qt)',
                style: const TextStyle(fontSize: 12, color: Color(0xFFCBD5E1)),
              ),
              Text(
                'Active FPS: ${widget.state.fps.toStringAsFixed(1)} · Render: ${widget.state.renderMs.toStringAsFixed(1)} ms',
                style: const TextStyle(fontSize: 12, color: Color(0xFFCBD5E1)),
              ),
              if (widget.state.tempC > 0 || widget.state.ramMb > 0)
                Text(
                  'Temp: ${widget.state.tempC.toStringAsFixed(1)} °C · Battery: ${widget.state.battery}% · RAM: ${widget.state.ramMb} MB',
                  style: const TextStyle(
                    fontSize: 12,
                    color: Color(0xFFFBBF24),
                  ),
                ),
            ],
          ),
        ),
      ],
    );
  }
}

/// Full-screen OLED Safe Live Lock overlay for long events (matches Qt SafeLock + Compose KMP).
/// Blocks all accidental touches, dims screen brightness, pauses preview GPU rendering,
/// applies subtle minute-by-minute anti-burn-in pixel shift, and unlocks via a 1.2 s long hold.
class _SafeLiveLockOverlay extends StatefulWidget {
  final ObsStudioState state;
  final int extraLiveCount;
  final bool pausePreview;
  final bool dimScreen;
  final ValueChanged<bool> onPausePreviewChanged;
  final ValueChanged<bool> onDimScreenChanged;
  final VoidCallback onUnlock;

  const _SafeLiveLockOverlay({
    required this.state,
    required this.extraLiveCount,
    required this.pausePreview,
    required this.dimScreen,
    required this.onPausePreviewChanged,
    required this.onDimScreenChanged,
    required this.onUnlock,
  });

  @override
  State<_SafeLiveLockOverlay> createState() => _SafeLiveLockOverlayState();
}

class _SafeLiveLockOverlayState extends State<_SafeLiveLockOverlay> {
  static const _driftOffsets = <Offset>[
    Offset(0, 0),
    Offset(6, -4),
    Offset(-6, 4),
    Offset(4, 6),
    Offset(-4, -6),
    Offset(8, 2),
    Offset(-8, -2),
    Offset(0, 5),
  ];

  Timer? _clockTimer;
  Timer? _holdTimer;
  String _clockText = '';
  bool _blackout = false;
  int _elapsedSecs = 0;
  bool _holding = false;
  double _holdProgress = 0.0;

  @override
  void initState() {
    super.initState();
    _clockText = _formatNow();
    _startClock();
  }

  void _startClock() {
    _clockTimer?.cancel();
    _clockTimer = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      setState(() {
        _clockText = _formatNow();
        _elapsedSecs++;
      });
    });
  }

  @override
  void dispose() {
    _clockTimer?.cancel();
    _holdTimer?.cancel();
    super.dispose();
  }

  static String _formatNow() {
    final now = DateTime.now();
    String p2(int v) => v < 10 ? '0$v' : '$v';
    return '${p2(now.hour)}:${p2(now.minute)}:${p2(now.second)}';
  }

  void _startHold() {
    _holdTimer?.cancel();
    setState(() {
      _holding = true;
      _holdProgress = 0.0;
    });
    const totalSteps = 60; // 60 * 20 ms = 1200 ms (matches Qt SafeLock)
    int step = 0;
    _holdTimer = Timer.periodic(const Duration(milliseconds: 20), (t) {
      step++;
      if (!mounted || !_holding) {
        t.cancel();
        return;
      }
      if (step >= totalSteps) {
        t.cancel();
        setState(() {
          _holding = false;
          _holdProgress = 1.0;
        });
        widget.onUnlock();
      } else {
        setState(() => _holdProgress = step / totalSteps);
      }
    });
  }

  void _cancelHold() {
    _holdTimer?.cancel();
    if (_holding || _holdProgress > 0.0) {
      setState(() {
        _holding = false;
        _holdProgress = 0.0;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final st = widget.state;
    final totalLive = (st.streaming ? 1 : 0) + widget.extraLiveCount;
    final anyLive = totalLive > 0;
    final rec = st.recording;

    final String badgeText;
    final Color badgeColor;
    if (anyLive && rec) {
      badgeText = totalLive > 1
          ? '● LIVE ×$totalLive  ·  ● RECORDING  ·  SCREEN LOCKED'
          : '● LIVE  ·  ● RECORDING  ·  SCREEN LOCKED';
      badgeColor = const Color(0xFFF87171);
    } else if (anyLive) {
      badgeText = totalLive > 1
          ? '● LIVE ×$totalLive  ·  SCREEN LOCKED'
          : '● LIVE  ·  SCREEN LOCKED';
      badgeColor = const Color(0xFFF87171);
    } else if (rec) {
      badgeText = '● RECORDING  ·  SCREEN LOCKED';
      badgeColor = const Color(0xFFFBBF24);
    } else {
      badgeText = 'SAFE LIVE MODE  ·  TOUCHES LOCKED';
      badgeColor = const Color(0xFF60A5FA);
    }

    if (_blackout) {
      return Semantics(
        label: 'Tap to show lock controls',
        child: GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: () {
            setState(() => _blackout = false);
            _startClock();
          },
          child: const ColoredBox(color: Colors.black, child: SizedBox.expand()),
        ),
      );
    }
    final dim = widget.dimScreen;
    final textAlpha = dim ? 0.78 : 1.0;
    final drift = _driftOffsets[(_elapsedSecs ~/ 60) % _driftOffsets.length];

    final healthParts = <String>[if (st.appVersion.isNotEmpty) st.appVersion];
    if (st.battery >= 0) {
      healthParts.add('Battery: ${st.battery}%${st.charging ? "+" : ""}');
    }
    if (st.tempC > 0) {
      healthParts.add('Temp: ${st.tempC.toStringAsFixed(1)} °C');
    }
    if (st.fps > 0) {
      healthParts.add('${st.fps.round()} FPS');
    }
    if (st.streaming && st.streamBitrateKbps > 0) {
      healthParts.add('${st.streamBitrateKbps.round()} kbps');
    }

    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: () {},
      child: Material(
        color: dim ? Colors.black : const Color(0xFF020617),
        child: SafeArea(
          child: Center(
            child: SingleChildScrollView(
              padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 20),
              child: Transform.translate(
                offset: drift,
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 460),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 14,
                          vertical: 6,
                        ),
                        decoration: BoxDecoration(
                          color: badgeColor.withValues(alpha: 0.16),
                          borderRadius: BorderRadius.circular(999),
                          border: Border.all(
                            color: badgeColor.withValues(alpha: 0.7),
                          ),
                        ),
                        child: Text(
                          badgeText,
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            color: badgeColor.withValues(alpha: textAlpha),
                            fontWeight: FontWeight.w700,
                            fontSize: 12,
                          ),
                        ),
                      ),
                      const SizedBox(height: 14),
                      Text(
                        _clockText,
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          color: const Color(
                            0xFFF8FAFC,
                          ).withValues(alpha: textAlpha),
                          fontSize: 44,
                          fontWeight: FontWeight.w700,
                          fontFeatures: const [FontFeature.tabularFigures()],
                        ),
                      ),
                      if (st.streaming || st.recording) ...[
                        const SizedBox(height: 10),
                        Wrap(
                          spacing: 10,
                          runSpacing: 6,
                          alignment: WrapAlignment.center,
                          children: [
                            if (st.streaming)
                              _lockTimerChip(
                                'LIVE ${formatDurationHms(st.streamSec)}',
                                const Color(0xFFF87171),
                                textAlpha,
                              ),
                            if (st.recording)
                              _lockTimerChip(
                                'REC ${formatDurationHms(st.recSec)}',
                                const Color(0xFFFBBF24),
                                textAlpha,
                              ),
                          ],
                        ),
                      ],
                      if (st.activeScene.isNotEmpty) ...[
                        const SizedBox(height: 12),
                        Text(
                          'Active scene: ${st.activeScene}',
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            color: const Color(
                              0xFF94A3B8,
                            ).withValues(alpha: textAlpha),
                            fontSize: 15,
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                      ],
                      if (healthParts.isNotEmpty) ...[
                        const SizedBox(height: 8),
                        Text(
                          healthParts.join('  ·  '),
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            color: const Color(
                              0xFFCBD5E1,
                            ).withValues(alpha: textAlpha),
                            fontSize: 13,
                          ),
                        ),
                      ],
                      const SizedBox(height: 18),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 6,
                        ),
                        decoration: BoxDecoration(
                          color: const Color(
                            0xFF0F172A,
                          ).withValues(alpha: dim ? 0.55 : 0.85),
                          borderRadius: BorderRadius.circular(14),
                          border: Border.all(
                            color: const Color(
                              0xFF334155,
                            ).withValues(alpha: 0.6),
                          ),
                        ),
                        child: Column(
                          children: [
                            CheckboxListTile(
                              dense: true,
                              contentPadding: const EdgeInsets.symmetric(
                                horizontal: 4,
                              ),
                              controlAffinity: ListTileControlAffinity.leading,
                              value: widget.pausePreview,
                              onChanged: (v) =>
                                  widget.onPausePreviewChanged(v ?? true),
                              title: Text(
                                'Pause main preview',
                                style: TextStyle(
                                  color: const Color(
                                    0xFFE2E8F0,
                                  ).withValues(alpha: textAlpha),
                                  fontSize: 13,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                              subtitle: Text(
                                'Save GPU, battery, and heat (streaming and recording remain active)',
                                style: TextStyle(
                                  color: const Color(
                                    0xFF94A3B8,
                                  ).withValues(alpha: textAlpha),
                                  fontSize: 11,
                                ),
                              ),
                            ),
                            TextButton.icon(
                              onPressed: () {
                                if (!widget.dimScreen) widget.onDimScreenChanged(true);
                                if (!widget.pausePreview) widget.onPausePreviewChanged(true);
                                _clockTimer?.cancel();
                                setState(() => _blackout = true);
                              },
                              icon: const Icon(Icons.brightness_1),
                              label: const Text('Black screen · tap to return'),
                            ),
                            CheckboxListTile(
                              dense: true,
                              contentPadding: const EdgeInsets.symmetric(
                                horizontal: 4,
                              ),
                              controlAffinity: ListTileControlAffinity.leading,
                              value: widget.dimScreen,
                              onChanged: (v) =>
                                  widget.onDimScreenChanged(v ?? true),
                              title: Text(
                                'Dim brightness to minimum (black OLED)',
                                style: TextStyle(
                                  color: const Color(
                                    0xFFE2E8F0,
                                  ).withValues(alpha: textAlpha),
                                  fontSize: 13,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                              subtitle: Text(
                                'Ideal for long events on a tripod or in your pocket',
                                style: TextStyle(
                                  color: const Color(
                                    0xFF94A3B8,
                                  ).withValues(alpha: textAlpha),
                                  fontSize: 11,
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 20),
                      Listener(
                        onPointerDown: (_) => _startHold(),
                        onPointerUp: (_) => _cancelHold(),
                        onPointerCancel: (_) => _cancelHold(),
                        child: ClipRRect(
                          borderRadius: BorderRadius.circular(28),
                          child: Container(
                            width: double.infinity,
                            height: 56,
                            decoration: BoxDecoration(
                              color: const Color(
                                0xFF1E293B,
                              ).withValues(alpha: 0.9),
                              borderRadius: BorderRadius.circular(28),
                              border: Border.all(
                                width: 1.2,
                                color: _holding
                                    ? const Color(0xFF60A5FA)
                                    : const Color(
                                        0xFF94A3B8,
                                      ).withValues(alpha: 0.5),
                              ),
                            ),
                            child: Stack(
                              alignment: Alignment.center,
                              children: [
                                if (_holdProgress > 0.0)
                                  Align(
                                    alignment: Alignment.centerLeft,
                                    child: FractionallySizedBox(
                                      widthFactor: _holdProgress.clamp(
                                        0.0,
                                        1.0,
                                      ),
                                      heightFactor: 1.0,
                                      child: Container(
                                        color: const Color(
                                          0xFF1D4ED8,
                                        ).withValues(alpha: 0.85),
                                      ),
                                    ),
                                  ),
                                Padding(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 18,
                                  ),
                                  child: Row(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      Icon(
                                        _holding
                                            ? Icons.lock_open_rounded
                                            : Icons.lock_outline_rounded,
                                        size: 18,
                                        color: Colors.white.withValues(
                                          alpha: textAlpha,
                                        ),
                                      ),
                                      const SizedBox(width: 8),
                                      Flexible(
                                        child: Text(
                                          _holding
                                              ? 'Holding... release to cancel'
                                              : 'Press and hold for 1.2 s to unlock',
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: TextStyle(
                                            color: Colors.white.withValues(
                                              alpha: textAlpha,
                                            ),
                                            fontSize: 14,
                                            fontWeight: FontWeight.w700,
                                          ),
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }

  Widget _lockTimerChip(String label, Color color, double alpha) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.18),
        borderRadius: BorderRadius.circular(999),
        border: Border.all(color: color.withValues(alpha: 0.75)),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: color.withValues(alpha: alpha),
          fontSize: 11.5,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}
