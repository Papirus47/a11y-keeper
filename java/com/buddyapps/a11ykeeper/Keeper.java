package com.buddyapps.a11ykeeper;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Shared helpers: reading/writing the accessibility setting and the baseline. */
final class Keeper {

    static final String KEY = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
    static final String P_BASE = "baseline";
    static final String P_RUNNING = "running";
    static final String P_PAUSE_UNTIL = "pause_until";
    static final String P_LOG = "log";
    static final String P_LAST_TIMES = "last_restored";
    static final String P_QUIET = "quiet_note";
    static final String P_APPS = "apps";
    static final String P_THEME = "theme";
    static final String P_STYLE = "style";
    static final String P_ACCENT = "accent";
    static final String P_ICONS = "icons";
    static final String P_LAUNCHER = "launcher_icon";
    static final String P_PROFILE_PREFIX = "profile_";
    static final String P_ACTIVE_PROFILE = "active_profile";
    /** Poll interval (ms) with the screen on / off; both user-configurable. */
    static final String P_RATE_ON = "rate_on_ms";
    static final String P_RATE_OFF = "rate_off_ms";
    /** Short 8-bit event sounds (service restored, service lost, app restricted). */
    static final String P_SOUND = "sounds_on";
    /** Last known restricted-apps signature, to detect a change only once. */
    static final String P_APPS_LIMITED_LAST = "apps_limited_last";
    static final String CH_VISIBLE = "keeper";
    static final String CH_QUIET = "keeper_quiet";
    static final String PERM = android.Manifest.permission.WRITE_SECURE_SETTINGS;
    static final String ACTION_START = "com.buddyapps.a11ykeeper.START";
    static final String ACTION_STOP = "com.buddyapps.a11ykeeper.STOP";

    private Keeper() {
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("keeper", Context.MODE_PRIVATE);
    }

    /** Poll interval with the screen on; clamped to 5 s..15 min. */
    static long rateOn(Context c) {
        return clampRate(prefs(c).getLong(P_RATE_ON, 15000L));
    }

    /** Poll interval with the screen off; clamped to 5 s..15 min. */
    static long rateOff(Context c) {
        return clampRate(prefs(c).getLong(P_RATE_OFF, 60000L));
    }

    private static long clampRate(long ms) {
        if (ms < 5000L) {
            return 5000L;
        }
        return ms > 900000L ? 900000L : ms;
    }

    static boolean hasPermission(Context c) {
        return c.checkSelfPermission(PERM) == PackageManager.PERMISSION_GRANTED;
    }

    static String read(Context c) {
        try {
            return Settings.Secure.getString(c.getContentResolver(), KEY);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Writes the value; returns null on success or the error message. */
    static String write(Context c, String value) {
        if (!hasPermission(c)) {
            return "нет разрешения WRITE_SECURE_SETTINGS";
        }
        try {
            boolean ok = Settings.Secure.putString(c.getContentResolver(), KEY, value);
            return ok ? null : "запись отклонена системой";
        } catch (Throwable t) {
            return String.valueOf(t.getMessage());
        }
    }

    static Set<String> split(String raw) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (raw != null && !raw.trim().isEmpty()) {
            for (String part : raw.split(":")) {
                String s = part.trim();
                if (!s.isEmpty()) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    static String join(Set<String> names) {
        StringBuilder sb = new StringBuilder();
        for (String s : names) {
            if (sb.length() > 0) {
                sb.append(':');
            }
            sb.append(s);
        }
        return sb.toString();
    }

    /**
     * Packs the user's settings into one profile string:
     * theme | quiet(0/1) | accent | icons | baseline services | style.
     * Quiet = notifications hidden. Accent/icons/style = the look. Baseline = the watched set.
     */
    static String profilePack(String theme, String style, boolean quiet, String accent, String icons,
            Set<String> baseline) {
        StringBuilder sb = new StringBuilder();
        sb.append(theme == null || theme.isEmpty() ? "system" : theme);
        sb.append('|');
        sb.append(quiet ? 1 : 0);
        sb.append('|');
        sb.append(accent == null || accent.isEmpty() ? "0" : accent);
        sb.append('|');
        sb.append(icons == null || icons.isEmpty() ? "letter" : icons);
        sb.append('|');
        sb.append(join(baseline));
        sb.append('|');
        sb.append(style == null || style.isEmpty() ? "solid" : style);
        return sb.toString();
    }

    /**
     * Unpacks a profile string into [theme, quiet("0"/"1"), accent, icons, baseline, style].
     * Older five-part payloads get the "solid" style. Returns null if malformed.
     */
    static String[] profileUnpack(String payload) {
        if (payload == null || payload.isEmpty()) {
            return null;
        }
        String[] parts = payload.split("\\|", 6);
        if (parts.length == 5) {
            return new String[]{parts[0], parts[1], parts[2], parts[3], parts[4], "solid"};
        }
        if (parts.length != 6) {
            return null;
        }
        return parts;
    }

    static String profileKey(int n) {
        return P_PROFILE_PREFIX + n;
    }

    /** A service's short name: package/Class */
    static String shortName(String component) {
        if (component == null) {
            return "";
        }
        int slash = component.indexOf('/');
        if (slash <= 0) {
            return component;
        }
        String pkg = component.substring(0, slash);
        String cls = component.substring(slash + 1);
        int dot = cls.lastIndexOf('.');
        return pkg + "/" + (dot >= 0 ? cls.substring(dot + 1) : cls);
    }

    static void log(Context c, String line) {
        SharedPreferences p = prefs(c);
        String stamp = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                .format(new java.util.Date());
        String entry = stamp + "  " + line;
        List<String> lines = new ArrayList<>();
        lines.add(entry);
        String old = p.getString(P_LOG, "");
        if (old != null && !old.isEmpty()) {
            for (String l : old.split("\n")) {
                if (!l.isEmpty() && lines.size() < 40) {
                    lines.add(l);
                }
            }
        }
        p.edit().putString(P_LOG, String.join("\n", lines)).apply();
    }

    static String logText(Context c) {
        return prefs(c).getString(P_LOG, "");
    }

    /** Remembers when a component was last put back, so its row can show the time. */
    static void markRestored(Context c, String component) {
        SharedPreferences p = prefs(c);
        String old = p.getString(P_LAST_TIMES, "");
        LinkedHashSet<String> lines = new LinkedHashSet<>();
        lines.add(component + "\t" + System.currentTimeMillis());
        if (old != null && !old.isEmpty()) {
            for (String l : old.split("\n")) {
                if (l.isEmpty() || lines.size() >= 200) {
                    continue;
                }
                int tab = l.lastIndexOf('\t');
                if (tab > 0 && l.substring(0, tab).equals(component)) {
                    continue;
                }
                lines.add(l);
            }
        }
        p.edit().putString(P_LAST_TIMES, String.join("\n", lines)).apply();
    }

    /** "HH:mm" of the last restore, or empty when it never happened. */
    static String lastRestored(Context c, String component) {
        String old = prefs(c).getString(P_LAST_TIMES, "");
        if (old == null || old.isEmpty()) {
            return "";
        }
        for (String l : old.split("\n")) {
            int tab = l.lastIndexOf('\t');
            if (tab <= 0 || !l.substring(0, tab).equals(component)) {
                continue;
            }
            try {
                long ms = Long.parseLong(l.substring(tab + 1));
                return new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                        .format(new java.util.Date(ms));
            } catch (Throwable ignored) {
                return "";
            }
        }
        return "";
    }

    /**
     * Starts the foreground watch, whatever the API level. Failures (HyperOS refusing a background
     * start, a missing permission) are logged instead of crashing the caller; returns whether the
     * start was accepted.
     */
    static boolean startWatch(Context c) {
        Intent svc = new Intent(c, KeeperService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(svc);
            } else {
                c.startService(svc);
            }
            return true;
        } catch (Throwable t) {
            log(c, "служба не запустилась: " + t.getMessage());
            return false;
        }
    }
}
