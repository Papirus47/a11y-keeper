package com.buddyapps.a11ykeeper;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {

    private TextView status;
    private Button noteButton;
    private TextView list;
    private TextView log;
    private LinearLayout content;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            refreshStatus();
            ui.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        content.setPadding(pad, pad, pad, pad);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("A11y Keeper");
        title.setTextSize(22);
        title.setPadding(0, 0, 0, dp(8));
        content.addView(title);

        TextView about = new TextView(this);
        about.setText("HyperOS выкидывает приложение из списка служб специальных возможностей "
                + "(при очистке памяти, ультра-энергосбережении и т.п.). Это приложение раз в несколько "
                + "секунд сверяет список с сохранённым и возвращает пропавшие службы.\n\n"
                + "Нужно одно разрешение. Проще всего выдать его командой в приложении ADB на телефоне:");
        about.setTextSize(14);
        about.setPadding(0, 0, 0, dp(8));
        content.addView(about);

        final String cmd = "pm grant " + getPackageName() + " " + Keeper.PERM;
        TextView cmdView = new TextView(this);
        cmdView.setText(cmd);
        cmdView.setTextIsSelectable(true);
        cmdView.setTypeface(android.graphics.Typeface.MONOSPACE);
        cmdView.setTextSize(12);
        cmdView.setBackgroundColor(0xFFEEEEEE);
        cmdView.setPadding(dp(8), dp(8), dp(8), dp(8));
        content.addView(cmdView);

        Button copy = new Button(this);
        copy.setText("Скопировать команду");
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("command", cmd));
            toast("Скопировано");
        });
        content.addView(copy);

        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(0, dp(10), 0, dp(6));
        content.addView(status);

        addButton("Проверить разрешение", v -> {
            refreshStatus();
            if (!Keeper.hasPermission(this)) {
                toast("Разрешения пока нет");
                return;
            }
            String error = Keeper.write(this, Keeper.read(this));
            toast(error == null ? "Разрешение есть, запись работает" : "Не получилось: " + error);
            refreshStatus();
        });

        addButton("Запомнить текущий набор и включить слежение", v -> {
            String now = Keeper.read(this);
            if (now == null || now.trim().isEmpty()) {
                toast("Сейчас не включено ни одной службы — сначала включи нужные");
                return;
            }
            Keeper.prefs(this).edit()
                    .putString(Keeper.P_BASE, Keeper.join(Keeper.split(now)))
                    .putLong(Keeper.P_PAUSE_UNTIL, 0L)
                    .apply();
            Keeper.log(this, "запомнил " + Keeper.split(now).size() + " служб");
            startService();
            refreshStatus();
            toast("Запомнил и слежу");
        });

        addButton("Выбрать службы для слежения…", v -> chooseServices());

        addButton("Пауза 10 минут (менять настройки вручную)", v -> {
            Keeper.prefs(this).edit()
                    .putLong(Keeper.P_PAUSE_UNTIL, System.currentTimeMillis() + 10 * 60 * 1000L).apply();
            Keeper.log(this, "пауза на 10 минут");
            refreshStatus();
            toast("Пауза 10 минут");
        });

        addButton("Остановить слежение", v -> {
            stopService(new Intent(this, KeeperService.class));
            Keeper.prefs(this).edit().putBoolean(Keeper.P_RUNNING, false).apply();
            refreshStatus();
        });

        noteButton = addButton("", v -> {
            boolean q = !Keeper.prefs(this).getBoolean(Keeper.P_QUIET, false);
            // commit(), not apply(): the choice must survive a service restart or a kill right after.
            boolean saved = Keeper.prefs(this).edit().putBoolean(Keeper.P_QUIET, q).commit();
            Keeper.log(this, q ? "уведомление: тихий режим" : "уведомление: обычный режим");
            if (Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false)) {
                startService();
            }
            refreshStatus();
            toast(!saved ? "Не удалось сохранить выбор"
                    : q ? "Уведомление убрано в тихие" : "Уведомление снова видно");
        });

        TextView noteAbout = new TextView(this);
        noteAbout.setText("Слежение работает как foreground-служба, поэтому совсем без уведомления "
                + "Android её не оставит. В тихом режиме уведомление не висит иконкой в строке состояния, "
                + "не издаёт звуков и сворачивается вниз шторки одной строкой.");
        noteAbout.setTextSize(12);
        noteAbout.setPadding(0, dp(6), 0, 0);
        content.addView(noteAbout);

        list = new TextView(this);
        list.setTextSize(12);
        list.setTypeface(android.graphics.Typeface.MONOSPACE);
        list.setPadding(0, dp(10), 0, 0);
        content.addView(list);

        log = new TextView(this);
        log.setTextSize(12);
        log.setTypeface(android.graphics.Typeface.MONOSPACE);
        log.setPadding(0, dp(12), 0, 0);
        content.addView(log);

        if (Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false)) {
            startService();
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        ui.removeCallbacks(refresh);
        ui.postDelayed(refresh, 2000);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(refresh);
        super.onPause();
    }

    private void startService() {
        Intent svc = new Intent(this, KeeperService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(svc);
        } else {
            startService(svc);
        }
    }


    /** Lets the user pick exactly which accessibility services are watched. */
    private void chooseServices() {
        android.view.accessibility.AccessibilityManager am =
                (android.view.accessibility.AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        List<android.accessibilityservice.AccessibilityServiceInfo> infos =
                am.getInstalledAccessibilityServiceList();
        final List<String> ids = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        final Set<String> base = Keeper.split(Keeper.prefs(this).getString(Keeper.P_BASE, null));
        final boolean[] checked = new boolean[infos.size()];
        for (int i = 0; i < infos.size(); i++) {
            android.accessibilityservice.AccessibilityServiceInfo info = infos.get(i);
            String id = info.getId();
            if (id == null || id.isEmpty()) {
                continue;
            }
            String label;
            try {
                label = String.valueOf(info.getResolveInfo().loadLabel(getPackageManager()));
            } catch (Throwable t) {
                label = Keeper.shortName(id);
            }
            ids.add(id);
            labels.add(label + "\n" + Keeper.shortName(id));
            checked[ids.size() - 1] = base.contains(id);
        }
        if (ids.isEmpty()) {
            toast("Служб доступности на телефоне не найдено");
            return;
        }

        new android.app.AlertDialog.Builder(this)
                .setTitle("Следить за службами")
                .setMultiChoiceItems(labels.toArray(new CharSequence[0]), checked,
                        (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    LinkedHashSet<String> chosen = new LinkedHashSet<>();
                    for (int i = 0; i < ids.size(); i++) {
                        if (checked[i]) {
                            chosen.add(ids.get(i));
                        }
                    }
                    Keeper.prefs(this).edit().putString(Keeper.P_BASE, Keeper.join(chosen)).apply();
                    Keeper.log(this, "набор обновлён: " + chosen.size() + " служб");
                    if (Keeper.hasPermission(this) && !chosen.isEmpty()) {
                        LinkedHashSet<String> merged = new LinkedHashSet<>(Keeper.split(Keeper.read(this)));
                        LinkedHashSet<String> missing = new LinkedHashSet<>(chosen);
                        missing.removeAll(merged);
                        merged.addAll(missing);
                        if (!missing.isEmpty()) {
                            String error = Keeper.write(this, Keeper.join(merged));
                            Keeper.log(this, error == null
                                    ? "включил сразу: " + missing.size()
                                    : "не смог включить: " + error);
                        }
                    }
                    if (Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false)) {
                        startService();
                    }
                    refreshStatus();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void refreshStatus() {
        boolean perm = Keeper.hasPermission(this);
        Set<String> base = Keeper.split(Keeper.prefs(this).getString(Keeper.P_BASE, null));
        Set<String> now = Keeper.split(Keeper.read(this));
        LinkedHashSet<String> missing = new LinkedHashSet<>(base);
        missing.removeAll(now);

        long pauseUntil = Keeper.prefs(this).getLong(Keeper.P_PAUSE_UNTIL, 0L);
        long leftS = Math.max(0, (pauseUntil - System.currentTimeMillis()) / 1000);
        boolean running = Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false);

        StringBuilder sb = new StringBuilder();
        sb.append("Разрешение: ").append(perm ? "есть" : "НЕТ").append('\n');
        sb.append("Слежение: ").append(running ? "включено" : "выключено").append('\n');
        if (leftS > 0) {
            sb.append("Пауза ещё ").append(leftS / 60).append(" мин ").append(leftS % 60).append(" с\n");
        }
        sb.append("В наборе: ").append(base.size()).append(", сейчас включено: ").append(now.size());
        if (!missing.isEmpty()) {
            sb.append("\nНе хватает: ");
            boolean first = true;
            for (String m : missing) {
                if (!first) {
                    sb.append(", ");
                }
                first = false;
                sb.append(Keeper.shortName(m));
            }
        }
        boolean quiet = Keeper.prefs(this).getBoolean(Keeper.P_QUIET, false);
        android.app.NotificationManager nm =
                (android.app.NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        sb.append("\nУведомления приложения: ")
                .append(nm.areNotificationsEnabled() ? "разрешены" : "выключены в системе");
        status.setText(sb.toString());
        if (noteButton != null) {
            noteButton.setText(quiet
                    ? "Уведомление: скрыто (тихий режим) — нажми, чтобы показывать"
                    : "Уведомление: показывается — нажми, чтобы скрыть");
        }

        StringBuilder lst = new StringBuilder("Сейчас в списке:\n");
        if (now.isEmpty()) {
            lst.append("(пусто)\n");
        }
        for (String n : now) {
            lst.append("· ").append(Keeper.shortName(n)).append('\n');
        }
        list.setText(lst.toString());

        String text = Keeper.logText(this);
        log.setText(text.isEmpty() ? "Событий пока нет." : text);
    }

    private Button addButton(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(listener);
        content.addView(b);
        return b;
    }

    private void toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
