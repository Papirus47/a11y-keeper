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

import java.util.LinkedHashSet;
import java.util.Set;

/** Checks the accessibility setting over and over, and puts back whatever HyperOS removed. */
public class KeeperService extends Service {

    static final long PERIOD_MS = 6000L;
    private static final String CHANNEL = "keeper";
    private static final String CHANNEL_QUIET = "keeper_quiet";
    private static final int NOTE_ID = 42;

    /** Mode the current note was posted in, so a change swaps the note instead of stacking it. */
    private Boolean appliedQuiet;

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
            handler.postDelayed(this, PERIOD_MS);
        }
    };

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
        startInForeground("следит за службами");
        Keeper.prefs(this).edit().putBoolean(Keeper.P_RUNNING, true).apply();
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // A swipe from the recent list must not stop the watch.
        Intent again = new Intent(this, KeeperService.class);
        startForegroundService(again);
        super.onTaskRemoved(rootIntent);
    }

    private Notification buildNote(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this,
                quiet() ? CHANNEL_QUIET : CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("A11y Keeper")
                .setContentText(text)
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setDefaults(0)
                .setContentIntent(open);
        if (quiet()) {
            // A quiet note is also "low" so the system does not bump it up.
            b.setPriority(Notification.PRIORITY_MIN);
        }
        return b.build();
    }

    /**
     * Makes sure the channel has the importance we want. HyperOS (and the user's own taps) can change
     * or drop a channel, so a mismatch is recreated instead of being trusted.
     */
    private void ensureChannel(NotificationManager nm, String id, CharSequence name, int importance) {
        NotificationChannel ch = nm.getNotificationChannel(id);
        if (ch != null && ch.getImportance() == importance) {
            return;
        }
        if (ch != null) {
            nm.deleteNotificationChannel(id);
        }
        ch = new NotificationChannel(id, name, importance);
        ch.setShowBadge(false);
        if (importance <= NotificationManager.IMPORTANCE_MIN) {
            ch.setSound(null, null);
            ch.enableVibration(false);
        }
        ch.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
        nm.createNotificationChannel(ch);
    }

    private void startInForeground(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        ensureChannel(nm, CHANNEL, "Слежение", NotificationManager.IMPORTANCE_LOW);
        ensureChannel(nm, CHANNEL_QUIET, "Слежение (тихо)", NotificationManager.IMPORTANCE_MIN);
        boolean q = quiet();
        if (appliedQuiet != null && appliedQuiet != q) {
            // The old note was posted on the other channel: drop it, or HyperOS keeps showing it.
            stopForeground(STOP_FOREGROUND_REMOVE);
        }
        nm.cancel(NOTE_ID);
        startForeground(NOTE_ID, buildNote(text));
        appliedQuiet = q;
    }

    private void setNote(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        ensureChannel(nm, CHANNEL, "Слежение", NotificationManager.IMPORTANCE_LOW);
        ensureChannel(nm, CHANNEL_QUIET, "Слежение (тихо)", NotificationManager.IMPORTANCE_MIN);
        nm.notify(NOTE_ID, buildNote(text));
    }

    private void check() {
        long pausedUntil = Keeper.prefs(this).getLong(Keeper.P_PAUSE_UNTIL, 0L);
        if (pausedUntil > System.currentTimeMillis()) {
            return;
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
