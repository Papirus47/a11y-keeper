package com.buddyapps.a11ykeeper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the watch again after a reboot or after this app was updated, if the user had it on. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        if (!Keeper.prefs(context).getBoolean(Keeper.P_RUNNING, false)) {
            return;
        }
        if (!Keeper.startWatch(context)) {
            Keeper.log(context, "после " + (Intent.ACTION_BOOT_COMPLETED.equals(action)
                    ? "перезагрузки" : "обновления") + " не запустился");
        }
    }
}
