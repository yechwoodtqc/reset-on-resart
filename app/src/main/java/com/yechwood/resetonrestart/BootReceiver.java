package com.yechwood.resetonrestart;

import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {
    static final String PREFS = "reset_state";
    static final String PENDING = "pending_reset";
    private static final String TAG = "ResetOnRestart";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;

        final boolean lockedBoot =
                "android.intent.action.LOCKED_BOOT_COMPLETED".equals(intent.getAction());

        if (lockedBoot && Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        if (!lockedBoot && !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;

        // On Android 7+, device-protected storage is available before the first unlock.
        // Android 6 continues to use normal app storage and BOOT_COMPLETED.
        Context storageContext = context;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            storageContext = context.createDeviceProtectedStorageContext();
        }

        SharedPreferences prefs =
                storageContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean pending = prefs.getBoolean(PENDING, false);

        // Compatibility with reset requests armed by older app versions, which used
        // credential-protected preferences. This fallback is only accessed after unlock.
        if (!pending && !lockedBoot) {
            Context credentialContext = context;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                credentialContext = context.createCredentialProtectedStorageContext();
            }
            SharedPreferences legacy =
                    credentialContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            pending = legacy.getBoolean(PENDING, false);
        }

        if (!pending) return;

        DevicePolicyManager dpm =
                (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName admin =
                new ComponentName(context, ResetDeviceAdminReceiver.class);

        if (dpm == null || !dpm.isAdminActive(admin)) {
            Log.e(TAG, "Pending reset retained: Device Administrator is not active.");
            return;
        }

        try {
            // Clear synchronously immediately before requesting the reset, preventing
            // a second BOOT_COMPLETED delivery from issuing a duplicate wipe request.
            prefs.edit().putBoolean(PENDING, false).commit();
            if (!lockedBoot && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                context.createCredentialProtectedStorageContext()
                        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putBoolean(PENDING, false).commit();
            }
            dpm.wipeData(0);
        } catch (RuntimeException e) {
            // Preserve the request so the normal BOOT_COMPLETED event can retry.
            prefs.edit().putBoolean(PENDING, true).commit();
            Log.e(TAG, "Factory reset request failed; pending request retained.", e);
        }
    }
}
