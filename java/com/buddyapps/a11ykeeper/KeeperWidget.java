package com.buddyapps.a11ykeeper;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/**
 * Виджет на рабочий стол (1×1): показывает состояние слежения и переключает его
 * одним нажатием. Нажатие приходит в onReceive как ACTION_TOGGLE; система на это
 * время ставит приложение в разрешённый список, поэтому запуск foreground-службы
 * разрешён и с Android 12+.
 */
public class KeeperWidget extends AppWidgetProvider {
    static final String ACTION_TOGGLE = "com.buddyapps.a11ykeeper.WIDGET_TOGGLE";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) {
            updateOne(context, manager, id);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent != null && ACTION_TOGGLE.equals(intent.getAction())) {
            KeeperControls.toggle(context);
        }
        if (intent == null || ACTION_TOGGLE.equals(intent.getAction())) {
            // После переключения (или по любой другой причине) обновляем все виджеты.
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, KeeperWidget.class));
            onUpdate(context, mgr, ids);
        }
    }

    private void updateOne(Context context, AppWidgetManager manager, int id) {
        boolean on = KeeperControls.watchOn(context);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.keeper_widget);
        views.setTextViewText(R.id.widget_label, on ? "Вкл" : "Выкл");
        views.setInt(R.id.widget_root, "setBackgroundResource",
                on ? R.drawable.widget_on : R.drawable.widget_off);
        Intent toggle = new Intent(context, KeeperWidget.class);
        toggle.setAction(ACTION_TOGGLE);
        PendingIntent pi = PendingIntent.getBroadcast(context, 0, toggle,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pi);
        try {
            manager.updateAppWidget(id, views);
        } catch (Throwable ignored) {
            // Лаунчер мог выгрузить виджет: не падаем.
        }
    }
}
