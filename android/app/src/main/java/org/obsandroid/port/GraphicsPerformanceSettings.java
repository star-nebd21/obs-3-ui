// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Build;
import org.json.JSONObject;

final class GraphicsPerformanceSettings {
    static boolean isEnabled(Context context) {
        return context.getSharedPreferences("obs_android_prefs", Context.MODE_PRIVATE)
            .getBoolean("adaptive_performance", false);
    }

    static void setEnabled(Context context, boolean enabled) {
        NativeBridge.setPerformanceHintsEnabled(enabled);
        context.getSharedPreferences("obs_android_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("adaptive_performance", enabled).apply();
    }

    static void show(Activity activity) {
        if (Build.VERSION.SDK_INT < 33) {
            new AlertDialog.Builder(activity).setTitle("Adaptive performance")
                .setMessage("Native performance hints require Android 13 or later. OBS continues to use standard thermal control.")
                .setPositiveButton("Close", null).show();
            return;
        }
        String status = "Availability will be checked when enabled.";
        try {
            JSONObject stats = new JSONObject(NativeBridge.getPerformanceHintsStats());
            if (stats.optBoolean("thermalSuspended")) status = "Suspended due to temperature.";
            else if (stats.optBoolean("active")) status = "Active on the composition thread.";
            else if (stats.optInt("availability") < 0) status = "This system does not provide native ADPF.";
            else if (stats.optInt("lastError") != 0) status = "The system could not create or maintain the session.";
            else if (!stats.optBoolean("enabled")) status = "Disabled.";
        } catch (Exception ignored) {}
        boolean[] choice = {isEnabled(activity)};
        new AlertDialog.Builder(activity).setTitle("Adaptive performance (ADPF)")
            .setMessage(status + "\n\nOBS tells Android how long composition takes. Android decides how to distribute resources. This does not change resolution, bitrate, or FPS; it is suspended at high temperatures. Benefits depend on the device.")
            .setPositiveButton(choice[0] ? "Disable" : "Enable", (dialog, which) -> setEnabled(activity, !choice[0]))
            .setNegativeButton("Close", null).show();
    }
    private GraphicsPerformanceSettings() {}
}
