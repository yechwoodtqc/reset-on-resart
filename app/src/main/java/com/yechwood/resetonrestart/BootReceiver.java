package com.yechwood.resetonrestart;

import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Android 6 compatible, deliberately minimal boot handler.
 * Device Administrator does not grant an earlier boot hook: BOOT_COMPLETED
 * is the earliest public broadcast available to this app on API 23.
 */
public class BootReceiver extends BroadcastReceiver {
    static final String PREFS = "reset_state";
    static final String PENDING = "pending_reset";
    private static final String TAG = "ResetOnRestart";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }

        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(PENDING, false)) {
            return;
        }

        DevicePolicyManager dpm =
                (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName admin =
                new ComponentName(context, ResetDeviceAdminReceiver.class);

        if (dpm == null || !dpm.isAdminActive(admin)) {
            Log.e(TAG, "Reset remains armed, but Device Administrator is not active.");
            return;
        }

        // Persist the one-shot state before invoking the system reset operation.
        // commit() is intentional: the process may be terminated immediately by wipeData().
        if (!prefs.edit().putBoolean(PENDING, false).commit()) {
            Log.e(TAG, "Could not persist one-shot reset state; not issuing wipe request.");
            return;
        }

        try {
            dpm.wipeData(0);
        } catch (RuntimeException e) {
            prefs.edit().putBoolean(PENDING, true).commit();
            Log.e(TAG, "Android rejected the factory-reset request.", e);
        }
    }
}
