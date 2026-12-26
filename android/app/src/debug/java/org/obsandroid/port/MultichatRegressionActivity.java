// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.system.Os;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/** Shell-only debug component. Fixtures use the isolated regression package;
 * live checks reuse the production WebView login without changing scenes. */
public final class MultichatRegressionActivity extends Activity {
    private static final long LIVE_ID = 1000000007L;
    private static native long configureSource(String name, String youtube, String kick);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger failingRequests = new AtomicInteger();
    private ImageView image;
    private TextView label;
    private volatile boolean cancelled;
    private long chatId = LIVE_ID;
    private boolean restoreHidden;

    private static void require(boolean ok, String message) { if (!ok) throw new IllegalStateException(message); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        boolean live = getIntent().getBooleanExtra("live", false);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(25, 29, 39));
        label = new TextView(this); label.setTextColor(Color.WHITE);
        label.setText(live ? "Checking YouTube and Kick…" : "Testing Multichat with isolated data…");
        root.addView(label);
        Button channels = new Button(this); channels.setText("Channels / Sign in");
        channels.setOnClickListener(v -> NativeChatManager.interact(chatId)); root.addView(channels);
        image = new ImageView(this); image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(image, new LinearLayout.LayoutParams(-1, 0, 1)); setContentView(root);
        ObsHost.setActiveActivity(this);
        new Thread(() -> runTest(live), "Multichat-regression").start();
    }

    private JSONObject inspect() throws Exception {
        AtomicReference<JSONObject> result = new AtomicReference<>(); CountDownLatch done = new CountDownLatch(1);
        NativeChatManager.inspect(chatId, value -> { result.set(value); done.countDown(); });
        require(done.await(3, TimeUnit.SECONDS), "Chat diagnostics stalled"); return result.get();
    }
    private Bitmap frame() throws Exception {
        AtomicReference<Bitmap> result = new AtomicReference<>(); CountDownLatch done = new CountDownLatch(1);
        NativeChatManager.copyFrame(chatId, value -> { result.set(value); done.countDown(); });
        require(done.await(3, TimeUnit.SECONDS), "Chat renderer stalled"); return result.get();
    }
    private JSONObject awaitChannels(int count, int messages) throws Exception {
        JSONObject snapshot = null;
        for (int attempt = 0; attempt < 100 && !cancelled; ++attempt) {
            snapshot = inspect(); JSONArray list = snapshot.optJSONArray("channels"); boolean ok = list != null && list.length() == count;
            for (int i = 0; ok && i < list.length(); ++i) ok = list.getJSONObject(i).getLong("received") >= messages;
            if (ok) return snapshot;
            Thread.sleep(100);
        }
        throw new IllegalStateException("Channels not ready: " + snapshot);
    }
    private void apply(JSONObject values) throws Exception {
        JSONObject result = new JSONObject(NativeBridge.flutterUpdateProperties("Multichat fixture", "", values.toString()));
        require(result.optBoolean("ok"), "Could not apply source settings");
    }
    private JSONObject channel(JSONObject snapshot, String suffix) throws Exception {
        JSONArray list = snapshot.getJSONArray("channels");
        for (int i = 0; i < list.length(); ++i) if (list.getJSONObject(i).getString("key").endsWith(suffix)) return list.getJSONObject(i);
        throw new IllegalStateException("Missing channel " + suffix);
    }
    private void saveBitmap(Bitmap bitmap, String name) throws Exception {
        require(bitmap != null, "Chat frame missing");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(new File(getFilesDir(), name))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
        }
    }

    private static native boolean verticalRecording(String path, int width);

    private void verifyVertical(JSONObject report) throws Exception {
        for (int width : new int[]{720, 1080}) {
            File clip = File.createTempFile("vertical", ".mp4", getCacheDir());
            try {
                require(verticalRecording(clip.getAbsolutePath(), width), "Vertical start failed");
                try { Thread.sleep(2400); } finally { verticalRecording(null, 0); }
                try (android.media.MediaMetadataRetriever reader = new android.media.MediaMetadataRetriever()) {
                    reader.setDataSource(clip.getAbsolutePath());
                    String size = reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                            + "x" + reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                    report.put("vertical_mp4_" + width, size);
                    require(size.equals(width + "x" + (width * 16 / 9)), "Invalid vertical MP4 size " + size);
                    Bitmap decoded = reader.getFrameAtTime(0);
                    require(decoded != null, "Cannot decode vertical MP4");
                    decoded.recycle();
                }
            } finally { Files.deleteIfExists(clip.toPath()); }
        }
    }

    private void runTest(boolean live) {
        JSONObject report = new JSONObject(); boolean engine = false; ServerSocket server = null;
        try {
            if (live) {
                require(!NativeBridge.hasActiveVideoOutputs(), "Live check skipped: streaming or recording is active");
                report = runLive();
            } else {
                require(getPackageName().endsWith(".egmtest"), "Fixture test requires the isolated regression APK");
                ObsHost.prepareObsAssets(this);
                File isolated = new File(getFilesDir(), "multichat-" + System.currentTimeMillis());
                require(isolated.mkdirs(), "Cannot prepare isolated storage");
                Os.symlink(new File(getFilesDir(), "obs-modules").getAbsolutePath(), new File(isolated, "obs-modules").getAbsolutePath());
                NativeBridge.configurePaths(isolated.getAbsolutePath(), new File(getFilesDir(), "obs-data").getAbsolutePath(), getApplicationInfo().nativeLibraryDir);
                NativeBridge.reopenSession(); NativeBridge.registerBrowserHost(BrowserSourceManager.class);
                NativeBridge.registerChatHost(NativeChatManager.class);
                if (getIntent().getBooleanExtra("verify_vertical", false) && getPackageName().endsWith(".egmtest"))
                    NativeBridge.registerActivityHost(EgmRegressionActivity.class);
                engine = NativeBridge.flutterStartEngine(isolated.getAbsolutePath(), new File(getFilesDir(), "obs-data").getAbsolutePath(), getApplicationInfo().nativeLibraryDir);
                require(engine, "Engine did not start");
                server = startFixtureServer();
                String base = "http://127.0.0.1:" + server.getLocalPort();
                verifyEmotes(report, base);
                JSONObject result = new JSONObject(NativeBridge.flutterSceneSourceAction(new JSONObject()
                    .put("action", "add_source").put("typeId", "android_chat_source").put("name", "Multichat fixture").toString()));
                require(result.optBoolean("ok"), "Could not create the real Chat source");
                AtomicReference<List<Long>> ids = new AtomicReference<>(); CountDownLatch done = new CountDownLatch(1);
                NativeChatManager.sourceIds(value -> { ids.set(value); done.countDown(); });
                require(done.await(3, TimeUnit.SECONDS) && ids.get().size() == 1, "Unexpected native chat source count");
                chatId = ids.get().get(0);
                apply(new JSONObject().put("multichat_enabled", true).put("multichat_count", 3)
                    .put("multichat_url_1", base + "/a").put("multichat_url_2", base + "/b").put("multichat_url_3", base + "/a"));
                JSONObject initial = awaitChannels(2, 2);
                require(initial.getJSONObject("messages_by_channel").length() == 2, "Equal message IDs collided between channels");
                report.put("merge_and_namespaced_ids", true).put("duplicate_urls_ignored", true);
                int bSession = channel(initial, "/b").getInt("session");
                int bGeneration = channel(initial, "/b").getInt("generation");
                apply(new JSONObject().put("multichat_show_platform", false).put("chat_style", 4));
                JSONObject styled = awaitChannels(2, 3);
                require(channel(styled, "/b").getInt("session") == bSession && channel(styled, "/b").getInt("generation") == bGeneration,
                    "Style change restarted connections");
                apply(new JSONObject().put("multichat_channel_1", false).put("multichat_channel_3", false));
                JSONObject disabled = awaitChannels(1, 4);
                require(disabled.getJSONObject("messages_by_channel").length() == 1, "Disabled channel kept rendering messages");
                require(channel(disabled, "/b").getInt("session") == bSession, "Disabling one channel restarted another");
                report.put("independent_disable", true).put("style_keeps_connections", true);
                apply(new JSONObject().put("multichat_url_1", base + "/retry").put("multichat_channel_1", true));
                JSONObject recovered = awaitChannels(2, 2);
                require(failingRequests.get() >= 2 && channel(recovered, "/b").getInt("session") == bSession
                    && channel(recovered, "/b").getInt("generation") == bGeneration, "Independent web reconnect failed");
                report.put("independent_http_reconnect", true);
                Bitmap composite = frame(); saveBitmap(composite, "multichat-combined.png"); composite.recycle();
                verifyAllStyles(report);
                apply(new JSONObject().put("multichat_enabled", false).put("url", base + "/legacy"));
                for (int i = 0; i < 100; ++i) {
                    JSONObject state = inspect();
                    if (!state.optBoolean("multichat") && state.optInt("messages") >= 2) break;
                    Thread.sleep(100);
                }
                require(!inspect().optBoolean("multichat") && inspect().getJSONArray("channels").length() == 0, "Single-chat compatibility failed");
                report.put("legacy_single_chat", true);
                apply(new JSONObject().put("url", base + "/emotes").put("chat_render_scale", 2));
                JSONObject emotes = null;
                for (int i = 0; i < 100; ++i) {
                    emotes = inspect();
                    if (emotes.optInt("rendered_emotes") == 2 && emotes.optInt("animated_emotes") == 1) break;
                    Thread.sleep(100);
                }
                require(emotes.getInt("rendered_emotes") == 2 && emotes.getInt("animated_emotes") == 1,
                    "Emotes did not render after an image load without new messages: " + emotes);
                require(emotes.getInt("frame_width") == emotes.getInt("logical_width") * 2
                    && emotes.getInt("frame_height") == emotes.getInt("logical_height") * 2
                    && emotes.getLong("submitted_frames") > 0, "High resolution did not reach native source");
                saveBitmap(frame(), "multichat-emotes-native.png");
                for (int scale : new int[] {1, 3, 2}) {
                    long before = inspect().getLong("submitted_frames");
                    apply(new JSONObject().put("width", 480).put("height", 960).put("chat_render_scale", scale));
                    boolean accepted = false;
                    for (int i = 0; i < 60; ++i) {
                        Thread.sleep(80);
                        JSONObject state = inspect();
                        if (state.optLong("submitted_frames") > before && state.optInt("frame_width") == 480 * scale
                                && state.optInt("frame_height") == 960 * scale) { accepted = true; break; }
                    }
                    require(accepted, "Chat resize did not reach compositor for scale " + scale);
                    report.put("chat_raster_" + scale, (480 * scale) + "x" + (960 * scale));
                }
                if (getIntent().getBooleanExtra("verify_vertical", false) && getPackageName().endsWith(".egmtest"))
                    verifyVertical(report);
                report.put("image_load_redraw_without_new_messages", true).put("native_double_resolution", true).put("pass", true);
            }
        } catch (Throwable error) {
            try { report.put("pass", false).put("error", error.toString()).put("state", inspect()); } catch (Exception ignored) { }
        } finally {
            if (live && chatId == LIVE_ID) NativeChatManager.destroy(chatId);
            if (live && restoreHidden) NativeChatManager.setVisible(chatId, false);
            if (engine) NativeBridge.flutterStopEngine();
            if (server != null) try { server.close(); } catch (Exception ignored) { }
        }
        try { Files.write(new File(getFilesDir(), live ? "multichat-live.json" : "multichat-test.json").toPath(), report.toString(2).getBytes(StandardCharsets.UTF_8)); }
        catch (Exception error) { android.util.Log.e("MultichatTest", "Report write failed", error); }
        String text = report.toString(); main.post(() -> label.setText(text));
    }

    private JSONObject runLive() throws Exception {
        String youtube = getIntent().getStringExtra("youtube_url"), kick = getIntent().getStringExtra("kick_url");
        require(youtube != null && kick != null, "Both live URLs are required");
        String source = getIntent().getStringExtra("configure_source");
        String config = "obs-multichat:" + new JSONObject().put("show_platform", true).put("show_channel", true)
            .put("channels", new JSONArray().put(new JSONObject().put("url", youtube)).put(new JSONObject().put("url", kick)));
        if (source == null || source.isEmpty()) {
            NativeChatManager.createOrUpdate(chatId, config, 0, 22, 0, "38BDF8", 480, 960, 2, true);
        } else {
            chatId = configureSource(source, youtube, kick);
            require(chatId != 0, "The existing Chat source could not be configured");
            Thread.sleep(800);
            NativeBridge.saveAllState();
            restoreHidden = !inspect().optBoolean("visible", true);
            NativeChatManager.setVisible(chatId, true);
        }
        JSONObject snapshot = null;
        for (int i = 0; i < 70 && !cancelled; ++i) {
            Thread.sleep(1000); snapshot = inspect();
            Bitmap bitmap = frame();
            JSONObject display = snapshot;
            main.post(() -> { if (!isFinishing()) { label.setText(display.toString()); if (bitmap != null) image.setImageBitmap(bitmap); } });
            JSONArray channels = snapshot.optJSONArray("channels");
            boolean imagesReady = !getIntent().getBooleanExtra("verify_emotes", false)
                || snapshot.optInt("rendered_emotes") > 0;
            if (imagesReady && channels != null && channels.length() == 2 && channels.getJSONObject(0).optLong("received") > 0 && channels.getJSONObject(1).optLong("received") > 0) {
                saveBitmap(frame(), "multichat-live.png");
                return new JSONObject().put("pass", true).put("real_messages_both_platforms", true).put("state", snapshot);
            }
        }
        return new JSONObject().put("pass", false).put("state", snapshot).put("error", "No real messages received from both channels within 70 seconds");
    }

    private NativeChatImages.Image loadImage(String url) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        NativeChatImages.Image image = NativeChatImages.get(url, false, ready::countDown);
        if (image != null) return image;
        if (NativeChatImages.get(url, false, ready::countDown) != null) ready.countDown();
        require(ready.await(18, TimeUnit.SECONDS), "Shared image callbacks stalled: " + url);
        image = NativeChatImages.get(url, false, null);
        require(image != null, "Image failed to decode: " + url); return image;
    }

    private void verifyEmotes(JSONObject report, String base) throws Exception {
        String unicode = "😀 Kappa ❤️ Kappa";
        List<NativeChatRenderer.Segment> twitch = NativeChatEmotes.twitch(unicode, "25:2-6,11-15/88:999-1000");
        StringBuilder original = new StringBuilder(); int count = 0;
        for (NativeChatRenderer.Segment segment : twitch) {
            original.append(segment.text);
            if (segment.emoteUrl != null) { count++; require("Kappa".equals(segment.text), "Twitch Unicode offset split an emote"); }
        }
        require(count == 2 && unicode.equals(original.toString()), "Twitch Unicode message changed");
        List<NativeChatRenderer.Segment> kick = NativeChatEmotes.kick("😀 [emote:1730760:emojiCrave] [emote:25]");
        count = 0; for (NativeChatRenderer.Segment segment : kick) if (segment.emoteUrl != null) count++;
        require(count == 2, "Kick emotes were not recognized");
        report.put("twitch_unicode_emote_positions", true).put("kick_emote_tokens", true);
        NativeChatImages.Image gif = loadImage(base + "/emote.gif"); loadImage(base + "/emote.png");
        require(gif.animated(), "GIF was flattened instead of animated");
        Bitmap first = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
        Bitmap second = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
        android.graphics.Rect bounds = new android.graphics.Rect(0, 0, 32, 32);
        gif.draw(new android.graphics.Canvas(first), bounds, 0);
        gif.draw(new android.graphics.Canvas(second), bounds, 180);
        require(Color.alpha(first.getPixel(16, 16)) > 200 && first.getPixel(16, 16) != second.getPixel(16, 16)
            && Color.alpha(first.getPixel(0, 0)) == 0, "GIF animation frames or transparency missing");
        first.recycle(); second.recycle();
        NativeChatRenderer.Config cfg = new NativeChatRenderer.Config(); cfg.fontPx = 26; cfg.bgOpacity = 0;
        List<NativeChatRenderer.ChatMessage> messages = Collections.singletonList(new NativeChatRenderer.ChatMessage("emotes", "Emotes", Color.CYAN,
            "", "", Arrays.asList(NativeChatRenderer.Segment.text("😀 "), NativeChatRenderer.Segment.emote(base + "/emote.gif", "GIF"),
                NativeChatRenderer.Segment.emote(base + "/emote.png", "PNG")), 0, false));
        for (int style = 0; style < 10; ++style) for (int scale = 1; scale <= 3; ++scale) {
            cfg.style = style; cfg.renderScale = scale; int[] size = NativeChatRenderer.frameSize(cfg);
            require(size[0] == 460 * scale && size[1] == 720 * scale, "Resolution scale missing");
            Bitmap bitmap = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888);
            NativeChatRenderer renderer = new NativeChatRenderer();
            require(renderer.render(bitmap, messages, cfg, 1000, () -> { }) && renderer.renderedEmotes == 2
                && renderer.animatedEmotes == 1 && Color.alpha(bitmap.getPixel(0, 0)) == 0, "Emote rendering failed in style " + style);
            if (style == 0 && scale == 2) saveBitmap(bitmap, "multichat-emotes-hd.png");
            bitmap.recycle();
        }
        cfg.width = cfg.height = 1920; cfg.renderScale = 3; int[] bounded = NativeChatRenderer.frameSize(cfg);
        require(bounded[0] <= 4096 && bounded[1] <= 4096 && (long) bounded[0] * bounded[1] <= 8294400, "Render allocation unbounded");
        report.put("animated_gif_frames_and_alpha", true).put("ten_styles_emotes_at_three_resolutions", true)
            .put("resolution_allocation_limit", true);
        if (getIntent().getBooleanExtra("verify_emotes", false)) {
            NativeChatImages.Image actualKick = loadImage("https://files.kick.com/emotes/1730760/fullsize");
            NativeChatImages.Image actualTwitch = loadImage("https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/3.0");
            report.put("kick_cdn_image", actualKick.width > 0).put("kick_cdn_animated", actualKick.animated())
                .put("twitch_cdn_image", actualTwitch.width > 0);
        }
    }

    private void verifyAllStyles(JSONObject report) throws Exception {
        long now = SystemClock.uptimeMillis();
        List<NativeChatRenderer.ChatMessage> messages = Arrays.asList(
            new NativeChatRenderer.ChatMessage("1", "YouTube user", Color.CYAN, "MOD", "", Collections.singletonList(NativeChatRenderer.Segment.text("Mensaje YouTube")), now - 1000, false, "youtube", "canal-a", "a"),
            new NativeChatRenderer.ChatMessage("2", "Twitch user", Color.CYAN, "SUB", "", Collections.singletonList(NativeChatRenderer.Segment.text("Mensaje Twitch")), now - 1000, false, "twitch", "canal-b", "b"),
            new NativeChatRenderer.ChatMessage("3", "Kick user", Color.CYAN, "", "", Collections.singletonList(NativeChatRenderer.Segment.text("Mensaje Kick")), now - 1000, false, "kick", "canal-c", "c"));
        NativeChatRenderer renderer = new NativeChatRenderer(); NativeChatRenderer.Config cfg = new NativeChatRenderer.Config();
        cfg.width = 460; cfg.height = 720; cfg.bgOpacity = 0; cfg.showPlatform = cfg.showChannel = true;
        for (int style = 0; style < 10; ++style) {
            cfg.style = style;
            Bitmap bitmap = Bitmap.createBitmap(460, 720, Bitmap.Config.ARGB_8888);
            renderer.render(bitmap, messages, cfg, now, () -> { });
            int[] data = new int[460 * 720]; bitmap.getPixels(data, 0, 460, 0, 0, 460, 720);
            int red = 0, purple = 0, green = 0;
            for (int pixel : data) { if (pixel == 0xFFFF0033) red++; if (pixel == 0xFF9146FF) purple++; if (pixel == 0xFF53FC18) green++; }
            require(red > 8 && purple > 8 && green > 8 && Color.alpha(bitmap.getPixel(0, 0)) == 0, "Platform icons or alpha missing in style " + style);
            saveBitmap(bitmap, "multichat-style-" + style + ".png"); bitmap.recycle();
        }
        report.put("ten_styles_platform_icons_and_alpha", true);
    }

    private ServerSocket startFixtureServer() throws Exception {
        ServerSocket server = new ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"));
        new Thread(() -> {
            while (!server.isClosed()) try (Socket socket = server.accept()) {
                socket.setSoTimeout(2000);
                java.io.BufferedReader input = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                String first = input.readLine(); String line;
                while ((line = input.readLine()) != null && !line.isEmpty()) { }
                String path = first != null ? first.split(" ")[1] : "/";
                if (path.equals("/emote.gif") || path.equals("/emote.png")) {
                    byte[] body;
                    try (java.io.InputStream asset = getAssets().open("chat-test" + path)) { body = asset.readAllBytes(); }
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: image/" + (path.endsWith("gif") ? "gif" : "png")
                        + "\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    socket.getOutputStream().write(body); continue;
                }
                boolean fail = path.equals("/retry") && failingRequests.incrementAndGet() == 1;
                String html = "<body><script>var i=0;function send(){var e=document.createElement('yt-live-chat-text-message-renderer');"
                    + "e.id='same-id-'+i++;var a=document.createElement('span');a.id='author-name';a.textContent=" + JSONObject.quote(path) + ";"
                    + "var m=document.createElement('span');m.id='message';m.textContent='mensaje '+i;"
                    + (path.equals("/emotes") ? "m.innerHTML='😀 <img src=\"/emote.gif\" alt=\"GIF\"><img src=\"/emote.png\" alt=\"PNG\">';" : "")
                    + "e.append(a,m);document.body.append(e)}send();"
                    + (path.equals("/emotes") ? "" : "setInterval(send,300)") + "</script></body>";
                if (fail) html = "<html><body>Temporary fixture outage</body></html>";
                byte[] body = html.getBytes(StandardCharsets.UTF_8);
                socket.getOutputStream().write(("HTTP/1.1 " + (fail ? "503 Service Unavailable" : "200 OK")
                    + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().write(body);
            } catch (Exception ignored) { }
        }, "Multichat-fixture").start();
        return server;
    }

    @Override protected void onDestroy() { cancelled = true; super.onDestroy(); }
}
