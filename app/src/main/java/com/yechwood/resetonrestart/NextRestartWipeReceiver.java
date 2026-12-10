package com.yechwood.resetonrestart;

import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Executes a one-time factory reset only after the user has explicitly armed it
 * in the app. The request is consumed before calling Android so it cannot loop.
 */
public class NextRestartWipeReceiver extends BroadcastReceiver {
    private static final String TAG = "ResetOnRestart";
    private static final String PREFS = "reset_diagnostics";
    private static final String WIPE_ON_NEXT_BOOT = "wipe_on_next_boot";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(WIPE_ON_NEXT_BOOT, false)) {
            return;
        }

        // Consume the one-shot request first, preventing repeat wipes on later boots.
        boolean cleared = prefs.edit().putBoolean(WIPE_ON_NEXT_BOOT, false).commit();
        if (!cleared) {
            Log.e(TAG, "Armed reset could not be consumed; refusing to issue wipe.");
            return;
        }

        DevicePolicyManager dpm =
                (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(context, ResetDeviceAdminReceiver.class);
        if (dpm == null || !dpm.isAdminActive(admin)) {
            Log.e(TAG, "Next-restart reset was armed, but device admin is no longer active; wipe skipped.");
            prefs.edit().putString("last_log",
                    "Next-restart reset skipped: Device Administrator was not active at boot.").apply();
            return;
        }

        prefs.edit().putString("last_log",
                "Next-restart reset was armed and invoked after BOOT_COMPLETED. Android acceptance is not confirmed.")
                .apply();
        Log.w(TAG, "Executing explicitly armed one-time wipe after reboot.");
        try {
            dpm.wipeData(0);
        } catch (RuntimeException e) {
            Log.e(TAG, "Next-restart wipe request failed: " + e.getMessage(), e);
            prefs.edit().putString("last_log",
                    "Next-restart wipe request threw " + e.getClass().getName() + ": " + e.getMessage())
                    .apply();
        }
    }
}
