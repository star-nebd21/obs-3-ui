// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * End-to-end loopback regression test for ObsPcRemoteClient unified mirror API against a mock
 * OBS Studio PC obs-websocket v5 server (auth, scenes, sources, audio + VU meters, Studio Mode,
 * collections, catalog, common+PC-plugin filters, dynamic properties, settings, and dispatchOp).
 */
public final class PcRemoteClientTest {
    private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final String PASSWORD = "obs-pc-secret-password";
    private static final String SALT = "c2FsdC10ZXN0LTEyMzQ1Ng==";
    private static final String CHALLENGE = "Y2hhbGxlbmdlLXRlc3QtMTIzNDU2";

    private static final class MockObsPcServer {
        final ServerSocket server;
        final List<String> scenes = new ArrayList<>();
        final List<JSONObject> filters = new ArrayList<>();
        final JSONObject camSettings = new JSONObject();
        String programScene = "Juego PC";
        String previewScene = "Charla PC";
        String currentCollection = "Primary Production";
        String currentProfile = "Streaming 1080p";
        String streamServer = "rtmps://a.rtmps.youtube.com:443/live2";
        String streamKey = "pc-key-1234";
        String recordDir = "C:/Videos/OBS";
        int baseW = 1920, baseH = 1080, outW = 1920, outH = 1080, fpsNum = 60;
        boolean studioMode = true;
        boolean streaming = false;
        boolean sourceVisible = true;
        boolean micMuted = false;
        double micVolume = 0.85;
        int lastCropLeft = 0;
        double lastPosX = 1400.0, lastPosY = 700.0;
        volatile boolean stop = false;

        MockObsPcServer() throws Exception {
            server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            scenes.add("Charla PC");
            scenes.add("Juego PC");
            camSettings.put("video_device_id", "Elgato Cam Link 4K").put("buffering", 0).put("flip_vertically", false);
            filters.add(new JSONObject()
                .put("filterName", "Color Correction")
                .put("filterKind", "color_filter_v2")
                .put("filterEnabled", true)
                .put("filterIndex", 0)
                .put("filterSettings", new JSONObject().put("contrast", 0.15).put("saturation", 0.2)));
            Thread t = new Thread(this::acceptLoop, "MockObsPc");
            t.setDaemon(true);
            t.start();
        }

        int port() { return server.getLocalPort(); }
        void close() { stop = true; try { server.close(); } catch (Throwable ignored) {} }

        private void acceptLoop() {
            while (!stop) {
                try {
                    Socket s = server.accept();
                    Thread c = new Thread(() -> serve(s), "MockObsPcClient");
                    c.setDaemon(true);
                    c.start();
                } catch (Throwable t) {
                    if (stop) break;
                }
            }
        }

        private void serve(Socket s) {
            try (Socket sock = s) {
                InputStream in = sock.getInputStream();
                OutputStream out = sock.getOutputStream();
                String headers = readHeaders(in);
                String wsKey = "";
                for (String line : headers.split("\r\n")) {
                    if (line.toLowerCase().startsWith("sec-websocket-key:")) {
                        wsKey = line.substring(line.indexOf(':') + 1).trim();
                    }
                }
                MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
                String accept = Base64.encodeToString(
                    sha1.digest((wsKey + WS_GUID).getBytes(StandardCharsets.US_ASCII)), Base64.NO_WRAP);
                String resp = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Accept: " + accept + "\r\nSec-WebSocket-Protocol: obswebsocket.json\r\n\r\n";
                out.write(resp.getBytes(StandardCharsets.US_ASCII));
                out.flush();

                // Op 0 Hello
                JSONObject hello = new JSONObject().put("op", 0).put("d", new JSONObject()
                    .put("obsWebSocketVersion", "5.5.4")
                    .put("rpcVersion", 1)
                    .put("authentication", new JSONObject().put("challenge", CHALLENGE).put("salt", SALT)));
                sendText(out, hello.toString());

                // Read Op 1 Identify
                String idStr = readClientText(in);
                JSONObject idMsg = new JSONObject(idStr);
                String expectedAuth = ObsPcRemoteClient.computeObsAuth(PASSWORD, SALT, CHALLENGE);
                String gotAuth = idMsg.getJSONObject("d").optString("authentication", "");
                if (!expectedAuth.equals(gotAuth)) {
                    sendClose(out, 4009);
                    return;
                }
                sendText(out, new JSONObject().put("op", 2).put("d", new JSONObject().put("negotiatedRpcVersion", 1)).toString());

                // Emit an Op 5 InputVolumeMeters event immediately to verify live VU parsing
                JSONObject meterEvt = new JSONObject().put("op", 5).put("d", new JSONObject()
                    .put("eventType", "InputVolumeMeters")
                    .put("eventIntent", 65536)
                    .put("eventData", new JSONObject().put("inputs", new JSONArray()
                        .put(new JSONObject().put("inputName", "USB Microphone").put("inputLevelsMul", new JSONArray()
                            .put(new JSONArray().put(0.25).put(0.5).put(0.5))
                            .put(new JSONArray().put(0.20).put(0.4).put(0.4)))))));
                sendText(out, meterEvt.toString());

                while (!sock.isClosed()) {
                    String txt = readClientText(in);
                    if (txt == null) break;
                    JSONObject msg = new JSONObject(txt);
                    int op = msg.optInt("op", -1);
                    JSONObject d = msg.getJSONObject("d");
                    if (op == 6) {
                        JSONObject r = handle(d.getString("requestType"), d.optString("requestId", ""),
                            d.optJSONObject("requestData") != null ? d.getJSONObject("requestData") : new JSONObject());
                        sendText(out, new JSONObject().put("op", 7).put("d", r).toString());
                    } else if (op == 8) {
                        JSONArray reqs = d.getJSONArray("requests");
                        JSONArray resArr = new JSONArray();
                        for (int i = 0; i < reqs.length(); ++i) {
                            JSONObject sub = reqs.getJSONObject(i);
                            resArr.put(handle(sub.getString("requestType"), sub.optString("requestId", ""),
                                sub.optJSONObject("requestData") != null ? sub.getJSONObject("requestData") : new JSONObject()));
                        }
                        sendText(out, new JSONObject().put("op", 9).put("d", new JSONObject()
                            .put("requestId", d.getString("requestId"))
                            .put("results", resArr)).toString());
                    }
                }
            } catch (Throwable ignored) {}
        }

        private synchronized JSONObject handle(String type, String reqId, JSONObject data) throws Exception {
            JSONObject rd = new JSONObject();
            boolean ok = true;
            int code = 100;
            String comment = null;
            switch (type) {
                case "GetVersion":
                    rd.put("obsVersion", "31.0.2");
                    rd.put("obsWebSocketVersion", "5.5.4");
                    break;
                case "GetSceneList": {
                    rd.put("currentProgramSceneName", programScene);
                    rd.put("currentPreviewSceneName", studioMode ? previewScene : JSONObject.NULL);
                    JSONArray scArr = new JSONArray();
                    for (int i = 0; i < scenes.size(); ++i) {
                        scArr.put(new JSONObject().put("sceneName", scenes.get(i)).put("sceneIndex", i));
                    }
                    rd.put("scenes", scArr);
                    break;
                }
                case "CreateScene":
                    scenes.add(data.getString("sceneName"));
                    break;
                case "GetStudioModeEnabled":
                    rd.put("studioModeEnabled", studioMode);
                    break;
                case "SetStudioModeEnabled":
                    studioMode = data.getBoolean("studioModeEnabled");
                    break;
                case "GetStreamStatus":
                    rd.put("outputActive", streaming);
                    rd.put("outputReconnecting", false);
                    rd.put("outputDuration", streaming ? 312000 : 0);
                    rd.put("outputTimecode", streaming ? "00:05:12.000" : "00:00:00.000");
                    break;
                case "GetRecordStatus":
                    rd.put("outputActive", false);
                    rd.put("outputPaused", false);
                    rd.put("outputDuration", 0);
                    rd.put("outputTimecode", "00:00:00.000");
                    break;
                case "GetReplayBufferStatus":
                    rd.put("outputActive", false);
                    break;
                case "GetStats":
                    rd.put("activeFps", 60.0).put("cpuUsage", 7.4).put("memoryUsage", 412.5)
                        .put("averageFrameRenderTime", 2.1);
                    break;
                case "GetVideoSettings":
                    rd.put("baseWidth", baseW).put("baseHeight", baseH)
                        .put("outputWidth", outW).put("outputHeight", outH)
                        .put("fpsNumerator", fpsNum).put("fpsDenominator", 1);
                    break;
                case "SetVideoSettings":
                    baseW = data.optInt("baseWidth", baseW);
                    baseH = data.optInt("baseHeight", baseH);
                    outW = data.optInt("outputWidth", outW);
                    outH = data.optInt("outputHeight", outH);
                    fpsNum = data.optInt("fpsNumerator", fpsNum);
                    break;
                case "GetStreamServiceSettings":
                    rd.put("streamServiceType", "rtmp_custom")
                        .put("streamServiceSettings", new JSONObject().put("server", streamServer).put("key", streamKey));
                    break;
                case "SetStreamServiceSettings": {
                    JSONObject ss = data.optJSONObject("streamServiceSettings");
                    if (ss != null) {
                        streamServer = ss.optString("server", streamServer);
                        streamKey = ss.optString("key", streamKey);
                    }
                    break;
                }
                case "GetRecordDirectory":
                    rd.put("recordDirectory", recordDir);
                    break;
                case "SetRecordDirectory":
                    recordDir = data.getString("recordDirectory");
                    break;
                case "GetProfileList":
                    rd.put("currentProfileName", currentProfile)
                        .put("profiles", new JSONArray().put("Streaming 1080p").put("Recording 4K"));
                    break;
                case "SetCurrentProfile":
                    currentProfile = data.getString("profileName");
                    break;
                case "GetSceneCollectionList":
                    rd.put("currentSceneCollectionName", currentCollection)
                        .put("sceneCollections", new JSONArray().put("Primary Production").put("Podcast PC"));
                    break;
                case "SetCurrentSceneCollection":
                    currentCollection = data.getString("sceneCollectionName");
                    break;
                case "GetInputKindList":
                    rd.put("inputKinds", new JSONArray().put("dshow_input").put("game_capture").put("browser_source").put("wasapi_input_capture"));
                    break;
                case "GetInputList":
                    rd.put("inputs", new JSONArray()
                        .put(new JSONObject().put("inputName", "PC Camera").put("inputKind", "dshow_input"))
                        .put(new JSONObject().put("inputName", "USB Microphone").put("inputKind", "wasapi_input_capture")));
                    break;
                case "GetInputSettings":
                    rd.put("inputKind", "dshow_input").put("inputSettings", camSettings);
                    break;
                case "GetInputDefaultSettings":
                    rd.put("defaultInputSettings", new JSONObject().put("flip_vertically", false).put("buffering", 0));
                    break;
                case "SetInputSettings": {
                    JSONObject upd = data.getJSONObject("inputSettings");
                    for (String k : upd.keySet()) camSettings.put(k, upd.get(k));
                    break;
                }
                case "CreateInput":
                    rd.put("sceneItemId", 99);
                    break;
                case "GetSceneItemList":
                    rd.put("sceneItems", new JSONArray()
                        .put(new JSONObject().put("sceneItemId", 11).put("sourceName", "Captura Juego")
                            .put("inputKind", "game_capture").put("sceneItemEnabled", true)
                            .put("sceneItemLocked", false).put("sceneItemIndex", 0)
                            .put("sceneItemTransform", new JSONObject().put("positionX", 0.0).put("positionY", 0.0)
                                .put("width", 1920.0).put("height", 1080.0).put("sourceWidth", 1920.0).put("sourceHeight", 1080.0)))
                        .put(new JSONObject().put("sceneItemId", 12).put("sourceName", "PC Camera")
                            .put("inputKind", "dshow_input").put("sceneItemEnabled", sourceVisible)
                            .put("sceneItemLocked", false).put("sceneItemIndex", 1)
                            .put("sceneItemTransform", new JSONObject().put("positionX", 1400.0).put("positionY", 700.0)
                                .put("width", 480.0).put("height", 270.0).put("sourceWidth", 1920.0).put("sourceHeight", 1080.0)
                                .put("cropLeft", lastCropLeft))));
                    break;
                case "SetSceneItemTransform": {
                    JSONObject tf = data.optJSONObject("sceneItemTransform");
                    if (tf != null) {
                        if (tf.has("cropLeft")) lastCropLeft = tf.getInt("cropLeft");
                        if (tf.has("positionX")) lastPosX = tf.getDouble("positionX");
                        if (tf.has("positionY")) lastPosY = tf.getDouble("positionY");
                    }
                    break;
                }
                case "GetInputMute":
                    if (!"USB Microphone".equals(data.optString("inputName"))) { ok = false; code = 604; comment = "No audio"; }
                    else rd.put("inputMuted", micMuted);
                    break;
                case "GetInputVolume":
                    if (!"USB Microphone".equals(data.optString("inputName"))) { ok = false; code = 604; comment = "No audio"; }
                    else rd.put("inputVolumeMul", micVolume).put("inputVolumeDb", -1.4);
                    break;
                case "GetInputAudioBalance":
                    if (!"USB Microphone".equals(data.optString("inputName"))) { ok = false; code = 604; }
                    else rd.put("inputAudioBalance", 0.5);
                    break;
                case "GetInputAudioSyncOffset":
                    if (!"USB Microphone".equals(data.optString("inputName"))) { ok = false; code = 604; }
                    else rd.put("inputAudioSyncOffset", 25);
                    break;
                case "GetInputAudioMonitorType":
                    if (!"USB Microphone".equals(data.optString("inputName"))) { ok = false; code = 604; }
                    else rd.put("monitorType", "OBS_MONITORING_TYPE_MONITOR_ONLY");
                    break;
                case "GetInputAudioTracks":
                    if (!"USB Microphone".equals(data.optString("inputName"))) { ok = false; code = 604; }
                    else rd.put("inputAudioTracks", new JSONObject().put("1", true).put("2", true));
                    break;
                case "GetSourceFilterKindList":
                    rd.put("sourceFilterKinds", new JSONArray()
                        .put("color_filter_v2")
                        .put("chroma_key_filter_v2")
                        .put("noise_suppress_filter_v2")
                        .put("nv_greenscreen_filter")
                        .put("streamfx_blur_filter"));
                    break;
                case "GetSourceFilterList":
                    rd.put("filters", new JSONArray(filters));
                    break;
                case "GetSourceFilter": {
                    String fn = data.getString("filterName");
                    JSONObject found = null;
                    for (JSONObject f : filters) if (fn.equals(f.getString("filterName"))) { found = f; break; }
                    if (found == null) { ok = false; code = 600; comment = "Not found"; }
                    else {
                        rd.put("filterKind", found.getString("filterKind"));
                        rd.put("filterEnabled", found.getBoolean("filterEnabled"));
                        rd.put("filterIndex", found.getInt("filterIndex"));
                        rd.put("filterSettings", found.getJSONObject("filterSettings"));
                    }
                    break;
                }
                case "GetSourceFilterDefaultSettings": {
                    String k = data.getString("filterKind");
                    JSONObject defs = new JSONObject();
                    if ("streamfx_blur_filter".equals(k)) {
                        defs.put("Filter.Blur.Size", 8.0).put("Filter.Blur.Mask", false).put("Filter.Blur.Type", "Gaussian");
                    } else if ("color_filter_v2".equals(k)) {
                        defs.put("gamma", 0.0).put("contrast", 0.0).put("brightness", 0.0).put("saturation", 0.0).put("opacity", 1.0);
                    }
                    rd.put("defaultFilterSettings", defs);
                    break;
                }
                case "CreateSourceFilter": {
                    JSONObject nf = new JSONObject()
                        .put("filterName", data.getString("filterName"))
                        .put("filterKind", data.getString("filterKind"))
                        .put("filterEnabled", true)
                        .put("filterIndex", filters.size())
                        .put("filterSettings", data.optJSONObject("filterSettings") != null
                            ? data.getJSONObject("filterSettings") : new JSONObject());
                    filters.add(nf);
                    break;
                }
                case "SetSourceFilterSettings": {
                    String fn = data.getString("filterName");
                    for (JSONObject f : filters) {
                        if (fn.equals(f.getString("filterName"))) {
                            JSONObject s = f.getJSONObject("filterSettings");
                            JSONObject upd = data.getJSONObject("filterSettings");
                            for (String key : upd.keySet()) s.put(key, upd.get(key));
                        }
                    }
                    break;
                }
                case "SetSourceFilterEnabled": {
                    String fn = data.getString("filterName");
                    for (JSONObject f : filters) {
                        if (fn.equals(f.getString("filterName"))) f.put("filterEnabled", data.getBoolean("filterEnabled"));
                    }
                    break;
                }
                case "SetSourceFilterIndex": {
                    String fn = data.getString("filterName");
                    int idx = data.getInt("filterIndex");
                    for (JSONObject f : filters) {
                        if (fn.equals(f.getString("filterName"))) f.put("filterIndex", idx);
                    }
                    break;
                }
                case "RemoveSourceFilter": {
                    String fn = data.getString("filterName");
                    filters.removeIf(f -> fn.equals(f.optString("filterName")));
                    break;
                }
                case "SetCurrentProgramScene":
                    programScene = data.getString("sceneName");
                    break;
                case "SetCurrentPreviewScene":
                    previewScene = data.getString("sceneName");
                    break;
                case "ToggleStream":
                    streaming = !streaming;
                    break;
                case "SetSceneItemEnabled":
                    sourceVisible = data.getBoolean("sceneItemEnabled");
                    break;
                case "SetInputMute":
                    micMuted = data.getBoolean("inputMuted");
                    break;
                case "GetSourceScreenshot":
                    rd.put("imageData", "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/");
                    break;
                default:
                    ok = false; code = 204; comment = "Unknown: " + type;
            }
            JSONObject status = new JSONObject().put("result", ok).put("code", code);
            if (comment != null) status.put("comment", comment);
            return new JSONObject().put("requestType", type).put("requestId", reqId)
                .put("requestStatus", status).put("responseData", rd);
        }

        private static String readHeaders(InputStream in) throws Exception {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            int st = 0;
            while (b.size() < 8192) {
                int c = in.read();
                if (c < 0) break;
                b.write(c);
                if (st == 0 && c == '\r') st = 1;
                else if (st == 1 && c == '\n') st = 2;
                else if (st == 2 && c == '\r') st = 3;
                else if (st == 3 && c == '\n') break;
                else st = (c == '\r') ? 1 : 0;
            }
            return b.toString("ISO-8859-1");
        }

        private static String readClientText(InputStream in) throws Exception {
            int b0 = in.read(); if (b0 < 0) return null;
            int b1 = in.read(); if (b1 < 0) return null;
            boolean masked = (b1 & 0x80) != 0;
            int len = b1 & 0x7F;
            if (len == 126) len = ((in.read() & 0xFF) << 8) | (in.read() & 0xFF);
            byte[] mask = new byte[4];
            if (masked) for (int i = 0; i < 4; ++i) mask[i] = (byte) in.read();
            byte[] data = new byte[len];
            int off = 0;
            while (off < len) { int r = in.read(data, off, len - off); if (r < 0) return null; off += r; }
            if (masked) for (int i = 0; i < len; ++i) data[i] ^= mask[i & 3];
            return new String(data, StandardCharsets.UTF_8);
        }

        private static void sendText(OutputStream out, String text) throws Exception {
            byte[] p = text.getBytes(StandardCharsets.UTF_8);
            out.write(0x81);
            if (p.length < 126) out.write(p.length);
            else { out.write(126); out.write((p.length >> 8) & 0xFF); out.write(p.length & 0xFF); }
            out.write(p);
            out.flush();
        }

        private static void sendClose(OutputStream out, int code) throws Exception {
            out.write(0x88); out.write(2); out.write((code >> 8) & 0xFF); out.write(code & 0xFF); out.flush();
        }
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
    }

    public static void main(String[] args) throws Exception {
        MockObsPcServer server = new MockObsPcServer();
        ObsPcRemoteClient client = new ObsPcRemoteClient();
        try {
            // 1. Wrong password fails cleanly
            JSONObject bad = new JSONObject(client.connect("127.0.0.1", server.port(), "wrong-pass"));
            check(!bad.optBoolean("ok"), "Wrong password should fail");
            check(bad.optString("error").contains("Password"), "Should mention password error: " + bad);

            // 2. Valid connect
            JSONObject conn = new JSONObject(client.connect("127.0.0.1:" + server.port(), 4455, PASSWORD));
            check(conn.optBoolean("ok") && conn.optBoolean("connected"), "Valid connect failed: " + conn);
            check("31.0.2".equals(conn.optString("obsVersion")), "OBS version mismatch: " + conn);

            // Wait briefly for InputVolumeMeters event to arrive
            Thread.sleep(60);
            JSONObject meters = new JSONObject(client.getAudioLevelsJson());
            check(meters.has("USB Microphone"), "Live VU meters missing: " + meters);
            JSONArray micLv = meters.getJSONArray("USB Microphone");
            check(micLv.length() == 4 && micLv.getDouble(2) > -10.0, "Unexpected VU dB: " + micLv);

            // 3. Unified Studio State (identical contract to local libobs flutterGetState)
            Set<String> localFilters = new HashSet<>(Collections.singletonList("color_filter_v2"));
            JSONObject st = new JSONObject(client.getUnifiedStudioStateJson(localFilters));
            check(st.optBoolean("pcRemoteMode") && "pc_remote".equals(st.optString("engineMode")), "pcRemoteMode missing: " + st);
            check(st.getInt("baseW") == 1920 && st.getInt("baseH") == 1080, "Base canvas mismatch");
            check("Primary Production".equals(st.getString("sceneCollection")), "Collection mismatch");
            check(st.getJSONArray("scenes").length() == 2 && "Juego PC".equals(st.getJSONArray("scenes").getString(0)), "Scenes order mismatch");
            check(st.getJSONArray("sources").length() == 2 && "PC Camera".equals(st.getJSONArray("sources").getJSONObject(1).getString("name")), "Sources bottom-to-top order mismatch");
            JSONObject micCh = st.getJSONArray("audio").getJSONObject(0);
            check(micCh.getInt("syncOffsetMs") == 25 && micCh.getInt("monitoring") == 1 && micCh.getInt("audioMixers") == 3, "Audio mixer detail mismatch: " + micCh);

            // 4. Unified Catalog (PC sources + Common & PC-only filters) and Collections
            JSONObject cat = new JSONObject(client.getCatalogJson(localFilters));
            check(cat.getJSONArray("sources").length() == 4, "Expected 4 PC source kinds");
            check(cat.getJSONArray("filters").length() == 5, "Expected 5 PC filter kinds");
            JSONObject colls = new JSONObject(client.getCollectionsJson());
            check("Primary Production".equals(colls.getString("current")) && colls.getJSONArray("collections").length() == 2, "Collections failed: " + colls);

            // 5. Native Flutter/Compose Filter contract: getFiltersArrayJson + add_filter / getProperties / updateProperties / copy / paste / remove
            JSONObject addRes = new JSONObject(client.filterActionJson(new JSONObject()
                .put("action", "add_filter")
                .put("source", "PC Camera")
                .put("typeId", "streamfx_blur_filter")
                .put("name", "StreamFX Blur").toString()));
            check(addRes.optBoolean("ok"), "add_filter failed: " + addRes);

            JSONArray fltArr = new JSONArray(client.getFiltersArrayJson("PC Camera"));
            check(fltArr.length() == 2, "Expected 2 filters in array");

            JSONObject fltProps = new JSONObject(client.getPropertiesJson("PC Camera", "StreamFX Blur"));
            check(fltProps.getJSONArray("properties").length() == 3, "Expected 3 filter properties: " + fltProps);
            JSONObject updFlt = new JSONObject(client.updatePropertiesJson("PC Camera", "StreamFX Blur",
                new JSONObject().put("Filter.Blur.Size", 14.5).put("Filter.Blur.Mask", true).toString()));
            check(updFlt.optBoolean("ok"), "updateProperties filter failed");

            // Dynamic PC Source properties (empty filterName -> GetInputSettings/SetInputSettings)
            JSONObject srcProps = new JSONObject(client.getPropertiesJson("PC Camera", ""));
            check(srcProps.getJSONArray("properties").length() >= 3, "Source properties missing: " + srcProps);
            JSONObject updSrc = new JSONObject(client.updatePropertiesJson("PC Camera", "",
                new JSONObject().put("flip_vertically", true).toString()));
            check(updSrc.optBoolean("ok") && server.camSettings.getBoolean("flip_vertically"), "Source property update failed");

            // Copy / paste / move / remove filter
            check(new JSONObject(client.filterActionJson("{\"action\":\"copy_filter\",\"source\":\"PC Camera\",\"filter\":\"StreamFX Blur\"}")).optBoolean("ok"), "copy_filter failed");
            check(new JSONObject(client.filterActionJson("{\"action\":\"filter_clipboard_status\"}")).optBoolean("available"), "clipboard status failed");
            check(new JSONObject(client.filterActionJson("{\"action\":\"paste_filter\",\"source\":\"PC Camera\"}")).optBoolean("ok"), "paste_filter failed");
            check(new JSONObject(client.filterActionJson("{\"action\":\"move_filter_up\",\"source\":\"PC Camera\",\"filter\":\"StreamFX Blur\"}")).optBoolean("ok"), "move_filter_up failed");
            check(new JSONObject(client.filterActionJson("{\"action\":\"remove_filter\",\"source\":\"PC Camera\",\"filter\":\"StreamFX Blur\"}")).optBoolean("ok"), "remove_filter failed");

            // 6. Scene/source actions + settings + dispatchOp
            check(new JSONObject(client.sceneSourceActionJson("{\"action\":\"create_scene\",\"name\":\"Escena Invitado\"}")).optBoolean("ok"), "create_scene failed");
            check(new JSONObject(client.sceneSourceActionJson("{\"action\":\"add_source\",\"typeId\":\"browser_source\",\"name\":\"Alertas\"}")).optBoolean("ok"), "add_source failed");
            check(new JSONObject(client.sceneSourceActionJson("{\"action\":\"transform_delta\",\"id\":12,\"dx\":-120.5,\"dy\":45.0,\"scaleFactor\":1.0}")).optBoolean("ok"), "1-RTT transform_delta failed");
            check(Math.abs(server.lastPosX - 1279.5) < 0.01 && Math.abs(server.lastPosY - 745.0) < 0.01, "1-RTT delta pos mismatch: " + server.lastPosX + "," + server.lastPosY);
            check(new JSONObject(client.sceneSourceActionJson("{\"action\":\"transform_set\",\"id\":12,\"cropLeft\":42}")).optBoolean("ok") && server.lastCropLeft == 42, "transform_set failed");
            check(new JSONObject(client.sceneSourceActionJson("{\"action\":\"switch_collection\",\"name\":\"Podcast PC\"}")).optBoolean("ok") && "Podcast PC".equals(server.currentCollection), "switch_collection failed");

            JSONObject settings = new JSONObject(client.getSettingsJson());
            check("youtube".equals(settings.getString("platform")) && settings.getInt("fps") == 60, "getSettings failed: " + settings);
            check(new JSONObject(client.saveSettingsJson(new JSONObject()
                .put("server", "rtmps://live.twitch.tv:443/app")
                .put("key", "new-twitch-key")
                .put("baseW", 1280).put("baseH", 720).put("outW", 1280).put("outH", 720).put("fps", 30)
                .put("recPath", "D:/Captures")
                .put("profile", "Recording 4K").toString())).optBoolean("ok"), "saveSettings failed");
            check("D:/Captures".equals(server.recordDir) && server.fpsNum == 30 && "Recording 4K".equals(server.currentProfile), "PC settings not updated");

            // 7. Native Qt dispatchOp + raw binary JPEG fast-path sanity check
            JSONObject dispShot = new JSONObject(client.dispatchOp(null, "screenshot", "Charla PC", "1280", "88", localFilters));
            check(dispShot.optBoolean("ok") && dispShot.optString("imageBase64").startsWith("/9j/"), "dispatchOp screenshot failed");
            byte[] rawJpeg = client.getScreenshotBytes("Charla PC", 1280, 0, 88);
            check(rawJpeg != null && rawJpeg.length >= 4 && (rawJpeg[0] & 0xFF) == 0xFF && (rawJpeg[1] & 0xFF) == 0xD8,
                "getScreenshotBytes binary JPEG failed");

            client.disconnect();
            check(!client.isConnected(), "Should be disconnected");
            System.out.println("PC_REMOTE_CLIENT_PASS unified state, VU meters, catalog, collections, common+PC filters, properties, settings, dispatchOp");
        } finally {
            server.close();
        }
    }
}
