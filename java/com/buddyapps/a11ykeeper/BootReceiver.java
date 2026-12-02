package com.buddyapps.a11ykeeper;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Starts the watch again after a reboot, if the user had it on. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        if (!Keeper.prefs(context).getBoolean(Keeper.P_RUNNING, false)) {
            return;
        }
        Intent svc = new Intent(context, KeeperService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(svc);
            } else {
                context.startService(svc);
            }
        } catch (Throwable t) {
            Keeper.log(context, "после перезагрузки не запустился: " + t.getMessage());
        }
    }
}
