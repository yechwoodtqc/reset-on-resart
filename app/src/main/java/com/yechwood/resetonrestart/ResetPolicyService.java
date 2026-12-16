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
import android.os.SystemClock;
import android.os.RemoteException;
import android.util.Log;

public class ResetPolicyService extends Service {
    private static final String TAG = "ResetPolicyService";
    private static final String PREFS = "reset_diagnostics";
    static final String ACTION_RETRY = "com.lge.resetonrestart.RETRY_RESET";
    static final String ACTION_DISPATCH = "com.lge.resetonrestart.DIRECT_RESET";
    static final long RETRY_WINDOW_MS = 5_000L;
    // Retained for the legacy alarm helper; the active path uses the immediate loop.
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
        final long started = SystemClock.elapsedRealtime();
        final long deadline = started + RETRY_WINDOW_MS;
        int attempt = prefs.getInt("reset_retry_attempts", 0);
        ResetDiagnostics.record(this, "Starting rapid direct wipe attempts for up to 5 seconds; no intentional delay between calls; source=" + source);
        while (SystemClock.elapsedRealtime() < deadline
                && prefs.getBoolean(ResetSyncAdapter.PENDING_WIPE, false)) {
            attempt++;
            if (!prefs.edit().putInt("reset_retry_attempts", attempt)
                    .putBoolean("wipe_invocation_started", true).commit()) {
                ResetDiagnostics.record(this, "Retry loop stopped: could not persist attempt counter.");
                break;
            }
            try {
                dpm.wipeData(flags);
            } catch (RuntimeException e) {
                Log.e(TAG, "wipeData failed on rapid attempt " + attempt, e);
                ResetDiagnostics.record(this, "wipeData threw on rapid attempt " + attempt + ": "
                        + e.getClass().getName() + ": " + e.getMessage());
            }
        }
        disarm(prefs);
        ResetDiagnostics.record(this, "Rapid retry window ended; total wipeData invocations recorded="
                + attempt + "; elapsedMs=" + (SystemClock.elapsedRealtime() - started) + "; request disarmed.");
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