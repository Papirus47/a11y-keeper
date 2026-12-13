package com.buddyapps.a11ykeeper;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * Плитка в шторке уведомлений: одно нажатие включает или выключает слежение.
 * Не требует открытия приложения и работает на Android 8.0+.
 */
public class KeeperTileService extends TileService {
    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        KeeperControls.toggle(this);
        update();
    }

    private void update() {
        try {
            Tile tile = getQsTile();
            if (tile == null) {
                return;
            }
            boolean on = KeeperControls.watchOn(this);
            tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            tile.setLabel("Хранитель служб");
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                tile.setStateDescription(on ? "Слежение включено" : "Слежение выключено");
            }
            tile.updateTile();
        } catch (Throwable ignored) {
            // Шторка может закрыться раньше: не падаем.
        }
    }
}
