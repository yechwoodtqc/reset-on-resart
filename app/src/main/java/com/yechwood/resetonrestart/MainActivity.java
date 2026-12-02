package com.yechwood.resetonrestart;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int REQUEST_ADMIN = 100;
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

    private SharedPreferences resetPreferences() {
        // API 23 uses normal credential-protected preferences.
        // Device-protected storage only exists from API 24 onward.
        Context storageContext = this;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            storageContext = getApplicationContext().createDeviceProtectedStorageContext();
        }
        return storageContext.getSharedPreferences(BootReceiver.PREFS, MODE_PRIVATE);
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
        note.setText("\\nImportant: Factory reset permanently erases user data.\\n\\nOn Android 6, the app requests the reset immediately when Android sends BOOT_COMPLETED. Device Administrator does not permit an earlier startup callback. You must restart the phone yourself.");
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
            .setMessage("This will permanently erase the phone's user data. This cannot be undone.")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("RESET NOW", (d,w) -> dpm.wipeData(0))
            .show();
    }

    private void confirmRestartReset() {
        if (!isAdmin()) { requestAdmin(); return; }
        new AlertDialog.Builder(this)
            .setTitle("Restart, then reset?")
            .setMessage("ARM RESET saves a one-time request. After you restart the phone, Android 6 sends BOOT_COMPLETED and this app immediately asks Android to factory-reset the device. You must restart the phone yourself. All user data will be erased.")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("ARM RESET", (d,w) -> {
                boolean saved = resetPreferences().edit()
                        .putBoolean(BootReceiver.PENDING, true).commit();
                new AlertDialog.Builder(this)
                    .setTitle(saved ? "Reset armed" : "Could not arm reset")
                    .setMessage(saved
                        ? "The reset is armed. Restart the phone using its normal power controls."
                        : "The reset request could not be saved. Please try again.")
                    .setPositiveButton("OK", null)
                    .show();
            }).show();
    }
}
