package com.yechwood.resetonrestart;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

public class ResetSyncAdapterService extends Service {
    private static ResetSyncAdapter adapter;

    @Override public void onCreate() {
        super.onCreate();
        synchronized (ResetSyncAdapterService.class) {
            if (adapter == null) adapter = new ResetSyncAdapter(getApplicationContext(), true);
        }
    }

    @Override public IBinder onBind(Intent intent) {
        return adapter.getSyncAdapterBinder();
    }
}
