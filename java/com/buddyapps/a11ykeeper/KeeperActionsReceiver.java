package com.buddyapps.a11ykeeper;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Кнопки и тапы в уведомлениях:
 *  - тап по уведомлению слежения → тихий режим (не открывает приложение);
 *  - «Перезапустить» в уведомлении о вылетевшей службе;
 *  - «Разрешить» в уведомлении об ограниченном приложении (запрос системы);
 *  - «Настройки» — открыть приложение.
 */
public class KeeperActionsReceiver extends BroadcastReceiver {

    static final String ACTION_QUIET_TOGGLE = "com.buddyapps.a11ykeeper.QUIET_TOGGLE";
    static final String ACTION_RESTART = "com.buddyapps.a11ykeeper.RESTART";
    static final String ACTION_BATTERY = "com.buddyapps.a11ykeeper.BATTERY";
    static final String ACTION_OPEN_APP = "com.buddyapps.a11ykeeper.OPEN_APP";
    static final String EXTRA_PKG = "pkg";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        switch (intent.getAction()) {
            case ACTION_QUIET_TOGGLE: {
                boolean q = !Keeper.prefs(context).getBoolean(Keeper.P_QUIET, false);
                // commit(): выбор должен пережить перезапуск службы сразу после тапа.
                Keeper.prefs(context).edit().putBoolean(Keeper.P_QUIET, q).commit();
                Keeper.log(context, q ? "уведомление: тихий режим (тап)"
                        : "уведомление: обычный режим (тап)");
                Keeper.startWatch(context);
                break;
            }
            case ACTION_RESTART: {
                // То же, что кнопка «Перезапустить службу» в приложении.
                Set<String> base = Keeper.split(
                        Keeper.prefs(context).getString(Keeper.P_BASE, null));
                if (base.isEmpty() || !Keeper.hasPermission(context)) {
                    break;
                }
                LinkedHashSet<String> merged = new LinkedHashSet<>(
                        Keeper.split(Keeper.read(context)));
                LinkedHashSet<String> missing = new LinkedHashSet<>(base);
                missing.removeAll(merged);
                if (!missing.isEmpty()) {
                    merged.addAll(missing);
                    String error = Keeper.write(context, Keeper.join(merged));
                    Keeper.log(context, error == null
                            ? "перезапустил из уведомления: " + missing.size()
                            : "не смог перезапустить: " + error);
                    if (error == null) {
                        NotificationManager nm = (NotificationManager) context.getSystemService(
                                Context.NOTIFICATION_SERVICE);
                        nm.cancel(KeeperService.NOTE_EVENT_SERVICE);
                    }
                }
                break;
            }
            case ACTION_BATTERY: {
                String pkg = intent.getStringExtra(EXTRA_PKG);
                if (pkg == null || pkg.isEmpty()) {
                    break;
                }
                try {
                    context.startActivity(new Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + pkg))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Throwable t) {
                    try {
                        context.startActivity(new Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + pkg))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (Throwable ignored) {
                    }
                }
                break;
            }
            case ACTION_OPEN_APP:
            default: {
                try {
                    context.startActivity(new Intent(context, MainActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Throwable ignored) {
                }
                break;
            }
        }
    }
}
