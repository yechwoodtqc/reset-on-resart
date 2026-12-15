package com.yechwood.resetonrestart;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.text.DateFormat;
import java.util.Date;

final class ResetDiagnostics {
    private static final String TAG = "ResetDiagnostics";
    private static final String PREFS = "reset_diagnostics";

    private ResetDiagnostics() {}

    static synchronized void record(Context context, String message) {
        String entry = DateFormat.getDateTimeInstance().format(new Date()) + " | " + message;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String history = prefs.getString("event_log", "");
        String updated = history.length() == 0 ? entry : history + "\n" + entry;
        if (updated.length() > 12000) updated = updated.substring(updated.length() - 12000);
        prefs.edit().putString("event_log", updated).putString("last_log", entry).commit();
        Log.i(TAG, message);
    }
}
