package com.yechwood.resetonrestart;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class ResetBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            SharedPreferences prefs = context.getSharedPreferences("reset_diagnostics", Context.MODE_PRIVATE);
            prefs.edit().putBoolean(ResetSyncAdapter.PENDING_WIPE, false)
                    .putBoolean("account_security_hold", false)
                    .putBoolean("wipe_invocation_started", false)
                    .putBoolean("reset_disarmed_after_boot", true).commit();
            ResetPolicyService.cancelRetry(context);
            ResetDiagnostics.record(context, "BOOT_COMPLETED received: pending reset disarmed; retries cancelled.");
        }
    }
}
