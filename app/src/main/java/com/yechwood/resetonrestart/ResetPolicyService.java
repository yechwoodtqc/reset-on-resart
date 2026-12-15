package com.yechwood.resetonrestart;

import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

public class ResetPolicyService extends Service {
    private static final String TAG = "ResetPolicyService";
    private static final String PREFS = "reset_diagnostics";

    private final IResetPolicyService.Stub binder = new IResetPolicyService.Stub() {
        @Override public void requestWipe(int flags, String source) throws RemoteException {
            performWipe(flags, source);
        }
    };

    @Override public IBinder onBind(Intent intent) { return binder; }

    private void performWipe(int flags, String source) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.getBoolean(ResetSyncAdapter.PENDING_WIPE, false)) {
            ResetDiagnostics.record(this, "POLICY REJECTED: no armed SyncManager wipe request; source=" + source);
            return;
        }

        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, ResetDeviceAdminReceiver.class);
        boolean active = dpm != null && dpm.isAdminActive(admin);
        boolean wipePolicy = active && dpm.hasGrantedPolicy(admin,
                android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA);
        if (!active || !wipePolicy) {
            prefs.edit().putBoolean(ResetSyncAdapter.PENDING_WIPE, false).commit();
            ResetDiagnostics.record(this, "POLICY REJECTED and cleared request: adminActive="
                    + active + "; wipePolicyGranted=" + wipePolicy + "; source=" + source);
            return;
        }

        // Consume the one-shot durably before entering the destructive system call.
        boolean consumed = prefs.edit().putBoolean(ResetSyncAdapter.PENDING_WIPE, false)
                .putBoolean("wipe_invocation_started", true).commit();
        if (!consumed) {
            ResetDiagnostics.record(this, "POLICY ABORTED: could not persist one-shot consumption.");
            return;
        }

        ResetDiagnostics.record(this, "POLICY INVOCATION STARTED in :policy; pid="
                + android.os.Process.myPid() + "; adminActive=true; wipePolicyGranted=true"
                + "; flags=" + flags + "; source=" + source);
        try {
            dpm.wipeData(flags);
            ResetDiagnostics.record(this, "DevicePolicyManager.wipeData(" + flags
                    + ") returned from :policy process. Android/LG reset scheduling is not independently confirmed.");
        } catch (RuntimeException e) {
            prefs.edit().putBoolean("wipe_invocation_started", false)
                    .putBoolean("account_security_hold", false).commit();
            ResetDiagnostics.record(this, "wipeData threw " + e.getClass().getName()
                    + ": " + e.getMessage() + "; cleared invocation marker and released account hold.");
            Log.e(TAG, "wipeData failed", e);
        }
    }
}