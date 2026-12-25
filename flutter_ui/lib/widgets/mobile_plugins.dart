// SPDX-License-Identifier: GPL-2.0-or-later
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

const _channel = MethodChannel('org.obsandroid.port/studio');

Future<void> showMobilePlugins(
  BuildContext context,
  List<String> scenes,
  List<String> audio,
) async {
  final state =
      await _channel.invokeMapMethod<String, dynamic>('mobilePluginState') ??
      {};
  if (!context.mounted) return;
  await showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    backgroundColor: const Color(0xff101825),
    builder: (context) => FractionallySizedBox(
      heightFactor: .91,
      child: Theme(
        data: ThemeData.dark(useMaterial3: true),
        child: _Controls(state: state, scenes: scenes, audio: audio),
      ),
    ),
  );
}

class _Controls extends StatefulWidget {
  const _Controls({
    required this.state,
    required this.scenes,
    required this.audio,
  });
  final Map<String, dynamic> state;
  final List<String> scenes, audio;
  @override
  State<_Controls> createState() => _ControlsState();
}

class _ControlsState extends State<_Controls> {
  late final values = Map<String, dynamic>.from(widget.state)
    ..remove('devices')
    ..remove('connected');
  late final devices = {
    for (final d in widget.state['devices'] as List)
      d['key'] as String: d['label'] as String,
  };
  String get mode => values['mode'] ?? 'off';
  bool busy = false;
  String error = '';
  Widget choice(
    String key,
    String label,
    List<String> items, {
    Map<String, String>? names,
  }) {
    final options = items.toSet();
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: DropdownButtonFormField<String>(
        key: ValueKey(key),
        isExpanded: true,
        initialValue: options.contains(values[key]) ? values[key] : null,
        decoration: InputDecoration(
          labelText: label,
          border: const OutlineInputBorder(),
        ),
        items: [
          for (final item in options)
            DropdownMenuItem(
              value: item,
              child: Text(
                names?[item] ?? item,
                overflow: TextOverflow.ellipsis,
              ),
            ),
        ],
        onChanged: (s) => setState(() => values[key] = s),
      ),
    );
  }

  Widget toggle(String key, String title, String detail) => SwitchListTile(
    contentPadding: EdgeInsets.zero,
    title: Text(title),
    subtitle: Text(detail),
    value: values[key] == true,
    onChanged: (v) => setState(() => values[key] = v),
  );
  Widget number(String key, String label, int initial, int min, int max) =>
      TextFormField(
        key: ValueKey(key),
        decoration: InputDecoration(labelText: label),
        initialValue: '${values[key] ?? initial}',
        keyboardType: TextInputType.number,
        inputFormatters: [FilteringTextInputFormatter.digitsOnly],
        onChanged: (s) => values[key] = int.tryParse(s) ?? -1,
      );
  Future<void> apply() async {
    if (busy) return;
    setState(() {
      busy = true;
      error = '';
    });
    try {
      if (mode != 'off' &&
          (!widget.scenes.contains(values['sceneA']) ||
              !widget.scenes.contains(values['sceneB']) ||
              values['sceneA'] == values['sceneB'])) {
        throw 'Choose two different scenes.';
      }
      if (mode == 'voice' &&
          (!widget.audio.contains(values['inputA']) ||
              !widget.audio.contains(values['inputB']) ||
              values['inputA'] == values['inputB'])) {
        throw 'Choose two different audio channels.';
      }
      if (mode == 'midi') {
        int a = values['keyA'] ?? 60, b = values['keyB'] ?? 62;
        if (!devices.containsKey(values['device'])) {
          throw 'Connect a MIDI device and select the port.';
        }
        if (a == b || a < 0 || b < 0 || a > 127 || b > 127) {
          throw 'Use two different numbers between 0 and 127.';
        }
      }
      if (mode == 'timer' &&
          ((values['seconds'] ?? 15) < 3 || (values['seconds'] ?? 15) > 3600)) {
        throw 'Use a duration between 3 and 3600 seconds.';
      }
      await _channel.invokeMethod('mobilePluginApply', {'config': values});
      if (mounted) Navigator.pop(context);
    } catch (e) {
      if (mounted) {
        setState(() {
          busy = false;
          error = e is PlatformException ? e.message ?? e.code : '$e';
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    const modes = {
      'off': 'Off',
      'timer': 'Timer',
      'voice': 'By voice level',
      'midi': 'MIDI',
    };
    return Padding(
      padding: EdgeInsets.fromLTRB(
        18,
        12,
        18,
        MediaQuery.viewInsetsOf(context).bottom + 12,
      ),
      child: Column(
        children: [
          Row(
            children: [
              const Expanded(
                child: Text(
                  'Plugins and automation',
                  style: TextStyle(fontSize: 19, fontWeight: FontWeight.w600),
                ),
              ),
              IconButton(
                onPressed: () => Navigator.pop(context),
                icon: const Icon(Icons.close),
              ),
            ],
          ),
          Expanded(
            child: ListView(
              children: [
                const Text(
                  'The director switches the live scene. It turns off when Studio Mode closes.',
                ),
                choice(
                  'mode',
                  'Mobile Director',
                  modes.keys.toList(),
                  names: modes,
                ),
                if (mode != 'off') ...[
                  choice('sceneA', 'Scene A', widget.scenes),
                  choice('sceneB', 'Scene B', widget.scenes),
                ],
                if (mode == 'timer')
                  number(
                    'seconds',
                    'Switch every 3–3600 seconds',
                    15,
                    3,
                    3600,
                  ),
                if (mode == 'voice') ...[
                  const Text(
                    'Uses two active microphones. Switching requires sustained speech and a 5 dB difference.',
                  ),
                  choice('inputA', 'Microphone A', widget.audio),
                  choice('inputB', 'Microphone B', widget.audio),
                ],
                if (mode == 'midi') ...[
                  if (devices.isEmpty)
                    const Text(
                      'Connect a MIDI controller and reopen the panel.',
                    ),
                  choice(
                    'device',
                    'MIDI port',
                    devices.keys.toList(),
                    names: devices,
                  ),
                  const Text('Note, program, or MIDI control (0–127).'),
                  Row(
                    children: [
                      Expanded(child: number('keyA', 'A', 60, 0, 127)),
                      const SizedBox(width: 12),
                      Expanded(child: number('keyB', 'B', 62, 0, 127)),
                    ],
                  ),
                ],
                toggle(
                  'alerts',
                  'Thermal warnings',
                  'Warns when thermal risk rises without changing the bitrate.',
                ),
                toggle(
                  'reconnect',
                  'Fast SRT and RIST reconnection',
                  'Retries an interrupted output when Android reconnects to the network.',
                ),
                const Divider(),
                const ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(Icons.closed_caption_outlined),
                  title: Text('LocalVocal'),
                  subtitle: Text(
                    'Create a Text source. In the microphone filters, add LocalVocal and select that source as the destination.',
                  ),
                ),
                const ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(Icons.tune),
                  title: Text('Shader and audio monitor'),
                  subtitle: Text(
                    'Add GPU Shader Filter to a video source or Audio Monitor to an audio source.',
                  ),
                ),
                const ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(Icons.router_outlined),
                  title: Text('Network and macros'),
                  subtitle: Text(
                    'SRTLA is under Production Tools → Outputs. In Qt, open Tools for advanced macros and OMT output. Requires modules included in the APK.',
                  ),
                ),
              ],
            ),
          ),
          if (error.isNotEmpty)
            Text(error, style: const TextStyle(color: Colors.orangeAccent)),
          SizedBox(
            width: double.infinity,
            child: FilledButton(
              onPressed: busy ? null : apply,
              child: const Text('Apply to this session'),
            ),
          ),
        ],
      ),
    );
  }
}
