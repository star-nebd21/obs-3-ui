// SPDX-License-Identifier: GPL-2.0-or-later
import 'dart:async';
import 'package:flutter/material.dart';
import '../services/obs_bridge.dart';
import '../theme/obs_theme.dart';
import 'studio_pro_widgets.dart';
import 'studio_sheets.dart';
import 'touch_crop_editor.dart';

/// An empty scene opens the current output as a read-only preview.
class VerticalEditor extends StatefulWidget {
  const VerticalEditor({
    super.key,
    required this.bridge,
    required this.palette,
    required this.scene,
  });
  final ObsBridge bridge;
  final ObsThemePalette palette;
  final String scene;
  @override
  State<VerticalEditor> createState() => _VerticalEditorState();
}

class _VerticalEditorState extends State<VerticalEditor>
    with WidgetsBindingObserver {
  List<ObsSourceItem> _layers = [];
  List<String> _inputs = [];
  int? _selected;
  int? _texture;
  bool _guides = false;
  bool _loading = true;
  int _generation = 0;
  int _detailRequest = 0;
  bool get _edit => widget.scene.isNotEmpty;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _attach();
  }

  Future<void> _attach() async {
    final generation = ++_generation;
    final id = await widget.bridge.attachStudioPreview(
      width: 360,
      height: 640,
      verticalScene: widget.scene,
    );
    if (!mounted || generation != _generation) return;
    setState(() {
      _texture = id;
      _loading = false;
    });
    if (_edit) await _load();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      if (_texture == null) _attach();
    } else if (state == AppLifecycleState.paused) {
      _generation++;
      setState(() {
        _texture = null;
        _loading = true;
      });
      unawaited(widget.bridge.detachStudioPreview());
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    // The parent owns the preview slot and detaches it before restoring Studio.
    super.dispose();
  }

  Future<Map<String, dynamic>> _call(
    String action, [
    Map<String, dynamic> data = const {},
  ]) async {
    final result = await widget.bridge.sceneSourceAction({
      'action': action,
      'verticalScene': widget.scene,
      ...data,
    });
    if (mounted && result['ok'] != true) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            result['error'] ?? 'Could not edit the vertical layer.',
          ),
        ),
      );
    }
    return result;
  }

  Future<void> _load({bool newest = false}) async {
    final request = ++_detailRequest;
    final result = await _call('vertical_details');
    if (!mounted || request != _detailRequest || result['ok'] != true) return;
    setState(() {
      _layers = (result['sources'] as List? ?? const [])
          .whereType<Map<String, dynamic>>()
          .map(ObsSourceItem.fromJson)
          .toList();
      _inputs =
          (result['inputs'] as List? ?? const []).whereType<String>().toList()
            ..sort();
      if (newest || !_layers.any((l) => l.id == _selected)) {
        _selected = _layers.lastOrNull?.id;
      }
    });
  }

  Future<void> _change(String action, Map<String, dynamic> data) async {
    final result = await _call(action, data);
    if (!mounted || result['ok'] != true) return;
    if (result['id'] is int) _selected = result['id'];
    if (data['save'] != false) await _load(newest: action == 'add_source');
  }

  Future<void> _properties(String name) async {
    await showDynamicPropertiesSheet(
      context: context,
      bridge: widget.bridge,
      palette: widget.palette,
      sourceName: name,
    );
    if (mounted) await _load();
  }

  Future<void> _add() async {
    final name = await showAddSourceSheet(
      context: context,
      bridge: widget.bridge,
      palette: widget.palette,
      verticalScene: widget.scene,
    );
    if (!mounted || name == null) return;
    await _load(newest: true);
    if (mounted) await _properties(name);
  }

  Future<void> _reuse() async {
    final name = await showDialog<String>(
      context: context,
      builder: (ctx) => SimpleDialog(
        title: const Text('Use existing source'),
        children: [
          for (final name in _inputs)
            SimpleDialogOption(
              onPressed: () => Navigator.pop(ctx, name),
              child: Text(name),
            ),
        ],
      ),
    );
    if (name != null && mounted) {
      await _change('add_source', {'existing': name});
    }
  }

  Future<void> _remove(ObsSourceItem item) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Remove ${item.name} from this layout?'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Remove'),
          ),
        ],
      ),
    );
    if (confirmed == true && mounted) {
      await _change('remove_source', {'id': item.id});
    }
  }

  Future<void> _numbers(ObsSourceItem item, bool perspective) async {
    final values = <String, double>{};
    final fields = <String, (String, double, double)>{};
    var enabled = true;
    if (perspective) {
      final data = await _call('vertical_perspective', {'id': item.id});
      if (!mounted || data['ok'] != true) return;
      fields.addAll({
        'pitch': ('Tilt X', -65, 65),
        'yaw': ('Rotation Y', -65, 65),
        'roll': ('Rotation Z', -180, 180),
        'zoom': ('Scale %', 25, 175),
      });
      for (final key in fields.keys) {
        values[key] = (data[key] as num).toDouble();
      }
      enabled = data['enabled'] == true;
    } else {
      fields.addAll({
        'posX': ('Position X', -3840, 3840),
        'posY': ('Position Y', -4320, 4320),
        'rot': ('Rotation', -360, 360),
      });
      values.addAll({'posX': item.posX, 'posY': item.posY, 'rot': item.rot});
      if (item.boundsType != 0) {
        fields.addAll({
          'boundsW': ('Width', 16, 7680),
          'boundsH': ('Height', 16, 4320),
        });
        values.addAll({'boundsW': item.boundsW, 'boundsH': item.boundsH});
      } else {
        fields.addAll({
          'scaleX': ('Scale X', -20, 20),
          'scaleY': ('Scale Y', -20, 20),
        });
        values.addAll({'scaleX': item.scaleX, 'scaleY': item.scaleY});
      }
    }
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (_, update) => AlertDialog(
          scrollable: true,
          title: Text(perspective ? '3D Perspective' : 'Framing'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (perspective)
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Enable'),
                  value: enabled,
                  onChanged: (v) => update(() => enabled = v),
                ),
              for (final field in fields.entries)
                Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: TextFormField(
                    initialValue: values[field.key]!.toStringAsFixed(2),
                    keyboardType: const TextInputType.numberWithOptions(
                      decimal: true,
                      signed: true,
                    ),
                    decoration: InputDecoration(labelText: field.value.$1),
                    onChanged: (text) {
                      final value = double.tryParse(text.replaceAll(',', '.'));
                      if (value != null && value.isFinite) {
                        values[field.key] = value.clamp(
                          field.value.$2,
                          field.value.$3,
                        );
                      }
                    },
                  ),
                ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx),
              child: const Text('Cancel'),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('Apply'),
            ),
          ],
        ),
      ),
    );
    if (confirmed == true && mounted) {
      await _change(perspective ? 'vertical_perspective' : 'transform_set', {
        'id': item.id,
        if (perspective) 'enabled': enabled,
        ...values,
      });
    }
  }

  Widget _preview({bool interactive = true}) {
    return Center(
      child: AspectRatio(
        aspectRatio: 9 / 16,
        child: ColoredBox(
          color: Colors.black,
          child: Stack(
            fit: StackFit.expand,
            children: [
              if (_texture != null)
                Texture(textureId: _texture!)
              else if (_loading)
                const Center(child: CircularProgressIndicator())
              else
                Center(
                  child: TextButton(
                    onPressed: _attach,
                    child: const Text('Retry preview'),
                  ),
                ),
              if (_guides)
                IgnorePointer(
                  child: FractionallySizedBox(
                    widthFactor: .8,
                    heightFactor: .8,
                    child: DecoratedBox(
                      decoration: BoxDecoration(
                        border: Border.all(color: Colors.white70),
                      ),
                    ),
                  ),
                ),
              if (_edit && interactive && _texture != null)
                CanvasTransformOverlay(
                  sources: _layers,
                  baseW: 720,
                  baseH: 1280,
                  selectedId: _selected,
                  onSelect: (id) => setState(() => _selected = id),
                  onTransformDelta: (id, dx, dy, scale, save) =>
                      _change('transform_delta', {
                        'id': id,
                        'dx': dx,
                        'dy': dy,
                        'scaleFactor': scale,
                        'save': save,
                      }),
                ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _tools(ObsSourceItem item) {
    final id = item.id;
    return Wrap(
      spacing: 4,
      children: [
        if (!item.locked) ...[
          ActionChip(
            label: const Text('Crop'),
            onPressed: () => showTouchCropEditor(
              context: context,
              bridge: widget.bridge,
              palette: widget.palette,
              source: item,
              scene: widget.scene,
              vertical: true,
              onUpdated: _load,
              preview: _preview(interactive: false),
            ),
          ),
          ActionChip(
            label: const Text('Framing'),
            onPressed: () => _numbers(item, false),
          ),
          for (final preset in [
            ('center', 'Center'),
            ('fit', 'Fit'),
            ('stretch', 'Stretch'),
            ('rot90', 'Rotate 90°'),
            ('flip_h', 'Flip H'),
            ('flip_v', 'Flip V'),
            ('reset', 'Reset'),
          ])
            ActionChip(
              label: Text(preset.$2),
              onPressed: () =>
                  _change('transform_preset', {'id': id, 'preset': preset.$1}),
            ),
          ActionChip(
            label: const Text('3D Perspective'),
            onPressed: () => _numbers(item, true),
          ),
        ],
        for (final dir in [('up', 'Move up'), ('down', 'Move down')])
          ActionChip(
            label: Text(dir.$2),
            onPressed: () =>
                _change('move_source_order', {'id': id, 'direction': dir.$1}),
          ),
        ActionChip(
          label: const Text('Properties'),
          onPressed: () => _properties(item.name),
        ),
        ActionChip(
          label: const Text('Filters'),
          onPressed: () => showSourceFiltersSheet(
            context: context,
            bridge: widget.bridge,
            palette: widget.palette,
            sourceName: item.name,
          ),
        ),
        ActionChip(label: const Text('Remove'), onPressed: () => _remove(item)),
      ],
    );
  }

  Widget _controls() {
    final item = _layers.where((layer) => layer.id == _selected).firstOrNull;
    return ListView(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
      children: [
        Wrap(
          spacing: 8,
          children: [
            FilledButton.icon(
              onPressed: _add,
              icon: const Icon(Icons.add, size: 16),
              label: const Text('New source'),
            ),
            OutlinedButton(
              onPressed: _inputs.isEmpty ? null : _reuse,
              child: const Text('Use existing'),
            ),
          ],
        ),
        if (_layers.isEmpty)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 12),
            child: Text('Add a source to get started.'),
          ),
        for (final layer in _layers.reversed)
          ListTile(
            contentPadding: EdgeInsets.zero,
            dense: true,
            selected: layer.id == _selected,
            selectedTileColor: widget.palette.primaryLight.withValues(
              alpha: .12,
            ),
            onTap: () => setState(() => _selected = layer.id),
            title: Text(layer.name, overflow: TextOverflow.ellipsis),
            leading: IconButton(
              tooltip: layer.visible ? 'Hide' : 'Show',
              onPressed: () => _change('set_source_visible', {
                'id': layer.id,
                'visible': !layer.visible,
              }),
              icon: Icon(
                layer.visible ? Icons.visibility : Icons.visibility_off,
                size: 19,
              ),
            ),
            trailing: IconButton(
              tooltip: layer.locked ? 'Unlock' : 'Lock',
              onPressed: () => _change('set_source_locked', {
                'id': layer.id,
                'locked': !layer.locked,
              }),
              icon: Icon(layer.locked ? Icons.lock : Icons.lock_open, size: 19),
            ),
          ),
        if (item != null) ...[
          if (!item.locked)
            Row(
              children: [
                IconButton(
                  tooltip: 'Decrease',
                  onPressed: () => _change('transform_delta', {
                    'id': item.id,
                    'scaleFactor': .9,
                    'save': true,
                  }),
                  icon: const Icon(Icons.remove),
                ),
                Expanded(
                  child: Text(
                    'Width ${(item.w / 7.2).round()}%',
                    textAlign: TextAlign.center,
                  ),
                ),
                IconButton(
                  tooltip: 'Enlarge',
                  onPressed: () => _change('transform_delta', {
                    'id': item.id,
                    'scaleFactor': 1.1,
                    'save': true,
                  }),
                  icon: const Icon(Icons.add),
                ),
              ],
            ),
          _tools(item),
        ],
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 8),
          child: Text(
            'Framing and visibility are independent. Properties and filters are shared for reused sources.',
            style: TextStyle(fontSize: 12, color: widget.palette.textMuted),
          ),
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: widget.palette.bgBase,
    appBar: AppBar(
      title: Text(
        _edit ? widget.scene : 'Vertical output 9:16',
        style: const TextStyle(fontSize: 16),
      ),
      actions: [
        IconButton(
          tooltip: 'Safe guides',
          onPressed: () => setState(() => _guides = !_guides),
          icon: Icon(_guides ? Icons.grid_on : Icons.grid_off),
        ),
      ],
    ),
    body: SafeArea(
      child: !_edit
          ? _preview()
          : LayoutBuilder(
              builder: (_, box) {
                final wide = box.maxWidth > box.maxHeight;
                return Flex(
                  direction: wide ? Axis.horizontal : Axis.vertical,
                  children: [
                    Expanded(flex: wide ? 2 : 5, child: _preview()),
                    Expanded(flex: wide ? 3 : 4, child: _controls()),
                  ],
                );
              },
            ),
    ),
  );
}
