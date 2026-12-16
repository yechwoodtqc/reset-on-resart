package com.lge.resetonrestart;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

public class ResetPolicyService extends Service {
    private static final String TAG = "ResetPolicyService";
    private static final String PREFS = "reset_diagnostics";
    static final String ACTION_RETRY = "com.lge.resetonrestart.RETRY_RESET";
    static final String ACTION_DISPATCH = "com.lge.resetonrestart.DIRECT_RESET";
    static final int MAX_ATTEMPTS = 5;
    static final long RETRY_DELAY_MS = 1_000L;

    private final IResetPolicyService.Stub binder = new IResetPolicyService.Stub() {
        @Override public void requestWipe(int flags, String source) throws RemoteException {
            performWipe(flags, source);
        }
    };

    @Override public IBinder onBind(Intent intent) { return binder; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_DISPATCH.equals(intent.getAction())) {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            ResetDiagnostics.record(this, "Direct reset dispatch received by policy service; SyncManager bypassed.");
            performWipe(prefs.getInt("pending_wipe_flags", 0),
                    prefs.getString("pending_wipe_source", "Direct policy-service dispatch"));
        } else if (intent != null && ACTION_RETRY.equals(intent.getAction())) {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            performWipe(prefs.getInt("pending_wipe_flags", 0), "Scheduled 1-second retry");
        }
        return START_NOT_STICKY;
    }

    private synchronized void performWipe(int flags, String source) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.getBoolean(ResetSyncAdapter.PENDING_WIPE, false)) {
            ResetDiagnostics.record(this, "Reset attempt skipped: request is not armed; source=" + source);
            return;
        }
        int attempt = prefs.getInt("reset_retry_attempts", 0);
        if (attempt >= MAX_ATTEMPTS) {
            disarm(prefs);
            ResetDiagnostics.record(this, "Five-attempt retry window ended after " + attempt + " attempts; request disarmed.");
            return;
        }
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, ResetDeviceAdminReceiver.class);
        boolean active = dpm != null && dpm.isAdminActive(admin);
        boolean wipePolicy = active && dpm.hasGrantedPolicy(admin,
                android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA);
        if (!active || !wipePolicy) {
            disarm(prefs);
            ResetDiagnostics.record(this, "Reset retries disarmed: adminActive=" + active
                    + "; wipePolicyGranted=" + wipePolicy + "; source=" + source);
            return;
        }

        int nextAttempt = attempt + 1;
        if (!prefs.edit().putInt("reset_retry_attempts", nextAttempt)
                .putBoolean("wipe_invocation_started", true).commit()) {
            ResetDiagnostics.record(this, "Reset attempt aborted: could not persist attempt counter.");
            return;
        }
        ResetDiagnostics.record(this, "One-second reset retry " + nextAttempt + "/" + MAX_ATTEMPTS
                + " in :policy; pid=" + android.os.Process.myPid()
                + "; adminActive=true; wipePolicyGranted=true; flags=" + flags + "; source=" + source);
        try {
            dpm.wipeData(flags);
            ResetDiagnostics.record(this, "wipeData(" + flags + ") returned on attempt " + nextAttempt + ".");
        } catch (RuntimeException e) {
            ResetDiagnostics.record(this, "wipeData threw on attempt " + nextAttempt + ": "
                    + e.getClass().getName() + ": " + e.getMessage());
            Log.e(TAG, "wipeData failed", e);
        }

        if (nextAttempt < MAX_ATTEMPTS && prefs.getBoolean(ResetSyncAdapter.PENDING_WIPE, false)) {
            scheduleRetry(this);
        } else {
            disarm(prefs);
            ResetDiagnostics.record(this, "Five-attempt retry window ended; request disarmed.");
        }
    }

    private void disarm(SharedPreferences prefs) {
        prefs.edit().putBoolean(ResetSyncAdapter.PENDING_WIPE, false)
                .putBoolean("account_security_hold", false).commit();
        cancelRetry(this);
    }

    static void scheduleRetry(Context context) {
        Intent intent = new Intent(context, ResetRetryReceiver.class);
        intent.setAction(ACTION_RETRY);
        PendingIntent pending = PendingIntent.getBroadcast(context, 7812, intent, PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) {
            alarms.setExact(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + RETRY_DELAY_MS, pending);
            ResetDiagnostics.record(context, "Next reset retry scheduled in 1 second.");
        }
    }

    static void cancelRetry(Context context) {
        Intent intent = new Intent(context, ResetRetryReceiver.class);
        intent.setAction(ACTION_RETRY);
        PendingIntent pending = PendingIntent.getBroadcast(context, 7812, intent, PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) alarms.cancel(pending);
        pending.cancel();
    }
}