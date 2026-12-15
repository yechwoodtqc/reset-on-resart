package com.yechwood.resetonrestart;

import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import java.text.DateFormat;
import java.util.Date;

/**
 * Exchange-inspired policy endpoint. It lives in a separate process but remains
 * inside this single APK/package and uses this package's active Device Admin.
 */
public class ResetPolicyService extends Service {
    private static final String TAG = "ResetPolicyService";
    private static final String PREFS = "reset_diagnostics";
    private static final String LAST_LOG = "last_log";

    private final IResetPolicyService.Stub binder = new IResetPolicyService.Stub() {
        @Override
        public void requestWipe(int flags, String source) throws RemoteException {
            performWipe(flags, source);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    private void record(String message) {
        String entry = DateFormat.getDateTimeInstance().format(new Date()) + "\\n" + message;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(LAST_LOG, entry).commit();
        Log.i(TAG, message);
    }

    private void performWipe(int flags, String source) {
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, ResetDeviceAdminReceiver.class);
        boolean active = dpm != null && dpm.isAdminActive(admin);
        boolean wipePolicy = active && dpm.hasGrantedPolicy(admin,
                android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA);
        record(source + ": policy-process Binder request received; pid=" + android.os.Process.myPid()
                + "; adminActive=" + active + "; wipePolicyGranted=" + wipePolicy
                + "; flags=" + flags);
        if (!active || !wipePolicy) {
            record("REJECTED: this app is not an active wipe-data administrator.");
            return;
        }
        try {
            dpm.wipeData(flags);
            record(source + ": DevicePolicyManager.wipeData(" + flags
                    + ") returned in policy process; Android reset scheduling remains unverified.");
        } catch (RuntimeException e) {
            record(source + ": wipeData failed in policy process: "
                    + e.getClass().getName() + ": " + e.getMessage());
            Log.e(TAG, "wipeData failed", e);
        }
    }
}
