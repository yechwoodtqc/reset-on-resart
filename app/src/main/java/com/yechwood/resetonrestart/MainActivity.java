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
    private static final String WIPE_ON_NEXT_BOOT = "wipe_on_next_boot";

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
        if (requestCode == REQUEST_ADMIN) {
            buildUi();
        }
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
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(10);
        parent.addView(button, params);
        focusOrder.add(button);
    }

    private void buildUi() {
        boolean active = isAdmin();
        boolean wipeArmed = isWipeArmed();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(22));
        root.setFocusable(false);
        root.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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
                + (wipeArmed ? "\nRESET ARMED: WILL WIPE ON NEXT RESTART" : "\nRESET NOT ARMED"));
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

        Button arm = makeButton(wipeArmed ? "CANCEL NEXT-RESTART RESET" : "ARM RESET ON NEXT RESTART");
        arm.setOnClickListener(v -> {
            if (isWipeArmed()) confirmCancelScheduledWipe();
            else confirmArmScheduledWipe();
        });
        addButton(root, arm, focusOrder);

        Button reset = makeButton("RESET DEVICE NOW");
        reset.setOnClickListener(v -> confirmImmediateReset());
        addButton(root, reset, focusOrder);

        Button externalReset = makeButton("RESET + ERASE ADOPTED STORAGE");
        externalReset.setOnClickListener(v -> confirmWipeWithExternalStorage());
        addButton(root, externalReset, focusOrder);

        TextView note = new TextView(this);
        note.setText("When armed, the app visibly records a one-time reset request and performs it after the next normal reboot. You can cancel it here before restarting. The reset erases internal user data. The two buttons below request an immediate reset; the second also asks Android to erase adopted external storage. Android does not provide this app with a reliable success callback.");
        note.setTextSize(14);
        note.setTextColor(Color.DKGRAY);
        note.setPadding(dp(2), dp(4), dp(2), dp(14));
        note.setFocusable(false);
        root.addView(note, new LinearLayout.LayoutParams(-1, -2));

        Button diagnostics = makeButton("VIEW RESET DIAGNOSTICS");
        diagnostics.setOnClickListener(v -> showDiagnostics());
        addButton(root, diagnostics, focusOrder);

        // Explicit sequential D-pad order; ScrollView automatically brings focused items into view.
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
        if (!focusOrder.isEmpty()) {
            Button first = focusOrder.get(0);
            first.requestFocus();
        }
    }


    private boolean isWipeArmed() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(WIPE_ON_NEXT_BOOT, false);
    }

    private void confirmArmScheduledWipe() {
        if (!isAdmin()) {
            requestAdmin();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Arm reset for next restart?")
                .setMessage("This arms a one-time factory reset. The phone will erase its internal user data after its next normal restart. The app will show that the reset is armed, and you can cancel it here before restarting. This cannot be undone once Android begins the wipe.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("ARM RESET", (d, w) -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putBoolean(WIPE_ON_NEXT_BOOT, true).commit();
                    saveDiagnostic("User explicitly armed a one-time factory reset for the next reboot.");
                    buildUi();
                    Toast.makeText(this, "Reset armed for the next restart. Open the app to cancel.", Toast.LENGTH_LONG).show();
                })
                .show();
    }

    private void confirmCancelScheduledWipe() {
        new AlertDialog.Builder(this)
                .setTitle("Cancel scheduled reset?")
                .setMessage("The one-time reset request will be removed. The next restart will not trigger a wipe from this app.")
                .setNegativeButton("KEEP ARMED", null)
                .setPositiveButton("CANCEL RESET", (d, w) -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putBoolean(WIPE_ON_NEXT_BOOT, false).commit();
                    saveDiagnostic("User canceled the one-time reset scheduled for next reboot.");
                    buildUi();
                    Toast.makeText(this, "Next-restart reset canceled.", Toast.LENGTH_LONG).show();
                })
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
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Revoke device admin?")
                .setMessage("This removes Reset on Restart's Device Administrator access. Reset requests from this app will no longer be available until admin is enabled again.")
                .setNegativeButton("KEEP ADMIN", null)
                .setPositiveButton("REVOKE ADMIN", (d, which) -> {
                    dpm.removeActiveAdmin(admin);
                    saveDiagnostic("User revoked this app's Device Administrator access.");
                    buildUi();
                    Toast.makeText(this, "Device Administrator revoked.", Toast.LENGTH_LONG).show();
                })
                .create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus());
        dialog.show();
    }

    private void confirmImmediateReset() {
        if (!isAdmin()) {
            requestAdmin();
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Factory reset?")
                .setMessage("This permanently erases the phone's internal user data. This cannot be undone.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("RESET NOW", (d, w) -> requestWipe(0))
                .create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus());
        dialog.show();
    }

    private void confirmWipeWithExternalStorage() {
        if (!isAdmin()) {
            requestAdmin();
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Erase device and adopted storage?")
                .setMessage("This immediately requests a factory reset and also asks Android to erase adopted external storage, such as an adopted SD card. This cannot be undone.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("RESET + ERASE STORAGE", (d, w) ->
                        requestWipe(DevicePolicyManager.WIPE_EXTERNAL_STORAGE))
                .create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus());
        dialog.show();
    }

    private void saveDiagnostic(String message) {
        String entry = DateFormat.getDateTimeInstance().format(new Date()) + "\n" + message;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(LAST_LOG, entry).apply();
        Log.i(TAG, message);
    }

    private void showDiagnostics() {
        String last = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(LAST_LOG, "No event recorded yet.");
        String report = "RESET REQUEST DIAGNOSTICS\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Android API: " + Build.VERSION.SDK_INT + "\n"
                + "Package: " + getPackageName() + "\n"
                + "Device admin active: " + isAdmin() + "\n\n"
                + "Last recorded event:\n" + last + "\n\n"
                + "Important: Android 6's public wipeData() implementation catches some system-service RemoteExceptions internally. Therefore, 'returned normally' is not proof the system accepted the request. This app cannot read privileged system logs.";
        TextView text = new TextView(this);
        text.setText(report);
        text.setTextSize(15);
        text.setPadding(dp(18), dp(16), dp(18), dp(16));
        text.setTextIsSelectable(true);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Reset diagnostics")
                .setView(text)
                .setPositiveButton("CLOSE", null)
                .setNeutralButton("COPY", (d, which) -> {
                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Reset diagnostics", report));
                        Toast.makeText(this, "Diagnostics copied.", Toast.LENGTH_SHORT).show();
                    }
                })
                .create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus());
        dialog.show();
    }

    private void requestWipe(int flags) {
        if (!isAdmin()) {
            Toast.makeText(this, "Device Administrator is not active.", Toast.LENGTH_LONG).show();
            return;
        }
        saveDiagnostic("Calling DevicePolicyManager.wipeData(flags=" + flags
                + "); admin active=" + isAdmin() + ".");
        try {
            dpm.wipeData(flags);
            saveDiagnostic("wipeData() returned to this app. This is NOT confirmation that Android accepted or completed the reset.");
            Toast.makeText(this, "Wipe API returned. This does not confirm a reset was accepted.", Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            String error = "wipeData() threw " + e.getClass().getName() + ": " + e.getMessage();
            saveDiagnostic(error);
            Log.e(TAG, error, e);
            Toast.makeText(this, "Reset call error: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }
}
