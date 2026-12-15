package com.yechwood.resetonrestart;

import android.accounts.Account;
import android.content.AbstractThreadedSyncAdapter;
import android.content.ContentProviderClient;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SyncResult;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class ResetSyncAdapter extends AbstractThreadedSyncAdapter {
    private static final String TAG = "ResetSyncAdapter";
    static final String PREFS = "reset_diagnostics";
    static final String PENDING_WIPE = "pending_sync_wipe";
    static final String LAST_LOG = "last_log";

    public ResetSyncAdapter(Context context, boolean autoInitialize) {
        super(context, autoInitialize);
    }

    @Override
    public void onPerformSync(Account account, Bundle extras, String authority,
            ContentProviderClient provider, SyncResult syncResult) {
        Context context = getContext();
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean pending = prefs.getBoolean(PENDING_WIPE, false);
        boolean held = prefs.getBoolean("account_security_hold", false);
        record(context, "SyncManager invoked adapter; account=" + account.name
                + "; authority=" + authority + "; pendingWipe=" + pending
                + "; accountSecurityHold=" + held);
        if (!pending) {
            if (held) record(context, "Sync skipped: Exchange-style account security hold is active.");
            return;
        }

        // Mirror Exchange's account hold: once a remote-wipe equivalent is pending,
        // do not allow unrelated sync work to proceed before the policy action.
        if (!prefs.edit().putBoolean("account_security_hold", true).commit()) {
            record(context, "Could not persist account security hold; aborting wipe dispatch.");
            syncResult.stats.numIoExceptions++;
            return;
        }
        record(context, "Account security hold set; parallel syncs are disabled in adapter metadata.");

        int flags = prefs.getInt("pending_wipe_flags", 0);
        String source = prefs.getString("pending_wipe_source", "SyncAdapter wipe");
        try {
            invokePolicyService(context, flags, source);
            record(context, "Policy service Binder transaction completed for sync request.");
        } catch (Exception e) {
            record(context, "Sync adapter could not deliver wipe to policy service: "
                    + e.getClass().getName() + ": " + e.getMessage());
            syncResult.stats.numIoExceptions++;
        }
    }

    private void invokePolicyService(Context context, int flags, String source) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<Exception> failure = new AtomicReference<>();
        final boolean[] delivered = new boolean[] { false };
        Intent intent = new Intent(context, ResetPolicyService.class);
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(android.content.ComponentName name, IBinder binder) {
                try {
                    IResetPolicyService service = IResetPolicyService.Stub.asInterface(binder);
                    service.requestWipe(flags, "Android SyncAdapter: " + source);
                    delivered[0] = true;
                } catch (RemoteException | RuntimeException e) {
                    failure.set(e);
                } finally {
                    latch.countDown();
                }
            }
            @Override public void onServiceDisconnected(android.content.ComponentName name) {
                failure.compareAndSet(null, new IllegalStateException("Policy process disconnected."));
                latch.countDown();
            }
        };

        boolean bound = context.bindService(intent, connection, Context.BIND_AUTO_CREATE);
        if (!bound) throw new IllegalStateException("Could not bind policy service.");
        try {
            if (!latch.await(20, TimeUnit.SECONDS))
                throw new IllegalStateException("Timed out waiting for policy service.");
            if (failure.get() != null) throw failure.get();
            if (!delivered[0]) throw new IllegalStateException("Policy service did not receive the request.");
        } finally {
            try { context.unbindService(connection); } catch (IllegalArgumentException ignored) { }
        }
    }

    private static void record(Context context, String message) {
        ResetDiagnostics.record(context, message);
    }
}
