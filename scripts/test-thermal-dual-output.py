# SPDX-License-Identifier: GPL-2.0-or-later
"""Reproducible isolated dual-output thermal & CPU profiler for org.obsandroid.port.egmtest.

Measures horizontal + vertical simultaneous RTMP streams to local 127.0.0.1 FFmpeg
framecrc receivers (without recording video/audio), separates CPU for test main,
test GeckoView child processes, and original app, and parses HAL thermal sensors.
"""
import argparse
import csv
import http.server
import json
import os
from pathlib import Path
import re
import shutil
import socket
import statistics
import subprocess
import threading
import time

ROOT = Path(__file__).resolve().parents[1]
ISOLATED_PACKAGE = 'org.obsandroid.port.egmtest'
ORIG_PACKAGE = 'org.obsandroid.port'


def pick_free_port(exclude=()):
    for _ in range(32):
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
            s.bind(('127.0.0.1', 0))
            port = s.getsockname()[1]
            if port not in exclude and port >= 15000:
                return port
    raise RuntimeError('Could not allocate free loopback port')


def parse_thermal_hal(text):
    """Parse Thermal Status and Current temperatures from HAL (ignoring Cached)."""
    status = None
    m = re.search(r'Thermal Status:\s*(\d+)', text)
    if m:
        status = int(m.group(1))
    temps = {}
    in_current = False
    for line in text.splitlines():
        if 'Current temperatures from HAL:' in line:
            in_current = True
            continue
        if in_current:
            if not line.startswith('\t') and not line.startswith('  '):
                break
            tm = re.search(r'mValue=([-0-9.]+),\s*mType=\d+,\s*mName=([A-Za-z0-9_]+)', line)
            if tm:
                try:
                    temps[tm.group(2)] = float(tm.group(1))
                except ValueError:
                    pass
    return status, temps


def parse_battery(text):
    info = {}
    for line in text.splitlines():
        s = line.strip()
        if s.startswith('temperature:'):
            try:
                info['battery_c'] = int(s.split(':', 1)[1].strip()) / 10.0
            except ValueError:
                pass
        elif s.startswith('level:'):
            try:
                info['level'] = int(s.split(':', 1)[1].strip())
            except ValueError:
                pass
        elif s.startswith('status:'):
            try:
                info['status'] = int(s.split(':', 1)[1].strip())
            except ValueError:
                pass
        elif s.startswith('USB powered:'):
            info['usb'] = s.split(':', 1)[1].strip().lower() == 'true'
        elif s.startswith('AC powered:'):
            info['ac'] = s.split(':', 1)[1].strip().lower() == 'true'
    return info


def parse_framecrc(path):
    """Parse FFmpeg framecrc output for frame count, timebase, max gap ms, per-minute counts."""
    tb_num, tb_den = 1, 1000
    pts_ms = []
    if not path.exists():
        return {'frames': 0, 'max_gap_ms': None, 'per_minute': []}
    with path.open('r', encoding='utf-8', errors='replace') as f:
        for line in f:
            if line.startswith('#tb 0:'):
                frac = line.split(':', 1)[1].strip()
                if '/' in frac:
                    a, b = frac.split('/', 1)
                    tb_num, tb_den = int(a), int(b)
            elif line.startswith('0,'):
                parts = [p.strip() for p in line.split(',')]
                if len(parts) >= 3:
                    try:
                        dts = int(parts[1])
                        pts_ms.append(dts * 1000.0 * tb_num / tb_den)
                    except ValueError:
                        pass
    if not pts_ms:
        return {'frames': 0, 'max_gap_ms': None, 'per_minute': []}
    t0 = pts_ms[0]
    gaps = [pts_ms[i] - pts_ms[i - 1] for i in range(1, len(pts_ms))]
    per_min = {}
    for t in pts_ms:
        m = int(max(0.0, (t - t0)) // 60000.0)
        per_min[m] = per_min.get(m, 0) + 1
    max_min = max(per_min.keys(), default=0)
    return {
        'frames': len(pts_ms),
        'duration_s': round((pts_ms[-1] - t0) / 1000.0, 2) if len(pts_ms) > 1 else 0.0,
        'max_gap_ms': round(max(gaps), 2) if gaps else 0.0,
        'p99_gap_ms': round(sorted(gaps)[int(len(gaps) * 0.99)], 2) if gaps else 0.0,
        'per_minute': [per_min.get(i, 0) for i in range(max_min + 1)],
    }


SYNTHETIC_CHAT_HTML = """<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Live Chat (Synthetic)</title>
<style>
body{margin:0;background:#12141a;color:#e8edf5;font-family:system-ui,sans-serif;overflow:hidden}
header{padding:10px 12px;background:#1c202a;border-bottom:1px solid #2c3344;display:flex;justify-content:space-between;align-items:center;font-size:13px}
.badge{background:#d92d20;color:#fff;padding:2px 8px;border-radius:999px;font-weight:700;font-size:11px}
#ticker{height:6px;background:#222836;overflow:hidden}
#bar{height:100%;width:35%;background:linear-gradient(90deg,#3b82f6,#10b981);will-change:transform}
#feed{height:calc(100vh - 56px);overflow-y:auto;padding:8px 10px;box-sizing:border-box}
.msg{padding:6px 8px;margin-bottom:6px;border-radius:8px;background:#1a1e28;font-size:13px;line-height:1.35}
.u{font-weight:700;margin-right:6px}
</style></head><body>
<header><span>Live chat · local test</span><span class="badge" id="cnt">0 msgs</span></header>
<div id="ticker"><div id="bar"></div></div>
<div id="feed"></div>
<script>
const users=['Anna','Carlos','Lucy','Matthew','Sophia','Diego','Valerie','Thomas'];
const colors=['#60a5fa','#34d399','#f472b6','#fbbf24','#a78bfa','#fb7185'];
const texts=[
  'Greetings from Asunción! It looks clear in vertical and horizontal.',
  'Good audio and good lighting today.',
  'Testing continuous live chat updates.',
  'What time does the next segment start?',
  'Excellent frame stability in the stream.',
  'Test message with emojis 🎬🔥✅'
];
const feed=document.getElementById('feed'), cnt=document.getElementById('cnt'), bar=document.getElementById('bar');
let n=0, phase=0;
function addMsg(){
  n++;
  const d=document.createElement('div');
  d.className='msg';
  const u=users[n%users.length], c=colors[n%colors.length], t=texts[n%texts.length];
  d.innerHTML='<span class="u" style="color:'+c+'">'+u+'</span><span>#'+n+' · '+t+'</span>';
  feed.appendChild(d);
  while(feed.children.length>40) feed.removeChild(feed.firstChild);
  feed.scrollTop=feed.scrollHeight;
  cnt.textContent=n+' msgs';
}
for(let i=0;i<12;i++) addMsg();
setInterval(addMsg, 500);
function tick(){
  phase=(phase+1.8)%200;
  const x=phase<=100?phase:(200-phase);
  bar.style.transform='translateX('+(x*2)+'%)';
  requestAnimationFrame(tick);
}
requestAnimationFrame(tick);
</script></body></html>
"""


def start_chat_server(port):
    class Handler(http.server.BaseHTTPRequestHandler):
        def do_GET(self):
            body = SYNTHETIC_CHAT_HTML.encode('utf-8')
            self.send_response(200)
            self.send_header('Content-Type', 'text/html; charset=utf-8')
            self.send_header('Content-Length', str(len(body)))
            self.send_header('Cache-Control', 'no-store')
            self.end_headers()
            self.wfile.write(body)

        def log_message(self, fmt, *args):
            pass

    srv = http.server.ThreadingHTTPServer(('127.0.0.1', port), Handler)
    th = threading.Thread(target=srv.serve_forever, daemon=True)
    th.start()
    return srv


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--package', default=ISOLATED_PACKAGE)
    parser.add_argument('--label', default='trial')
    parser.add_argument('--seconds', type=int, default=600)
    parser.add_argument('--h-port', type=int, default=0)
    parser.add_argument('--v-port', type=int, default=0)
    parser.add_argument('--chat-port', type=int, default=0,
                        help='Optional local loopback port serving synthetic chat HTML')
    parser.add_argument('--tap-after-ready', default='',
                        help='Optional x,y tap after local servers/reverses are ready (e.g. open Paneles tab)')
    parser.add_argument('--auto-start-streams', action='store_true',
                        help='Use ThermalTelemetryReceiver loopback-guarded start_both/stop_all')
    parser.add_argument('--output-dir', default='')
    args = parser.parse_args()

    if args.package != ISOLATED_PACKAGE:
        parser.error(f'--package must be {ISOLATED_PACKAGE}; never target production app')
    if not 10 <= args.seconds <= 3600:
        parser.error('--seconds must be between 10 and 3600')
    ffmpeg = shutil.which('ffmpeg')
    if not ffmpeg:
        raise RuntimeError('ffmpeg not found in PATH')
    adb = shutil.which('adb')
    if not adb:
        sdk = os.environ.get('ANDROID_SDK_ROOT', str(Path(os.environ['LOCALAPPDATA']) / 'Android/Sdk'))
        adb = str(Path(sdk) / 'platform-tools/adb.exe')

    base = [adb, '-s', args.serial]

    def adb_cmd(*words, check=True, timeout=15):
        res = subprocess.run(base + list(words), stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout)
        if check and res.returncode != 0:
            raise RuntimeError(f'adb {words} failed: {res.stderr.decode(errors="replace")}')
        return res

    h_port = args.h_port or pick_free_port()
    v_port = args.v_port or pick_free_port(exclude=(h_port,))

    out_dir = Path(args.output_dir) if args.output_dir else (
        ROOT / 'out' / f'thermal-{args.label}-{time.strftime("%Y%m%d-%H%M%S")}'
    )
    out_dir.mkdir(parents=True, exist_ok=True)

    created_reverses = []
    chat_server = None
    h_proc = None
    v_proc = None
    h_csv_f = h_log_f = v_csv_f = v_log_f = None

    def collect_cpu_snapshot():
        # Fast single shell call: ps -A filters only obsandroid processes (~50ms vs 18s /proc scan)
        cmd = (
            'getconf CLK_TCK; cat /proc/uptime; '
            "ps -A -o PID,RSS,ARGS | grep -E '^[[:space:]]*[0-9]+[[:space:]]+[0-9]+[[:space:]]+org\\.obsandroid\\.port' | "
            'while read pid rss name; do '
            '  [ -r "/proc/$pid/stat" ] || continue; '
            '  echo "PROC $pid $rss $name"; cat "/proc/$pid/stat" 2>/dev/null; '
            'done'
        )
        raw = adb_cmd('shell', cmd, check=False).stdout.decode(errors='replace').splitlines()
        if len(raw) < 2:
            return None
        try:
            hz = int(raw[0].strip())
            uptime = float(raw[1].split()[0])
        except (ValueError, IndexError):
            return None
        procs = []
        i = 2
        while i + 1 < len(raw):
            if raw[i].startswith('PROC '):
                parts = raw[i].split(' ', 3)
                pid = int(parts[1])
                rss_kb = int(parts[2])
                name = parts[3].strip() if len(parts) > 3 else ''
                stat_line = raw[i + 1]
                try:
                    fields = stat_line.rsplit(')', 1)[1].split()
                    ticks = int(fields[11]) + int(fields[12])
                    procs.append({'pid': pid, 'name': name, 'ticks': ticks, 'rss_mb': round(rss_kb / 1024.0, 1)})
                except (ValueError, IndexError):
                    pass
                i += 2
            else:
                i += 1
        return {'hz': hz, 'uptime': uptime, 'procs': procs}

    def collect_threads_snapshot(tag):
        cmd = (
            f'echo "=== THREADS {tag} ==="; '
            "ps -A -o PID,ARGS | grep -E '^[[:space:]]*[0-9]+[[:space:]]+org\\.obsandroid\\.port' | "
            'while read pid name; do '
            '  echo "-- $name PID=$pid --"; '
            '  ps -T -p "$pid" -o TID,PCPU,TIME,CMD | sort -k3 -r | head -n 20; '
            'done'
        )
        out = adb_cmd('shell', cmd, check=False).stdout.decode(errors='replace')
        with (out_dir / 'threads.txt').open('a', encoding='utf-8') as tf:
            tf.write(out + '\n')

    try:
        # Check existing reverses to avoid conflicts
        existing = adb_cmd('reverse', '--list').stdout.decode(errors='replace')
        for p in (h_port, v_port) + ((args.chat_port,) if args.chat_port else ()):
            if f'tcp:{p} ' in existing:
                raise RuntimeError(f'Port tcp:{p} already forwarded on device')
            adb_cmd('reverse', '--no-rebind', f'tcp:{p}', f'tcp:{p}')
            created_reverses.append(f'tcp:{p}')

        if args.chat_port:
            chat_server = start_chat_server(args.chat_port)
            print(f'CHAT_SERVER http://127.0.0.1:{args.chat_port}/chat', flush=True)

        if args.tap_after_ready:
            tx, ty = [int(v.strip()) for v in args.tap_after_ready.split(',')]
            adb_cmd('shell', 'input', 'tap', str(tx), str(ty))
            time.sleep(5.0)

        # Start local FFmpeg RTMP framecrc receivers (no video/audio saved)
        h_csv_f = (out_dir / 'horizontal.csv').open('wb')
        h_log_f = (out_dir / 'horizontal.log').open('wb')
        v_csv_f = (out_dir / 'vertical.csv').open('wb')
        v_log_f = (out_dir / 'vertical.log').open('wb')
        flags = subprocess.CREATE_NO_WINDOW if os.name == 'nt' else 0
        h_proc = subprocess.Popen(
            [ffmpeg, '-hide_banner', '-loglevel', 'info', '-listen', '1',
             '-i', f'rtmp://127.0.0.1:{h_port}/live/horizontal',
             '-map', '0:v:0', '-c:v', 'copy', '-an', '-f', 'framecrc', '-'],
            stdout=h_csv_f, stderr=h_log_f, creationflags=flags)
        v_proc = subprocess.Popen(
            [ffmpeg, '-hide_banner', '-loglevel', 'info', '-listen', '1',
             '-i', f'rtmp://127.0.0.1:{v_port}/live/vertical',
             '-map', '0:v:0', '-c:v', 'copy', '-an', '-f', 'framecrc', '-'],
            stdout=v_csv_f, stderr=v_log_f, creationflags=flags)
        time.sleep(0.7)
        if h_proc.poll() is not None or v_proc.poll() is not None:
            raise RuntimeError('FFmpeg RTMP listener failed to start')
        print(f'RECEIVERS_READY h=127.0.0.1:{h_port} v=127.0.0.1:{v_port} out={out_dir}', flush=True)

        # Start in-app 2s telemetry
        adb_cmd('shell', 'am', 'broadcast', '-n',
                f'{ISOLATED_PACKAGE}/org.obsandroid.port.ThermalTelemetryReceiver',
                '-a', 'org.obsandroid.port.THERMAL_TELEMETRY',
                '--es', 'cmd', 'start', '--ei', 'interval_ms', '2000',
                '--es', 'file', 'thermal-obs.jsonl')

        if args.auto_start_streams:
            res = adb_cmd('shell', 'am', 'broadcast', '-n',
                          f'{ISOLATED_PACKAGE}/org.obsandroid.port.ThermalTelemetryReceiver',
                          '-a', 'org.obsandroid.port.THERMAL_TELEMETRY',
                          '--es', 'cmd', 'start_both')
            out_txt = res.stdout.decode(errors='replace')
            print('AUTO_START_STREAMS ' + out_txt.strip().replace('\n', ' '), flush=True)
            if 'result=1' not in out_txt:
                raise RuntimeError('Loopback dual stream start refused or failed: ' + out_txt)
            time.sleep(2.0)

        thermal_rows = []
        cpu_rows = []
        prev_cpu = None
        start_mono = time.monotonic()
        aborted_thermal = False
        thread_marks = {min(60, max(10, args.seconds // 6)), args.seconds // 2, max(10, args.seconds - 10)}
        taken_marks = set()

        with (out_dir / 'thermal.csv').open('w', newline='', encoding='utf-8') as tf, \
             (out_dir / 'cpu.csv').open('w', newline='', encoding='utf-8') as cf:
            tw = csv.writer(tf)
            cw = csv.writer(cf)
            tw.writerow(['t', 'uptime', 'BAT', 'SKIN', 'AP', 'USB', 'thermal', 'usb', 'charging', 'level', 'battery', 'focus'])
            cw.writerow(['t', 'uptime', 'test_main_pct', 'test_gecko_pct', 'orig_main_pct',
                         'gecko_procs', 'test_main_rss_mb', 'test_gecko_rss_mb', 'orig_main_rss_mb',
                         'test_main_ticks', 'test_gecko_ticks', 'orig_main_ticks'])

            next_tick = start_mono
            while True:
                now = time.monotonic()
                elapsed = now - start_mono
                if elapsed >= args.seconds:
                    break

                # Thermal + battery + focus
                combined = adb_cmd(
                    'shell',
                    'cat /proc/uptime; echo "===BAT==="; dumpsys battery | head -n 20; '
                    'echo "===THM==="; dumpsys thermalservice; '
                    'echo "===FOC==="; dumpsys window | grep -m 1 mCurrentFocus',
                    check=False
                ).stdout.decode(errors='replace')
                sections = combined.split('===BAT===')
                uptime_s = float(sections[0].strip().split()[0]) if sections[0].strip() else 0.0
                bat_part, rest = (sections[1].split('===THM===', 1) if len(sections) > 1 and '===THM===' in sections[1] else ('', ''))
                thm_part, foc_part = (rest.split('===FOC===', 1) if '===FOC===' in rest else (rest, ''))

                bat = parse_battery(bat_part)
                th_status, hal_temps = parse_thermal_hal(thm_part)
                focus = 1 if ISOLATED_PACKAGE in foc_part else 0

                row = [
                    round(elapsed, 2), round(uptime_s, 2),
                    hal_temps.get('BAT', ''), hal_temps.get('SKIN', ''),
                    hal_temps.get('AP', ''), hal_temps.get('USB', ''),
                    th_status if th_status is not None else '',
                    str(bat.get('usb', '')).lower(), bat.get('status', ''),
                    bat.get('level', ''), bat.get('battery_c', ''), focus
                ]
                tw.writerow(row)
                tf.flush()
                thermal_rows.append({
                    't': elapsed, 'uptime': uptime_s,
                    'BAT': hal_temps.get('BAT'), 'SKIN': hal_temps.get('SKIN'),
                    'AP': hal_temps.get('AP'), 'USB': hal_temps.get('USB'),
                    'thermal': th_status, 'battery_c': bat.get('battery_c'),
                    'level': bat.get('level'), 'focus': focus
                })

                # CPU breakdown
                snap = collect_cpu_snapshot()
                if snap:
                    def agg(procs):
                        tm = sum(p['ticks'] for p in procs if p['name'] == ISOLATED_PACKAGE)
                        tg = sum(p['ticks'] for p in procs if p['name'].startswith(ISOLATED_PACKAGE + ':'))
                        om = sum(p['ticks'] for p in procs if p['name'] == ORIG_PACKAGE or p['name'].startswith(ORIG_PACKAGE + ':'))
                        gcnt = sum(1 for p in procs if p['name'].startswith(ISOLATED_PACKAGE + ':'))
                        tm_rss = round(sum(p['rss_mb'] for p in procs if p['name'] == ISOLATED_PACKAGE), 1)
                        tg_rss = round(sum(p['rss_mb'] for p in procs if p['name'].startswith(ISOLATED_PACKAGE + ':')), 1)
                        om_rss = round(sum(p['rss_mb'] for p in procs if p['name'] == ORIG_PACKAGE or p['name'].startswith(ORIG_PACKAGE + ':')), 1)
                        return tm, tg, om, gcnt, tm_rss, tg_rss, om_rss

                    tm, tg, om, gcnt, tm_rss, tg_rss, om_rss = agg(snap['procs'])
                    tm_pct = tg_pct = om_pct = ''
                    if prev_cpu:
                        dt = snap['uptime'] - prev_cpu['uptime']
                        if 0.5 < dt < 30.0:
                            hz = snap['hz']
                            # Per-PID delta for accuracy when gecko child processes respawn
                            prev_map = {p['pid']: p['ticks'] for p in prev_cpu['procs']}
                            dtm = sum(max(0, p['ticks'] - prev_map.get(p['pid'], p['ticks'])) for p in snap['procs'] if p['name'] == ISOLATED_PACKAGE)
                            dtg = sum(max(0, p['ticks'] - prev_map.get(p['pid'], p['ticks'])) for p in snap['procs'] if p['name'].startswith(ISOLATED_PACKAGE + ':'))
                            dom = sum(max(0, p['ticks'] - prev_map.get(p['pid'], p['ticks'])) for p in snap['procs'] if p['name'] == ORIG_PACKAGE or p['name'].startswith(ORIG_PACKAGE + ':'))
                            tm_pct = round((dtm / hz) * 100.0 / dt, 2)
                            tg_pct = round((dtg / hz) * 100.0 / dt, 2)
                            om_pct = round((dom / hz) * 100.0 / dt, 2)
                    prev_cpu = snap
                    cw.writerow([round(elapsed, 2), round(snap['uptime'], 2), tm_pct, tg_pct, om_pct,
                                 gcnt, tm_rss, tg_rss, om_rss, tm, tg, om])
                    cf.flush()
                    if tm_pct != '':
                        cpu_rows.append({'t': elapsed, 'test_main_pct': tm_pct, 'test_gecko_pct': tg_pct,
                                         'orig_main_pct': om_pct, 'gecko_procs': gcnt,
                                         'test_main_rss_mb': tm_rss, 'test_gecko_rss_mb': tg_rss})

                for mark in sorted(thread_marks):
                    if elapsed >= mark and mark not in taken_marks:
                        taken_marks.add(mark)
                        collect_threads_snapshot(f't={int(elapsed)}s')

                if len(thermal_rows) % 6 == 1:
                    last_cpu = cpu_rows[-1] if cpu_rows else {}
                    print(
                        f'[{args.label}] t={int(elapsed)}s BAT={bat.get("battery_c")}C '
                        f'SKIN={hal_temps.get("SKIN")}C AP={hal_temps.get("AP")}C th={th_status} '
                        f'cpu(main={last_cpu.get("test_main_pct")}% gecko={last_cpu.get("test_gecko_pct")}% '
                        f'orig={last_cpu.get("orig_main_pct")}%)',
                        flush=True
                    )

                if th_status is not None and th_status >= 3:
                    aborted_thermal = True
                    print(f'THERMAL_ABORT status={th_status} at t={int(elapsed)}s', flush=True)
                    break

                next_tick += 5.0
                sleep_s = next_tick - time.monotonic()
                if sleep_s > 0:
                    time.sleep(sleep_s)

        # Stop streams and telemetry
        if args.auto_start_streams:
            adb_cmd('shell', 'am', 'broadcast', '-n',
                    f'{ISOLATED_PACKAGE}/org.obsandroid.port.ThermalTelemetryReceiver',
                    '-a', 'org.obsandroid.port.THERMAL_TELEMETRY',
                    '--es', 'cmd', 'stop_all', check=False)
            time.sleep(1.5)
        adb_cmd('shell', 'am', 'broadcast', '-n',
                f'{ISOLATED_PACKAGE}/org.obsandroid.port.ThermalTelemetryReceiver',
                '-a', 'org.obsandroid.port.THERMAL_TELEMETRY',
                '--es', 'cmd', 'stop', check=False)

        # Pull OBS 2s jsonl
        obs_res = adb_cmd('shell', 'run-as', ISOLATED_PACKAGE, 'cat', 'files/thermal-obs.jsonl', check=False)
        obs_path = out_dir / 'obs.jsonl'
        obs_path.write_bytes(obs_res.stdout)

    finally:
        for p in (h_proc, v_proc):
            if p and p.poll() is None:
                p.terminate()
                try:
                    p.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    p.kill()
        for f in (h_csv_f, h_log_f, v_csv_f, v_log_f):
            if f:
                try:
                    f.close()
                except Exception:
                    pass
        if chat_server:
            chat_server.shutdown()
        for rev in created_reverses:
            adb_cmd('reverse', '--remove', rev, check=False)

    # Summarize results
    obs_samples = []
    if (out_dir / 'obs.jsonl').exists():
        for line in (out_dir / 'obs.jsonl').read_text(encoding='utf-8', errors='replace').splitlines():
            line = line.strip()
            if not line.startswith('{'):
                continue
            try:
                obs_samples.append(json.loads(line))
            except ValueError:
                pass

    active_obs = [s for s in obs_samples if s.get('streaming') and s.get('v_streaming')]
    h_crc = parse_framecrc(out_dir / 'horizontal.csv')
    v_crc = parse_framecrc(out_dir / 'vertical.csv')

    def stat_series(rows, key):
        vals = [r[key] for r in rows if r.get(key) is not None]
        if not vals:
            return {'start': None, 'end': None, 'delta': None, 'peak': None, 'avg': None}
        return {
            'start': round(vals[0], 2),
            'end': round(vals[-1], 2),
            'delta': round(vals[-1] - vals[0], 2),
            'peak': round(max(vals), 2),
            'avg': round(statistics.mean(vals), 2),
        }

    first_th1 = next((round(r['t'], 1) for r in thermal_rows if (r.get('thermal') or 0) >= 1), None)
    summary = {
        'label': args.label,
        'seconds_requested': args.seconds,
        'aborted_thermal': aborted_thermal,
        'thermal_samples': len(thermal_rows),
        'obs_samples': len(obs_samples),
        'obs_both_active_samples': len(active_obs),
        'dock_visible_samples': sum(1 for s in active_obs if s.get('dock')),
        'battery_c': stat_series(thermal_rows, 'battery_c'),
        'hal_bat_c': stat_series(thermal_rows, 'BAT'),
        'skin_c': stat_series(thermal_rows, 'SKIN'),
        'ap_c': stat_series(thermal_rows, 'AP'),
        'thermal_peak': max((r['thermal'] for r in thermal_rows if r.get('thermal') is not None), default=None),
        'time_to_thermal_1_s': first_th1,
        'cpu_avg_pct': {
            'test_main': round(statistics.mean(r['test_main_pct'] for r in cpu_rows), 2) if cpu_rows else None,
            'test_gecko': round(statistics.mean(r['test_gecko_pct'] for r in cpu_rows), 2) if cpu_rows else None,
            'orig_main': round(statistics.mean(r['orig_main_pct'] for r in cpu_rows), 2) if cpu_rows else None,
            'gecko_procs_max': max((r['gecko_procs'] for r in cpu_rows), default=0),
            'test_main_rss_mb_avg': round(statistics.mean(r['test_main_rss_mb'] for r in cpu_rows), 1) if cpu_rows else None,
            'test_gecko_rss_mb_avg': round(statistics.mean(r['test_gecko_rss_mb'] for r in cpu_rows), 1) if cpu_rows else None,
        },
        'obs': {
            'fps_min': round(min((s['fps'] for s in active_obs if s.get('fps')), default=0), 2),
            'fps_avg': round(statistics.mean(s['fps'] for s in active_obs if s.get('fps')), 2) if active_obs else None,
            'render_ms_avg': round(statistics.mean(s['render_ms'] for s in active_obs), 2) if active_obs else None,
            'render_ms_peak': round(max((s['render_ms'] for s in active_obs), default=0), 2),
            'lagged_end': active_obs[-1]['laggedFrames'] if active_obs else None,
            'skipped_end': active_obs[-1]['skippedFrames'] if active_obs else None,
            'dropped_h_end': active_obs[-1]['droppedFrames'] if active_obs else None,
            'dropped_v_end': active_obs[-1]['v_stream_dropped'] if active_obs else None,
            'h_frames_obs': active_obs[-1]['totalStreamFrames'] if active_obs else None,
            'v_frames_obs': active_obs[-1]['v_stream_frames'] if active_obs else None,
        },
        'horizontal_rtmp': h_crc,
        'vertical_rtmp': v_crc,
    }
    (out_dir / 'summary.json').write_text(json.dumps(summary, indent=2), encoding='utf-8')

    # Write Por-minuto.csv matching the reference thermal report layout
    total_mins = max(1, (args.seconds + 59) // 60)
    with (out_dir / 'Por-minuto.csv').open('w', newline='', encoding='utf-8') as pmf:
        pmw = csv.writer(pmf, delimiter=';')
        pmw.writerow([
            'Minute', 'Battery °C', 'Surface °C', 'Processor °C',
            'Peak battery °C', 'Peak surface °C', 'Peak processor °C',
            'H Frames', 'V Frames', 'OBS min. FPS', 'OBS avg. FPS',
            'Media render ms', 'Pico de media render ms',
            'Accum. render delay', 'Accum. encoding dropped',
            'Descartados H acum.', 'Descartados V acum.',
            'CPU main %', 'CPU gecko %', 'CPU orig %', 'Maximum Android thermal state'
        ])
        t0_obs = active_obs[0]['ms'] if active_obs else 0
        for m in range(total_mins):
            lo, hi = m * 60.0, (m + 1) * 60.0
            tr = [r for r in thermal_rows if lo <= r['t'] < hi]
            cr = [r for r in cpu_rows if lo <= r['t'] < hi]
            orows = [s for s in active_obs if lo * 1000.0 <= (s['ms'] - t0_obs) < hi * 1000.0]
            def avg_f(rows, k):
                vs = [r[k] for r in rows if r.get(k) is not None]
                return round(statistics.mean(vs), 2) if vs else ''
            def max_f(rows, k):
                vs = [r[k] for r in rows if r.get(k) is not None]
                return round(max(vs), 2) if vs else ''
            def min_f(rows, k):
                vs = [r[k] for r in rows if r.get(k) is not None]
                return round(min(vs), 2) if vs else ''
            hf = h_crc['per_minute'][m] if m < len(h_crc['per_minute']) else 0
            vf = v_crc['per_minute'][m] if m < len(v_crc['per_minute']) else 0
            last_o = orows[-1] if orows else {}
            pmw.writerow([
                m + 1, avg_f(tr, 'battery_c'), avg_f(tr, 'SKIN'), avg_f(tr, 'AP'),
                max_f(tr, 'battery_c'), max_f(tr, 'SKIN'), max_f(tr, 'AP'),
                hf, vf, min_f(orows, 'fps'), avg_f(orows, 'fps'),
                avg_f(orows, 'render_ms'), max_f(orows, 'render_ms'),
                last_o.get('laggedFrames', ''), last_o.get('skippedFrames', ''),
                last_o.get('droppedFrames', ''), last_o.get('v_stream_dropped', ''),
                avg_f(cr, 'test_main_pct'), avg_f(cr, 'test_gecko_pct'), avg_f(cr, 'orig_main_pct'),
                max_f(tr, 'thermal')
            ])

    print('THERMAL_TRIAL_SUMMARY ' + json.dumps(summary), flush=True)


if __name__ == '__main__':
    main()
