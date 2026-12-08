package com.yechwood.resetonrestart;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Build;
import android.content.SharedPreferences;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int REQUEST_ADMIN = 100;
    private static final String TAG = "ResetOnRestart";
    private DevicePolicyManager dpm;
    private ComponentName admin;
    private static final String PREFS = "reset_diagnostics";
    private static final String LAST_LOG = "last_log";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dpm = (DevicePolicyManager)getSystemService(DEVICE_POLICY_SERVICE);
        admin = new ComponentName(this, ResetDeviceAdminReceiver.class);
        buildUi();
    }

    @Override protected void onResume() {
        super.onResume();
        if (dpm != null && admin != null) buildUi();
    }

    private void makeDpadFocusable(Button button) {
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        button.setVisibility(View.VISIBLE);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 36, 32, 36);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setFocusable(false);
        root.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);

        TextView title = new TextView(this);
        title.setText("Reset on Restart");
        title.setTextSize(28);
        title.setTextColor(Color.BLACK);
        title.setGravity(Gravity.CENTER);
        title.setFocusable(false);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView status = new TextView(this);
        status.setText(isAdmin() ? "Device admin: ACTIVE" : "Device admin: NOT ACTIVE");
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 24, 0, 24);
        status.setFocusable(false);
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        Button adminButton = new Button(this);
        adminButton.setText(isAdmin() ? "Device Admin Enabled" : "Enable Device Admin");
        adminButton.setEnabled(!isAdmin());
        makeDpadFocusable(adminButton);
        adminButton.setOnClickListener(v -> requestAdmin());
        root.addView(adminButton, new LinearLayout.LayoutParams(-1, -2));

        Button reset = new Button(this);
        reset.setText("RESET DEVICE NOW");
        reset.setTextSize(18);
        makeDpadFocusable(reset);
        reset.setOnClickListener(v -> confirmImmediateReset());
        root.addView(reset, new LinearLayout.LayoutParams(-1, -2));

        Button restartReset = new Button(this);
        restartReset.setText("RESTART, THEN RESET");
        restartReset.setTextSize(18);
        makeDpadFocusable(restartReset);
        restartReset.setOnClickListener(v -> confirmRestartReset());
        root.addView(restartReset, new LinearLayout.LayoutParams(-1, -2));

        TextView note = new TextView(this);
        note.setText("\nExchange-style option: sends Android's DevicePolicyManager wipe request immediately. Android performs the erase during the reboot it initiates; this app does not wait for BOOT_COMPLETED. The Exchange-style option also requests erasure of shared/external storage.");
        note.setTextSize(15);
        note.setPadding(0, 24, 0, 0);
        note.setFocusable(false);
        root.addView(note, new LinearLayout.LayoutParams(-1, -2));

        Button diagnostics = new Button(this);
        diagnostics.setText("VIEW RESET DIAGNOSTICS");
        makeDpadFocusable(diagnostics);
        diagnostics.setOnClickListener(v -> showDiagnostics());
        root.addView(diagnostics, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
    }

    private boolean isAdmin() { return dpm != null && dpm.isAdminActive(admin); }

    private void requestAdmin() {
        Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
        i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
        i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Reset on Restart needs Device Administrator permission so you can explicitly request a factory reset.");
        startActivityForResult(i, REQUEST_ADMIN);
    }

    private void confirmImmediateReset() {
        if (!isAdmin()) { requestAdmin(); return; }
        new AlertDialog.Builder(this)
            .setTitle("Factory reset?")
            .setMessage("This will permanently erase the phone's internal user data. This cannot be undone.")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("RESET NOW", (d,w) -> requestWipe(0))
            .show();
    }

    private void confirmRestartReset() {
        if (!isAdmin()) { requestAdmin(); return; }
        new AlertDialog.Builder(this)
            .setTitle("Exchange-style reset?")
            .setMessage("This uses the same Android DevicePolicyManager wipe call used by Android Exchange remote wipe. Android is asked to erase the phone during the reboot it initiates. Shared/external storage is included. This permanently erases data and cannot be undone.")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("WIPE ON RESTART", (d,w) ->
                    requestWipe(DevicePolicyManager.WIPE_EXTERNAL_STORAGE))
            .show();
    }

    private void saveDiagnostic(String message) {
        String entry = java.text.DateFormat.getDateTimeInstance().format(new java.util.Date())
                + "\\n" + message;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(LAST_LOG, entry).apply();
        Log.i(TAG, message);
    }

    private void showDiagnostics() {
        String last = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(LAST_LOG, "No reset request has been recorded yet.");
        String report = "RESET REQUEST DIAGNOSTICS\\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\\n"
                + "Android API: " + Build.VERSION.SDK_INT + "\\n"
                + "Package: " + getPackageName() + "\\n"
                + "Device admin active: " + isAdmin() + "\\n\\n"
                + "Last recorded event:\\n" + last + "\\n\\n"
                + "This report contains this app's own observations only. Android 6 does not let an ordinary app read the full system log without privileged READ_LOGS access.";
        TextView text = new TextView(this);
        text.setText(report);
        text.setTextSize(16);
        text.setPadding(24, 20, 24, 20);
        text.setTextIsSelectable(true);
        new AlertDialog.Builder(this)
                .setTitle("Reset diagnostics")
                .setView(text)
                .setPositiveButton("CLOSE", null)
                .setNeutralButton("COPY", (dialog, which) -> {
                    android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Reset diagnostics", report));
                        Toast.makeText(this, "Diagnostics copied.", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void requestWipe(int flags) {
        if (!isAdmin()) {
            Toast.makeText(this, "Device Administrator is not active.", Toast.LENGTH_LONG).show();
            return;
        }
        String start = "Calling DevicePolicyManager.wipeData(flags=" + flags + "). "
                + "Admin active=" + isAdmin() + ".";
        saveDiagnostic(start);
        try {
            dpm.wipeData(flags);
            saveDiagnostic("wipeData() returned normally. This app received no exception; "
                    + "Android does not provide this app a completion callback confirming that "
                    + "the device actually rebooted or erased.");
            Toast.makeText(this, "Reset request call returned. See VIEW RESET DIAGNOSTICS.",
                    Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            String error = "wipeData() threw " + e.getClass().getName() + ": " + e.getMessage();
            saveDiagnostic(error);
            Log.e(TAG, error, e);
            Toast.makeText(this, "Reset request failed: " + e.getClass().getSimpleName()
                    + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
