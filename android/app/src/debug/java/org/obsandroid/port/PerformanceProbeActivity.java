// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/** Debug-only: private test scene or real Program, local RTMP and MKV only. */
public final class PerformanceProbeActivity extends Activity {
    static { System.loadLibrary("obs-android-jni"); }
    private static native String command(String json);
    private static final class Run {
        volatile boolean stopRequested;
    }
    private static final AtomicReference<Run> activeRun = new AtomicReference<>();
    private static WeakReference<PerformanceProbeActivity> visibleProbe = new WeakReference<>(null);
    private Run attachedRun;
    private TextView status;
    private Button stop;

    private void attach(Run run) {
        attachedRun = run;
        visibleProbe = new WeakReference<>(this);
        stop.setEnabled(!run.stopRequested);
    }

    private void requestStop() {
        if (attachedRun == null) { finish(); return; }
        attachedRun.stopRequested = true;
        status.setText("Closing recording and test outputs…");
        stop.setEnabled(false);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("stop_probe", false)) requestStop();
    }

    @Override public void onBackPressed() { requestStop(); }

    private static void writeAtomic(File destination, JSONObject report) throws Exception {
        File temporary = new File(destination.getPath() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(report.toString().getBytes(StandardCharsets.UTF_8));
        }
        java.nio.file.Files.move(temporary.toPath(), destination.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }

    // Reuse the append-only trace. Holding an hour of JSON objects in memory
    // during the run distorts the very memory measurement we want to collect.
    private static void finishTrace(File destination, JSONObject report, File trace, int count) throws Exception {
        File temporary = new File(destination.getPath() + ".tmp");
        String metadata = report.toString();
        try (java.io.BufferedWriter writer = java.nio.file.Files.newBufferedWriter(temporary.toPath())) {
            writer.write(metadata, 0, metadata.length() - 1);
            if (report.length() > 0) writer.write(',');
            writer.write("\"samples\":[");
            if (count > 0) {
                try (java.io.BufferedReader reader = java.nio.file.Files.newBufferedReader(trace.toPath())) {
                    for (int i = 0; i < count; i++) {
                        String line = reader.readLine();
                        if (line == null) throw new java.io.IOException("Missing sample " + i);
                        if (i > 0) writer.write(',');
                        writer.write(line);
                    }
                }
            }
            writer.write("]}");
        }
        java.nio.file.Files.move(temporary.toPath(), destination.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this);
        status.setText("Prueba local de rendimiento OBS en curso");
        content.addView(status);
        stop = new Button(this);
        stop.setText("Detener prueba");
        stop.setEnabled(false);
        stop.setOnClickListener(view -> requestStop());
        content.addView(stop);
        setContentView(content);

        Run existing = activeRun.get();
        if (existing != null) {
            attach(existing);
            if (getIntent().getBooleanExtra("stop_probe", false)) requestStop();
            return;
        }
        if (getIntent().getBooleanExtra("stop_probe", false)) { finish(); return; }
        String mode = getIntent().getStringExtra("mode");
        if (mode == null) mode = "smoke";
        final String selectedMode = mode;
        final int duration = Math.max(12, Math.min(3600, getIntent().getIntExtra("seconds", 15)));
        WebRemoteServer.ensureStarted(this);
        if ("mobile_plugins".equals(selectedMode) && getPackageName().equals("org.obsandroid.port.egmtest")) {
            new Thread(()->{
                try {
                    JSONObject result = new JSONObject(command("{\"action\":\"mobile_plugins\"}"));
                    result.put("run_id",System.currentTimeMillis());
                    writeAtomic(new File(getFilesDir(),"mobile-plugins.json"),result);
                } catch(Exception e) { android.util.Log.e("ObsMobilePlugins","Probe failed",e); }
                runOnUiThread(this::finish);
            },"OBS-PluginCheck").start();
            return;
        }
        if ("editor".equals(selectedMode) || "vertical_editor".equals(selectedMode)) {
            boolean vertical = "vertical_editor".equals(selectedMode);
            String testAction = vertical ? "test_vertical_layout" : "test_editor_transform";
            String reportName = vertical ? "vertical-editor-checks.json" : "editor-checks.json";
            new Thread(() -> {
                try {
                    String request = new JSONObject().put("action", testAction).toString();
                    JSONObject report = new JSONObject(NativeBridge.flutterSceneSourceAction(request));
                    report.put("run_id", System.currentTimeMillis());
                    writeAtomic(new File(getFilesDir(), reportName), report);
                } catch (Exception error) { android.util.Log.e("ObsEditorCheck", "Editor regression failed", error); }
                runOnUiThread(this::finish);
            }, "OBS-EditorCheck").start();
            return;
        }
        if (getIntent().getBooleanExtra("remote_only", false)) { finish(); return; }
        Run run = new Run();
        if (!activeRun.compareAndSet(null, run)) { finish(); return; }
        attach(run);
        new Thread(() -> {
            JSONObject report = new JSONObject();
            int count = 0;
            File traceFile = new File(getFilesDir(), "performance-" + selectedMode + ".ndjson");
            File destination = new File(getFilesDir(), "performance-" + selectedMode + ".json");
            boolean ownsProbe = false;
            try {
                if ("adaptive".equals(selectedMode)) {
                    report.put("prepare", new JSONObject(command("{\"action\":\"prepare\"}")));
                    Thread.sleep(2200);
                    // The health cache can be older than the 2.2 s preparation window.
                    report.put("prepared_health", new JSONObject(ObsHost.getDeviceHealthJson())
                        .put("production_work", new JSONObject(NativeBridge.getProductionPerformanceStats())));
                }
                report.put("run_id", System.currentTimeMillis());
                String fixture = getIntent().getStringExtra("fixture_url");
                if (fixture == null) fixture = new File(getFilesDir(), "performance-browser.html").getAbsolutePath();
                JSONObject request = new JSONObject().put("action", "begin").put("mode", selectedMode)
                    .put("test_hidden_display", "adaptive".equals(selectedMode) && duration >= 42)
                    .put("file", fixture)
                    .put("recording", new File(getFilesDir(), "performance-" + selectedMode + ".mp4").getAbsolutePath());
                if ("screen_camera".equals(selectedMode) && !CaptureService.screenActive)
                    throw new IllegalStateException("Enable screen capture in OBS before running this profile.");
                report.put("begin", new JSONObject(command(request.toString())));
                if (!report.getJSONObject("begin").optBoolean("ok")) throw new IllegalStateException(report.getJSONObject("begin").toString());
                ownsProbe = true;
                for (int second = 0; second < duration && !run.stopRequested; ++second) {
                    Thread.sleep(1000);
                    if (run.stopRequested) break;
                    JSONObject sample = new JSONObject(command("{\"action\":\"sample\"}"));
                    sample.put("second", second + 1);
                    sample.put("health", new JSONObject(QtObsActivity.getDeviceHealthJson()));
                    try (FileOutputStream trace = new FileOutputStream(traceFile, second != 0)) {
                        trace.write((sample.toString() + "\n").getBytes(StandardCharsets.UTF_8));
                    }
                    ++count;
                    if (!sample.optBoolean("ok"))
                        throw new IllegalStateException(sample.optString("error", "The OBS test stopped responding."));
                    if (second >= 15 && ("camera".equals(selectedMode) || "screen_camera".equals(selectedMode)) && sample.optInt("camera_width") == 0)
                        throw new IllegalStateException("The camera does not deliver video to the test profile.");
                    if (second >= 15 && "screen_camera".equals(selectedMode) && sample.optInt("screen_width") == 0)
                        throw new IllegalStateException("The screen does not deliver video to the test profile.");
                    if ("adaptive".equals(selectedMode)) {
                        if (second == 3 || second == 17) {
                            JSONArray sources = sample.getJSONObject("health").optJSONArray("browser_work");
                            if (sources != null) for (int i=0; i<sources.length(); ++i)
                                BrowserSourceManager.requestCaptureRefresh(sources.getJSONObject(i).getLong("id"));
                        }
                        if (second == 8) command("{\"action\":\"scale\",\"scale\":1}");
                        if (second == 14) command("{\"action\":\"scale\",\"scale\":0.5}");
                        if (second == 22) command("{\"action\":\"visibility\",\"visible\":false}");
                        if (second == (duration >= 42 ? 35 : 25))
                            command("{\"action\":\"visibility\",\"visible\":true}");
                    }
                    if ("smoke".equals(selectedMode) && second == 7)
                        report.put("stop_first", new JSONObject(command("{\"action\":\"stop_first\"}")));
                    if ("codecs".equals(selectedMode)) {
                        if (second == 3) command("{\"action\":\"independent_start\"}");
                        if (second == 8) command("{\"action\":\"independent_stop\"}");
                    }
                    if (sample.getJSONObject("health").optInt("thermal") >= 4)
                        throw new IllegalStateException("Local test stopped because Android reported a critical thermal state");
                    if ("resize".equals(selectedMode)) {
                        if (second == 3 || second == 12) command("{\"action\":\"resize\",\"width\":1280,\"height\":720}");
                        if (second == 6) command("{\"action\":\"visibility\",\"visible\":false}");
                        if (second == 9) command("{\"action\":\"visibility\",\"visible\":true}");
                        if (second == 15) command("{\"action\":\"resize\",\"width\":640,\"height\":360}");
                    }
                    JSONObject progress = new JSONObject().put("run_id", report.getLong("run_id"))
                        .put("mode", selectedMode).put("count", count).put("last", sample);
                    writeAtomic(new File(getFilesDir(), "performance-" + selectedMode + "-progress.json"), progress);
                }
                report.put("completed", !run.stopRequested);
                if (run.stopRequested) report.put("cancelled", true);
            } catch (Exception error) {
                try { report.put("error", error.toString()); } catch (Exception ignored) { }
            } finally {
                if (ownsProbe) {
                    try { report.put("end", new JSONObject(command("{\"action\":\"end\"}"))); }
                    catch (Exception ignored) { }
                }
            }
            try { finishTrace(destination, report, traceFile, count); } catch (Exception error) { android.util.Log.e("ObsPerformanceProbe", "Report write failed", error); }
            runOnUiThread(() -> {
                activeRun.compareAndSet(run, null);
                PerformanceProbeActivity screen = visibleProbe.get();
                if (screen != null && screen.attachedRun == run) screen.finish();
            });
        }, "OBS-PerformanceProbe").start();
    }
}
