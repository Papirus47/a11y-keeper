package com.buddyapps.a11ykeeper;

import android.content.Context;
import android.content.Intent;

/**
 * Общая логика плитки в шторке и виджета на рабочем столе: включить или
 * выключить слежение одним нажатием, не открывая приложение.
 */
final class KeeperControls {
    private KeeperControls() {
    }

    /** Включено ли слежение прямо сейчас. */
    static boolean watchOn(Context c) {
        return Keeper.prefs(c).getBoolean(Keeper.P_RUNNING, false);
    }

    /**
     * Переключает слежение. Возвращает true, если после вызова слежение включено,
     * false — если выключено или включить нельзя (набор служб пуст).
     */
    static boolean toggle(Context c) {
        if (watchOn(c)) {
            c.stopService(new Intent(c, KeeperService.class));
            Keeper.prefs(c).edit().putBoolean(Keeper.P_RUNNING, false).apply();
            Keeper.log(c, "слежение остановлено (плитка/виджет)");
            return false;
        }
        String base = Keeper.prefs(c).getString(Keeper.P_BASE, "");
        if (base == null || base.isEmpty()) {
            Keeper.log(c, "нельзя включить: сначала запомни набор служб в приложении");
            return false;
        }
        Keeper.startWatch(c);
        Keeper.log(c, "слежение включено (плитка/виджет)");
        return true;
    }
}
