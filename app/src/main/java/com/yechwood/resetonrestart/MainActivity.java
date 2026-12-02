package com.yechwood.resetonrestart;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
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

    private void requestWipe(int flags) {
        if (!isAdmin()) {
            Toast.makeText(this, "Device Administrator is not active.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            // Exchange's Android SecurityPolicy.remoteWipe() uses this same API and flag.
            // Android's device-policy service schedules the erase for the reboot it initiates.
            dpm.wipeData(flags);
            Log.i(TAG, "DevicePolicyManager.wipeData requested; flags=" + flags);
        } catch (RuntimeException e) {
            Log.e(TAG, "Android rejected the factory-reset request.", e);
            Toast.makeText(this, "Android rejected the reset request: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }
}
