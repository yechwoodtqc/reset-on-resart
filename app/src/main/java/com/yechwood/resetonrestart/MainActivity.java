package com.lge.resetonrestart;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.accounts.Account;
import android.accounts.AccountManager;
import android.content.ContentResolver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Environment;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQUEST_ADMIN = 100;
    private static final String TAG = "ResetOnRestart";
    private static final String PREFS = "reset_diagnostics";
    private static final String LAST_LOG = "last_log";
    private static final String ACCOUNT_TYPE = "com.lge.resetonrestart.account";
    private static final String ACCOUNT_NAME = "Reset on Restart";
    private static final String AUTHORITY = "com.lge.resetonrestart.sync";

    private DevicePolicyManager dpm;
    private ComponentName admin;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        admin = new ComponentName(this, ResetDeviceAdminReceiver.class);
        buildUi();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ADMIN) buildUi();
    }

    private boolean isAdmin() {
        return dpm != null && dpm.isAdminActive(admin);
    }

    private Button makeButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(17);
        button.setTextColor(Color.BLACK);
        button.setAllCaps(false);
        button.setMinHeight(dp(56));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        button.setBackgroundResource(R.drawable.dpad_button);
        return button;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void addButton(LinearLayout parent, Button button, List<Button> focusOrder) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(10);
        parent.addView(button, params);
        focusOrder.add(button);
    }

    private void buildUi() {
        boolean active = isAdmin();
        boolean attempted = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getBoolean("exchange_style_request_attempted", false);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(22));
        root.setFocusable(false);
        root.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        TextView title = new TextView(this);
        title.setText("Reset on Restart");
        title.setTextSize(25);
        title.setTextColor(Color.BLACK);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(10));
        title.setFocusable(false);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView status = new TextView(this);
        status.setText((active ? "DEVICE ADMIN: ACTIVE" : "DEVICE ADMIN: NOT ACTIVE")
                + (attempted ? "\nLAST EXCHANGE-STYLE WIPE: ATTEMPTED (SYSTEM RESULT UNVERIFIED)"
                : "\nNO EXCHANGE-STYLE WIPE ATTEMPT RECORDED"));
        status.setTextSize(16);
        status.setTextColor(active ? Color.rgb(30, 110, 55) : Color.DKGRAY);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(4), 0, dp(14));
        status.setFocusable(false);
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        List<Button> focusOrder = new ArrayList<>();
        if (!active) {
            Button enable = makeButton("ENABLE DEVICE ADMIN");
            enable.setOnClickListener(v -> requestAdmin());
            addButton(root, enable, focusOrder);
        } else {
            Button revoke = makeButton("REVOKE DEVICE ADMIN");
            revoke.setOnClickListener(v -> confirmRevokeAdmin());
            addButton(root, revoke, focusOrder);
        }

        Button setupAccount = makeButton("CREATE DEVICE SYNC ACCOUNT");
        setupAccount.setOnClickListener(v -> setupSyncAccount());
        addButton(root, setupAccount, focusOrder);

        Button syncTest = makeButton("TEST SYNC ADAPTER (NO WIPE)");
        syncTest.setOnClickListener(v -> requestSyncTest());
        addButton(root, syncTest, focusOrder);

        Button exchangeWipe = makeButton("REQUEST INTERNAL FACTORY RESET (DIRECT)");
        exchangeWipe.setOnClickListener(v -> confirmExchangeStyleWipe());
        addButton(root, exchangeWipe, focusOrder);

        Button cancelPending = makeButton("CANCEL PENDING WIPE REQUEST");
        cancelPending.setOnClickListener(v -> cancelPendingWipe());
        addButton(root, cancelPending, focusOrder);

        TextView note = new TextView(this);
        note.setText("The reset request is sent directly to the app policy service; it does not wait for Android SyncManager or require the local sync account. The sync adapter remains available only for a separate non-destructive test. After confirmation, the policy service repeats direct wipeData() calls continuously for up to 5 seconds, with no intentional delay between calls. It does not set WIPE_EXTERNAL_STORAGE.");
        note.setTextSize(14);
        note.setTextColor(Color.DKGRAY);
        note.setPadding(dp(2), dp(4), dp(2), dp(14));
        note.setFocusable(false);
        root.addView(note, new LinearLayout.LayoutParams(-1, -2));

        Button diagnostics = makeButton("VIEW RESET DIAGNOSTICS");
        diagnostics.setOnClickListener(v -> showDiagnostics());
        addButton(root, diagnostics, focusOrder);

        for (Button button : focusOrder) {
            if (button.getId() == View.NO_ID) button.setId(View.generateViewId());
        }
        for (int i = 0; i < focusOrder.size(); i++) {
            Button current = focusOrder.get(i);
            if (i > 0) current.setNextFocusUpId(focusOrder.get(i - 1).getId());
            if (i + 1 < focusOrder.size()) current.setNextFocusDownId(focusOrder.get(i + 1).getId());
            else current.setNextFocusDownId(current.getId());
        }

        setContentView(scroll);
        if (!focusOrder.isEmpty()) focusOrder.get(0).requestFocus();
    }

    private void setupSyncAccount() {
        try {
            Account account = new Account(ACCOUNT_NAME, ACCOUNT_TYPE);
            boolean added = AccountManager.get(this).addAccountExplicitly(account, null, null);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean("sync_account_setup_attempted", true)
                    .putBoolean("sync_account_added", added).commit();
            saveDiagnostic("AccountManager.addAccountExplicitly result=" + added
                    + " (false means already exists or creation failed); accountType=" + ACCOUNT_TYPE);
            Toast.makeText(this, added ? "Device sync account created." :
                    "Account already exists or could not be added. Run the sync test to verify it.",
                    Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            saveDiagnostic("Account creation failed: " + e.getClass().getName() + ": " + e.getMessage());
            Toast.makeText(this, "Account creation failed: " + e.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private Account syncAccount() { return new Account(ACCOUNT_NAME, ACCOUNT_TYPE); }

    private void requestSyncTest() {
        try {
            Bundle extras = new Bundle();
            extras.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
            extras.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true);
            ContentResolver.requestSync(syncAccount(), AUTHORITY, extras);
            saveDiagnostic("Non-destructive SyncManager test requested.");
            Toast.makeText(this, "Sync test queued. Check diagnostics shortly.", Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            saveDiagnostic("Sync test request failed: " + e.getClass().getName() + ": " + e.getMessage());
            Toast.makeText(this, "Sync test failed: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    private void confirmExchangeStyleWipe() {
        if (!isAdmin()) {
            requestAdmin();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Send direct factory-reset request?")
                .setMessage("This sends the reset request directly to Android DevicePolicyManager, without SyncManager. If the call returns, the service immediately calls wipeData() again for up to 5 seconds, with no intentional delay between calls. This does not request erasure of removable external storage. All internal phone data will be permanently erased.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("REQUEST INTERNAL FACTORY RESET", (d, w) ->
                        scheduleWipe(0, "Direct DevicePolicyManager wipe (internal only)"))
                .show();
    }

    private void requestAdmin() {
        Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
        intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Device Administrator is required to request a device reset.");
        startActivityForResult(intent, REQUEST_ADMIN);
    }

    private void confirmRevokeAdmin() {
        if (!isAdmin()) {
            buildUi();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Revoke device admin?")
                .setMessage("This removes this app's Device Administrator access.")
                .setNegativeButton("KEEP ADMIN", null)
                .setPositiveButton("REVOKE ADMIN", (d, which) -> {
                    dpm.removeActiveAdmin(admin);
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putBoolean(ResetSyncAdapter.PENDING_WIPE, false).commit();
                    saveDiagnostic("User revoked Device Administrator access; pending sync wipe cleared.");
                    buildUi();
                }).show();
    }

    private void cancelPendingWipe() {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean pending = prefs.getBoolean(ResetSyncAdapter.PENDING_WIPE, false);
        boolean started = prefs.getBoolean("wipe_invocation_started", false);
        if (!pending && started) {
            Toast.makeText(this, "The request was already handed to Android. It cannot be cancelled here.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        boolean cleared = prefs.edit()
                .putBoolean(ResetSyncAdapter.PENDING_WIPE, false)
                .putBoolean("account_security_hold", false)
                .commit();
        saveDiagnostic(cleared ? "User cancelled pending SyncManager wipe and released account hold." :
                "Failed to persist cancellation of pending SyncManager wipe.");
        Toast.makeText(this, cleared ? "Pending wipe cancelled." : "Could not cancel pending wipe.",
                Toast.LENGTH_LONG).show();
    }

    private void confirmImmediateReset() {
        if (!isAdmin()) {
            requestAdmin();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Factory reset?")
                .setMessage("This permanently erases the phone's internal user data. This cannot be undone.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("RESET NOW", (d, w) ->
                        scheduleWipe(0, "Internal-only sync wipe"))
                .show();
    }

    private void saveDiagnostic(String message) {
        ResetDiagnostics.record(this, message);
    }

    private void showDiagnostics() {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String last = prefs.getString(LAST_LOG, "No event recorded yet.");
        String history = prefs.getString("event_log", "No events recorded yet.");
        String report = "RESET REQUEST DIAGNOSTICS\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Android API: " + Build.VERSION.SDK_INT + "\n"
                + "Package: " + getPackageName() + "\n"
                + "Device admin active: " + isAdmin() + "\n"
                + "Wipe-data policy granted: " + (dpm != null && dpm.hasGrantedPolicy(admin,
                        android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA)) + "\n"
                + "External storage removable: " + Environment.isExternalStorageRemovable() + "\n"
                + "External storage emulated: " + Environment.isExternalStorageEmulated() + "\n"
                + "External storage state: " + Environment.getExternalStorageState() + "\n"
                + "Sync account setup attempted: " + prefs.getBoolean("sync_account_setup_attempted", false) + "\n"
                + "AccountManager added account: " + prefs.getBoolean("sync_account_added", false) + "\n"
                + "One-shot wipe pending: " + prefs.getBoolean(ResetSyncAdapter.PENDING_WIPE, false) + "\n"
                + "Account security hold: " + prefs.getBoolean("account_security_hold", false) + "\n"
                + "Reset attempts used: " + prefs.getInt("reset_retry_attempts", 0) + "/5\n"
                + "Disarmed after boot: " + prefs.getBoolean("reset_disarmed_after_boot", false) + "\n\n"
                + "Last event:\n" + last + "\n\nEVENT HISTORY:\n" + history + "\n\n"
                + "A returned wipeData() call is not proof that LG firmware accepted or queued the reset.";
        TextView text = new TextView(this);
        text.setText(report);
        text.setTextSize(15);
        text.setPadding(dp(18), dp(16), dp(18), dp(16));
        text.setTextIsSelectable(true);
        new AlertDialog.Builder(this).setTitle("Reset diagnostics").setView(text)
                .setPositiveButton("CLOSE", null)
                .setNeutralButton("COPY", (d, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Reset diagnostics", report));
                        Toast.makeText(this, "Diagnostics copied.", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void scheduleWipe(int flags, String source) {
        if (!isAdmin()) {
            Toast.makeText(this, "Device Administrator is not active.", Toast.LENGTH_LONG).show();
            return;
        }
        boolean policy = dpm.hasGrantedPolicy(admin, android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA);
        if (!policy) {
            Toast.makeText(this, "Wipe-data policy is not granted.", Toast.LENGTH_LONG).show();
            return;
        }
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean saved = prefs.edit()
                .putBoolean(ResetSyncAdapter.PENDING_WIPE, true)
                .putInt("pending_wipe_flags", flags)
                .putString("pending_wipe_source", source)
                .putLong("pending_wipe_created_at", System.currentTimeMillis())
                .putBoolean("exchange_style_request_attempted", true)
                .putBoolean("wipe_invocation_started", false)
                .putInt("reset_retry_attempts", 0)
                .putBoolean("reset_disarmed_after_boot", false)
                .putBoolean("account_security_hold", false)
                .commit();
        if (!saved) {
            saveDiagnostic("FAILED to persist one-shot wipe request; policy service not started.");
            Toast.makeText(this, "Could not save wipe request.", Toast.LENGTH_LONG).show();
            return;
        }
        saveDiagnostic(source + ": durable one-shot armed; flags=" + flags
                + "; externalRemovable=" + Environment.isExternalStorageRemovable()
                + "; externalEmulated=" + Environment.isExternalStorageEmulated()
                + "; externalState=" + Environment.getExternalStorageState()
                + "; dispatching directly to ResetPolicyService.");
        try {
            Intent dispatch = new Intent(this, ResetPolicyService.class);
            dispatch.setAction(ResetPolicyService.ACTION_DISPATCH);
            startService(dispatch);
            saveDiagnostic("Direct startService dispatch submitted to ResetPolicyService; SyncManager was bypassed.");
            Toast.makeText(this, "Direct reset request sent to policy service.", Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            saveDiagnostic("Direct policy-service dispatch failed: " + e.getClass().getName()
                    + ": " + e.getMessage() + ". Pending marker retained for diagnosis.");
            Toast.makeText(this, "Policy service dispatch failed: " + e.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }
}
