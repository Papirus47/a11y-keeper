package com.buddyapps.a11ykeeper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.util.LinkedHashSet;
import java.util.Set;

/** Checks the accessibility setting over and over, and puts back whatever HyperOS removed. */
public class KeeperService extends Service {

    static final long PERIOD_MS = 6000L;
    private static final String CHANNEL = Keeper.CH_VISIBLE;
    private static final String CHANNEL_QUIET = Keeper.CH_QUIET;
    private static final int NOTE_ID = 42;

    /** Mode the current note was posted in, so a change swaps the note instead of stacking it. */
    private Boolean appliedQuiet;
    /** Last text put into the note, so a repeated check does not re-post it. */
    private String lastNote;

    private boolean quiet() {
        return Keeper.prefs(this).getBoolean(Keeper.P_QUIET, false);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                check();
            } catch (Throwable t) {
                Keeper.log(KeeperService.this, "ошибка: " + t.getMessage());
            }
            handler.postDelayed(this, periodMs());
        }
    };

    /** Checks often while the screen is on; backs off when it is off, to save battery.
     *  The user can change both values in the app («Проверка»); clamped by Keeper. */
    private long periodMs() {
        return screenOn() ? Keeper.rateOn(this) : Keeper.rateOff(this);
    }

    /** Whether the screen is on; false on any error, which keeps the slow, battery-friendly path. */
    private boolean screenOn() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && Keeper.ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!startInForeground("следит за службами")) {
            // The system refused the foreground start: the watch is not actually running.
            Keeper.prefs(this).edit().putBoolean(Keeper.P_RUNNING, false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        Keeper.prefs(this).edit().putBoolean(Keeper.P_RUNNING, true).apply();
        cleanupOldChannels();
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    /**
     * Removes the duplicate channels earlier versions created when they saw the system raise a
     * foreground-service channel's importance. They now only confuse the notification settings screen.
     */
    private void cleanupOldChannels() {
        try {
            NotificationManager nm =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            for (NotificationChannel ch : nm.getNotificationChannels()) {
                String id = ch.getId();
                if (id.equals(CHANNEL) || id.equals(CHANNEL_QUIET)) {
                    continue;
                }
                if (id.startsWith(CHANNEL_QUIET + "_") || id.startsWith(CHANNEL + "_")) {
                    try {
                        nm.deleteNotificationChannel(id);
                    } catch (Throwable ignored) {
                        // Still carrying a foreground notification: it will be cleaned next time.
                    }
                }
            }
        } catch (Throwable t) {
            Keeper.log(this, "чистка каналов: " + t.getMessage());
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        // Whatever stopped the service (the user, a refused foreground start or a system kill),
        // the app must not keep claiming that the watch is on.
        Keeper.prefs(this).edit().putBoolean(Keeper.P_RUNNING, false).apply();
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // A swipe from the recent list must not stop the watch. Android 12+ may refuse a start
        // from here, and that must not crash the service.
        try {
            startForegroundService(new Intent(this, KeeperService.class));
        } catch (Throwable t) {
            Keeper.log(this, "после свайпа не перезапустился: " + t.getMessage());
        }
        super.onTaskRemoved(rootIntent);
    }

    private Notification buildNote(String text, String channelId, boolean quiet) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, channelId)
                // Transparent icon: no padlock and no empty gap icon in the status bar.
                .setSmallIcon(R.drawable.ic_blank)
                .setContentTitle("A11y Keeper")
                .setContentText(text)
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setDefaults(0)
                .setContentIntent(open);
        if (quiet) {
            b.setPriority(Notification.PRIORITY_MIN);
        }
        return b.build();
    }

    private NotificationChannel newChannel(String id, CharSequence name, int importance) {
        NotificationChannel ch = new NotificationChannel(id, name, importance);
        ch.setShowBadge(false);
        if (importance <= NotificationManager.IMPORTANCE_MIN) {
            ch.setSound(null, null);
            ch.enableVibration(false);
        }
        ch.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
        return ch;
    }

    /**
     * Returns the fixed channel for the mode, creating it once. The importance is never compared
     * with what was asked for: Android raises a foreground-service channel to at least
     * IMPORTANCE_LOW anyway, and a new channel with the same name would silently undo the user's
     * "off" choice (the switch would look like it turns itself back on). One id per mode, forever.
     */
    private String ensureChannel(NotificationManager nm, String id, CharSequence name, int importance) {
        try {
            if (nm.getNotificationChannel(id) == null) {
                nm.createNotificationChannel(newChannel(id, name, importance));
            }
        } catch (Throwable t) {
            Keeper.log(this, "канал не создался: " + t.getMessage());
        }
        return id;
    }

    /** Enters the foreground; returns false when the system refused, so the service can stop cleanly. */
    private boolean startInForeground(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        boolean q = quiet();
        String id = q
                ? ensureChannel(nm, CHANNEL_QUIET, "Слежение (тихо)", NotificationManager.IMPORTANCE_MIN)
                : ensureChannel(nm, CHANNEL, "Слежение", NotificationManager.IMPORTANCE_LOW);
        if (appliedQuiet != null && appliedQuiet != q) {
            // The old note was posted on the other channel: drop it, or HyperOS keeps showing it.
            try {
                stopForeground(STOP_FOREGROUND_REMOVE);
                nm.cancel(NOTE_ID);
            } catch (Throwable ignored) {
            }
        }
        try {
            startForeground(NOTE_ID, buildNote(text, id, q));
        } catch (Throwable t) {
            // ForegroundServiceStartNotAllowedException, a blocked channel, POST_NOTIFICATIONS revoked…
            Keeper.log(this, "не смог выйти в foreground: " + t.getMessage());
            return false;
        }
        appliedQuiet = q;
        lastNote = text;
        return true;
    }

    private void setNote(String text) {
        if (text.equals(lastNote)) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        boolean q = quiet();
        String id = q
                ? ensureChannel(nm, CHANNEL_QUIET, "Слежение (тихо)", NotificationManager.IMPORTANCE_MIN)
                : ensureChannel(nm, CHANNEL, "Слежение", NotificationManager.IMPORTANCE_LOW);
        NotificationChannel ch = nm.getNotificationChannel(id);
        if (ch != null && ch.getImportance() == NotificationManager.IMPORTANCE_NONE) {
            // The user switched this channel off: posting would only make HyperOS show it again.
            lastNote = text;
            return;
        }
        try {
            nm.notify(NOTE_ID, buildNote(text, id, q));
            lastNote = text;
        } catch (Throwable ignored) {
        }
    }

    private void check() {
        long pausedUntil = Keeper.prefs(this).getLong(Keeper.P_PAUSE_UNTIL, 0L);
        if (pausedUntil > System.currentTimeMillis()) {
            if (screenOn()) {
                return;
            }
            // The screen went off while paused: the user is done changing settings, so resume now.
            Keeper.prefs(this).edit().putLong(Keeper.P_PAUSE_UNTIL, 0L).apply();
            Keeper.log(this, "пауза окончена: экран выключен");
        }
        String base = Keeper.prefs(this).getString(Keeper.P_BASE, null);
        if (base == null || base.isEmpty()) {
            return;
        }
        Set<String> want = Keeper.split(base);
        Set<String> now = Keeper.split(Keeper.read(this));

        Set<String> missing = new LinkedHashSet<>(want);
        missing.removeAll(now);
        if (missing.isEmpty()) {
            return;
        }
        if (!Keeper.hasPermission(this)) {
            setNote("нет разрешения на запись настроек");
            return;
        }

        LinkedHashSet<String> merged = new LinkedHashSet<>(now);
        merged.addAll(missing);
        String error = Keeper.write(this, Keeper.join(merged));
        if (error == null) {
            for (String m : missing) {
                Keeper.markRestored(this, m);
            }
            StringBuilder names = new StringBuilder();
            for (String m : missing) {
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(Keeper.shortName(m));
            }
            Keeper.log(this, "вернул: " + names);
            setNote("вернул службы: " + missing.size());
        } else {
            Keeper.log(this, "не смог записать: " + error);
        }
    }
}
