// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

/** Consent is an explicit user action, never a side effect of loading a scene. */
public final class ScreenCaptureController {
    private static volatile boolean requested;
    private static volatile boolean requesting;
    private static boolean manualRequest;
    private static volatile boolean audio;
    static final int REQUEST_CODE = 0x4f42;
    // Flags from notify_screen_configuration in android-sources.cpp.
    private static final int AUDIO = 1, VISIBLE = 2, KEEP = 4, PRESENT = 8;
    private static boolean videoVisible, keepSession, hasSource;
    private static boolean videoRequested;
    private static boolean playbackRequested;
    private static boolean videoWithAudio;
    private static boolean sourceAudio;
    private static int sourceMaxDimension;
    private static volatile int maxDimension = 1920;
    private static volatile String lastState = "stopped";

    private ScreenCaptureController() {}

    public static synchronized void configure(Context context, int kind, boolean enabled, int flags, int maxDim) {
        if (kind == 2) {
            boolean wasEnabled = videoRequested;
            videoRequested = enabled;
            videoWithAudio = (flags & AUDIO) != 0;
            videoVisible = (flags & VISIBLE) != 0;
            keepSession = (flags & KEEP) != 0;
            hasSource = (flags & PRESENT) != 0;
            if (wasEnabled || !hasSource) manualRequest = false;
        } else playbackRequested = enabled;
        requested = videoRequested || playbackRequested || manualRequest;
        audio = playbackRequested || (videoVisible && videoWithAudio);
        if (maxDim >= 720 && maxDim <= 2560) maxDimension = maxDim;
        if (CaptureService.screenActive) {
            // Multiple scenes may hide and show sources in successive callbacks.
            // Coalesce them so a transition cannot revoke the current projection.
            MAIN.removeCallbacks(applyDemand);
            MAIN.postDelayed(applyDemand, videoVisible || playbackRequested ? 0 : 350);
        } else if (!requesting && !"starting".equals(lastState) && !"denied".equals(lastState)) {
            lastState = requested ? "needs_permission" : "stopped";
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable applyDemand = ScreenCaptureController::applyDemand;
    private static synchronized void applyDemand() {
        boolean video = videoVisible && (videoRequested || manualRequest);
        boolean retain = hasSource && keepSession && (videoRequested || manualRequest);
        CaptureService.updateProjection(video, playbackRequested || (video && videoWithAudio),
                maxDimension, retain);
    }

    static synchronized void started() {
        lastState = "active";
        MAIN.removeCallbacks(applyDemand);
        if (hasSource || playbackRequested || !manualRequest) MAIN.post(applyDemand);
    }

    public static String status() {
        if (CaptureService.screenActive) return "active";
        if (requesting) return "requesting";
        if (!requested) return "stopped";
        return "stopped".equals(lastState) || "active".equals(lastState) ? "needs_permission" : lastState;
    }

    public static void request(Activity activity) {
        request(activity, false, 0);
    }

    static void requestFromSource(Activity activity, boolean audio, int maxDim) {
        request(activity, audio, maxDim >= 720 && maxDim <= 2560 ? maxDim : 1920);
    }

    private static void request(Activity activity, boolean captureAudio, int captureMaxDim) {
        if (activity == null) return;
        new Handler(Looper.getMainLooper()).post(() -> {
            if (activity.isFinishing() || activity.isDestroyed() || requesting) return;
            if (CaptureService.screenActive) {
                Toast.makeText(activity, "Screen capture is already active.", Toast.LENGTH_SHORT).show();
                return;
            }
            if ("starting".equals(lastState)) return;
            synchronized (ScreenCaptureController.class) {
                // Preserve an explicit request if capture callbacks change while the consent UI is open.
                manualRequest = !videoRequested && (captureMaxDim > 0 || !playbackRequested);
                requested = true;
                requesting = true;
                sourceAudio = captureAudio;
                sourceMaxDimension = captureMaxDim;
            }
            lastState = "requesting";
            try {
                android.media.projection.MediaProjectionManager manager =
                    activity.getSystemService(android.media.projection.MediaProjectionManager.class);
                if (manager == null) throw new IllegalStateException("MediaProjection unavailable");
                activity.startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CODE);
            } catch (Exception error) {
                synchronized (ScreenCaptureController.class) {
                    requesting = false;
                    manualRequest = false;
                    sourceMaxDimension = 0;
                }
                lastState = "error";
                Log.e("ObsScreenConsent", "Could not open the consent activity", error);
                Toast.makeText(activity, "Could not open the capture permission prompt. You can try again.", Toast.LENGTH_LONG).show();
            }
        });
    }

    static synchronized void captureStopped(boolean failed) {
        MAIN.removeCallbacks(applyDemand);
        manualRequest = false;
        requested = videoRequested || playbackRequested;
        lastState = failed ? "error" : "needs_permission";
    }

    static void complete(Activity activity, int resultCode, Intent consent) {
        final boolean granted = resultCode == Activity.RESULT_OK && consent != null;
        final boolean captureAudio;
        final int captureMaxDimension;
        synchronized (ScreenCaptureController.class) {
            captureAudio = sourceMaxDimension == 0 ? audio : sourceAudio || playbackRequested;
            captureMaxDimension = sourceMaxDimension == 0 ? maxDimension : sourceMaxDimension;
            sourceMaxDimension = 0;
            requesting = false;
            if (!granted) { manualRequest = false; requested = videoRequested || playbackRequested; }
        }
        if (!granted) {
            lastState = "denied";
            Toast.makeText(activity, "Capture is not active. You can try again from Screen.", Toast.LENGTH_LONG).show();
            return;
        }
        lastState = "starting";
        try {
            activity.startForegroundService(new Intent(activity, CaptureService.class)
                .setAction(CaptureService.SCREEN).putExtra("resultCode", resultCode)
                .putExtra("consent", consent).putExtra("audio", captureAudio)
                .putExtra("maxDim", captureMaxDimension));
        } catch (Exception error) {
            lastState = "error";
            Log.e("ObsScreenConsent", "Could not start the capture service", error);
            Toast.makeText(activity, "Could not start capture. You can try again.", Toast.LENGTH_LONG).show();
        }
    }
}
