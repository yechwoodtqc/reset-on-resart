package com.yechwood.resetonrestart;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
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
    private static final String ARMED_RESET = "armed_reset";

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
        boolean armed = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(ARMED_RESET, false);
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
                + (armed ? "\nNEXT-BOOT RESET: ARMED" : "\nNEXT-BOOT RESET: NOT ARMED")
                + (attempted ? "\nLAST EXCHANGE-STYLE WIPE: ATTEMPTED (SYSTEM RESULT UNVERIFIED)"
                : "\nNO EXCHANGE-STYLE WIPE ATTEMPT RECORDED"));
        status.setTextSize(16);
        status.setTextColor(armed ? Color.rgb(170, 75, 20) : (active ? Color.rgb(30, 110, 55) : Color.DKGRAY));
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

        Button arm = makeButton(armed ? "CANCEL NEXT-RESTART RESET" : "ARM RESET FOR NEXT RESTART");
        arm.setOnClickListener(v -> {
            if (armed) cancelArmedReset();
            else confirmArmNextRestart();
        });
        addButton(root, arm, focusOrder);

        Button exchangeWipe = makeButton("EXCHANGE WIPE NOW (INCLUDES EXTERNAL STORAGE)");
        exchangeWipe.setOnClickListener(v -> confirmExchangeStyleWipe());
        addButton(root, exchangeWipe, focusOrder);

        Button internalReset = makeButton("RESET INTERNAL STORAGE ONLY");
        internalReset.setOnClickListener(v -> confirmImmediateReset());
        addButton(root, internalReset, focusOrder);

        TextView note = new TextView(this);
        note.setText("ARM RESET FOR NEXT RESTART stores a one-time request. On the next completed Android boot, the app's boot receiver makes the Exchange-style DevicePolicyManager.wipeData(WIPE_EXTERNAL_STORAGE) call. The request is cleared before calling Android so a blocked call cannot cause an endless reset loop. The immediate Exchange button makes the same call now. Both can erase external storage, including a removable SD card where supported.");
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

    private void confirmArmNextRestart() {
        if (!isAdmin()) {
            requestAdmin();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Arm one-time reset?")
                .setMessage("The next time this phone completes a normal restart, this app will request a factory reset using the Exchange-compatible WIPE_EXTERNAL_STORAGE flag. This erases user data and may erase the SD card. You must restart the phone yourself. This cannot be undone.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("ARM RESET", (d, w) -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(ARMED_RESET, true).commit();
                    saveDiagnostic("One-time reset armed for the next completed boot.");
                    buildUi();
                    Toast.makeText(this, "Reset armed. Restart the phone when ready.", Toast.LENGTH_LONG).show();
                }).show();
    }

    private void cancelArmedReset() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(ARMED_RESET, false).commit();
        saveDiagnostic("Pending next-boot reset cancelled by user.");
        buildUi();
        Toast.makeText(this, "Pending reset cancelled.", Toast.LENGTH_SHORT).show();
    }

    private void confirmExchangeStyleWipe() {
        if (!isAdmin()) {
            requestAdmin();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Send Exchange-style wipe now?")
                .setMessage("This requests an immediate factory reset and also asks Android to erase external storage, including a removable SD card where supported. This permanently erases user data.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("WIPE DEVICE + EXTERNAL STORAGE", (d, w) ->
                        requestWipe(DevicePolicyManager.WIPE_EXTERNAL_STORAGE, "Immediate Exchange-style wipe"))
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
                .setMessage("This removes this app's Device Administrator access. Pending reset requests will also be cancelled.")
                .setNegativeButton("KEEP ADMIN", null)
                .setPositiveButton("REVOKE ADMIN", (d, which) -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(ARMED_RESET, false).commit();
                    dpm.removeActiveAdmin(admin);
                    saveDiagnostic("User revoked this app's Device Administrator access; pending reset cleared.");
                    buildUi();
                }).show();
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
                        requestWipe(0, "Immediate internal-only reset"))
                .show();
    }

    private void saveDiagnostic(String message) {
        String entry = DateFormat.getDateTimeInstance().format(new Date()) + "\n" + message;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(LAST_LOG, entry).apply();
        Log.i(TAG, message);
    }

    private void showDiagnostics() {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String last = prefs.getString(LAST_LOG, "No event recorded yet.");
        String report = "RESET REQUEST DIAGNOSTICS\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Android API: " + Build.VERSION.SDK_INT + "\n"
                + "Package: " + getPackageName() + "\n"
                + "Device admin active: " + isAdmin() + "\n"
                + "Wipe-data policy granted: " + (dpm != null && dpm.hasGrantedPolicy(admin,
                        android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA)) + "\n"
                + "Next-boot reset armed: " + prefs.getBoolean(ARMED_RESET, false) + "\n"
                + "External storage removable: " + Environment.isExternalStorageRemovable() + "\n"
                + "External storage emulated: " + Environment.isExternalStorageEmulated() + "\n"
                + "External storage state: " + Environment.getExternalStorageState() + "\n\n"
                + "Last recorded event:\n" + last + "\n\n"
                + "The boot receiver clears the one-time arm before invoking wipeData(1). A returned call is not proof that LG firmware or another device policy accepted the reset.";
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

    private void requestWipe(int flags, String source) {
        if (!isAdmin()) {
            Toast.makeText(this, "Device Administrator is not active.", Toast.LENGTH_LONG).show();
            return;
        }
        boolean external = (flags & DevicePolicyManager.WIPE_EXTERNAL_STORAGE) != 0;
        saveDiagnostic(source + ": calling DevicePolicyManager.wipeData(" + flags + "); adminActive="
                + isAdmin() + "; wipePolicyGranted=" + dpm.hasGrantedPolicy(admin,
                android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA)
                + "; externalRemovable=" + Environment.isExternalStorageRemovable()
                + "; externalEmulated=" + Environment.isExternalStorageEmulated()
                + "; externalState=" + Environment.getExternalStorageState()
                + "; externalWipe=" + external);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean("exchange_style_request_attempted", true).commit();
        try {
            dpm.wipeData(flags);
            saveDiagnostic(source + ": wipeData() returned; actual reset scheduling is not confirmed.");
            Toast.makeText(this, "Android wipe call returned.", Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            String error = source + ": wipeData threw " + e.getClass().getName() + ": " + e.getMessage();
            saveDiagnostic(error);
            Log.e(TAG, error, e);
            Toast.makeText(this, "Reset call error: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }
}
