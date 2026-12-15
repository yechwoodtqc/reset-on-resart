package com.yechwood.resetonrestart;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

public class ResetAuthenticatorService extends Service {
    private ResetAuthenticator authenticator;

    @Override public void onCreate() {
        super.onCreate();
        authenticator = new ResetAuthenticator(this);
    }

    @Override public IBinder onBind(Intent intent) {
        return authenticator.getIBinder();
    }
}
