package com.yechwood.resetonrestart;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ResetRetryReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Intent service = new Intent(context, ResetPolicyService.class);
        service.setAction(ResetPolicyService.ACTION_RETRY);
        context.startService(service);
    }
}
