package com.yechwood.resetonrestart;

import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import java.text.DateFormat;
import java.util.Date;

public class ResetOnBootReceiver extends BroadcastReceiver {
    private static final String TAG = "ResetOnRestart";
    private static final String PREFS = "reset_diagnostics";
    private static final String ARMED_RESET = "armed_reset";
    private static final String LAST_LOG = "last_log";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(ARMED_RESET, false)) return;

        // Consume the one-shot request first; never loop-reset if the system blocks the call.
        prefs.edit().putBoolean(ARMED_RESET, false).commit();

        DevicePolicyManager dpm = (DevicePolicyManager)
                context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(context, ResetDeviceAdminReceiver.class);
        if (dpm == null || !dpm.isAdminActive(admin)
                || !dpm.hasGrantedPolicy(admin, android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA)) {
            record(prefs, "BOOT_COMPLETED received, but device admin or WIPE_DATA policy is not active. No wipe call made.");
            return;
        }

        record(prefs, "BOOT_COMPLETED received. Calling Exchange-style wipeData(WIPE_EXTERNAL_STORAGE) from boot receiver.");
        try {
            dpm.wipeData(DevicePolicyManager.WIPE_EXTERNAL_STORAGE);
            record(prefs, "Boot-time wipeData(1) returned. Android/LG reset scheduling is not confirmed.");
        } catch (RuntimeException e) {
            record(prefs, "Boot-time wipeData(1) threw " + e.getClass().getName() + ": " + e.getMessage());
            Log.e(TAG, "Boot-time wipe request failed", e);
        }
    }

    private void record(SharedPreferences prefs, String message) {
        String entry = DateFormat.getDateTimeInstance().format(new Date()) + "\n" + message;
        prefs.edit().putString(LAST_LOG, entry).commit();
        Log.i(TAG, message);
    }
}
