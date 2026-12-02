package com.buddyapps.a11ykeeper;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int STYLE_PRIMARY = 0;
    private static final int STYLE_NORMAL = 1;
    private static final int STYLE_DANGER = 2;
    private static final int STYLE_GOOD = 3;

    private TextView status;
    private TextView noteButton;
    private TextView appsButton;
    private LinearLayout appsCard;
    private String lastAppsKey = "";
    private TextView list;
    private TextView log;
    private LinearLayout content;

    private int cPage;
    private int cCard;
    private int cText;
    private int cMuted;
    private int cStroke;
    private int cCodeBg;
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
        applyPalette();

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(cPage);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        content.setPadding(pad, pad, pad, dp(24));
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("A11y Keeper");
        title.setTextSize(24);
        title.setTextColor(cText);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(dp(2), dp(4), 0, dp(6));
        content.addView(title);

        TextView about = new TextView(this);
        about.setText("HyperOS выкидывает приложение из списка служб специальных возможностей "
                + "(при очистке памяти, ультра-энергосбережении и т.п.). Это приложение раз в несколько "
                + "секунд сверяет список с сохранённым и возвращает пропавшие службы.\n\n"
                + "Нужно одно разрешение. Проще всего выдать его командой в приложении ADB на телефоне:");
        about.setTextSize(14);
        about.setTextColor(cMuted);
        about.setPadding(dp(2), 0, dp(2), dp(8));
        content.addView(about);

        final String cmd = "pm grant " + getPackageName() + " " + Keeper.PERM;
        TextView cmdView = new TextView(this);
        cmdView.setText(cmd);
        cmdView.setTextIsSelectable(true);
        cmdView.setTypeface(Typeface.MONOSPACE);
        cmdView.setTextSize(12);
        cmdView.setTextColor(cText);
        cmdView.setBackground(rounded(cCodeBg, dp(12), cStroke));
        cmdView.setPadding(dp(12), dp(12), dp(12), dp(12));
        content.addView(cmdView);

        addButton("Скопировать команду", STYLE_NORMAL, v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("command", cmd));
            toast("Скопировано");
        });

        LinearLayout statusCard = card();
        status = new TextView(this);
        status.setTextSize(14);
        status.setTextColor(cText);
        status.setLineSpacing(dp(2), 1f);
        statusCard.addView(status);
        content.addView(statusCard);

        addSection("Слежение");

        addButton("Проверить разрешение", STYLE_NORMAL, v -> {
            refreshStatus();
            if (!Keeper.hasPermission(this)) {
                toast("Разрешения пока нет");
                return;
            }
            String error = Keeper.write(this, Keeper.read(this));
            toast(error == null ? "Разрешение есть, запись работает" : "Не получилось: " + error);
            refreshStatus();
        });

        addButton("Запомнить текущий набор и включить слежение", STYLE_PRIMARY, v -> {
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

        addButton("Выбрать службы для слежения…", STYLE_NORMAL, v -> chooseServices());

        addButton("Пауза 10 минут (менять настройки вручную)", STYLE_NORMAL, v -> {
            Keeper.prefs(this).edit()
                    .putLong(Keeper.P_PAUSE_UNTIL, System.currentTimeMillis() + 10 * 60 * 1000L).apply();
            Keeper.log(this, "пауза на 10 минут");
            refreshStatus();
            toast("Пауза 10 минут");
        });

        addButton("Остановить слежение", STYLE_DANGER, v -> {
            stopService(new Intent(this, KeeperService.class));
            Keeper.prefs(this).edit().putBoolean(Keeper.P_RUNNING, false).apply();
            refreshStatus();
        });

        addSection("Приложения");
        appsButton = addButton("Выбрать приложения для настроек…", STYLE_NORMAL, v -> chooseApps());
        TextView appsHint = new TextView(this);
        appsHint.setText("Нажми на выбранное приложение — откроются его настройки: "
                + "работа в фоне, автозапуск HyperOS, батарея. Выставить их самой HyperOS "
                + "чужому приложению не даёт, поэтому откроется нужный системный экран.");
        appsHint.setTextSize(12);
        appsHint.setTextColor(cMuted);
        appsHint.setPadding(dp(4), dp(4), dp(4), 0);
        content.addView(appsHint);
        appsCard = card();
        content.addView(appsCard);

        addSection("Уведомление");

        noteButton = addButton("", STYLE_NORMAL, v -> {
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

        addButton("Настройки уведомления в системе", STYLE_NORMAL, v -> openNoteSettings());

        TextView noteAbout = new TextView(this);
        noteAbout.setText("Слежение работает как foreground-служба, поэтому совсем без уведомления "
                + "Android её не оставит. Значок уведомления прозрачный — в строке состояния ничего "
                + "не видно. В тихом режиме оно ещё и без звука. Убрать совсем можно в системных "
                + "настройках уведомления (кнопка выше) — служба продолжит работать.");
        noteAbout.setTextSize(12);
        noteAbout.setTextColor(cMuted);
        noteAbout.setPadding(dp(4), dp(4), dp(4), 0);
        content.addView(noteAbout);

        addSection("Сейчас и журнал");

        LinearLayout infoCard = card();
        list = new TextView(this);
        list.setTextSize(12);
        list.setTextColor(cText);
        list.setTypeface(Typeface.MONOSPACE);
        infoCard.addView(list);

        log = new TextView(this);
        log.setTextSize(12);
        log.setTextColor(cMuted);
        log.setTypeface(Typeface.MONOSPACE);
        log.setPadding(0, dp(10), 0, 0);
        infoCard.addView(log);
        content.addView(infoCard);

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
        Keeper.startWatch(this);
    }


    /** Jumps to this app's channel screen, where the note can be switched off for good. */
    private void openNoteSettings() {
        boolean quiet = Keeper.prefs(this).getBoolean(Keeper.P_QUIET, false);
        Intent i = new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName())
                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,
                        quiet ? Keeper.CH_QUIET : Keeper.CH_VISIBLE);
        try {
            startActivity(i);
        } catch (Throwable t) {
            toast("Не получилось открыть настройки");
        }
    }

    /** Lets the user pick exactly which accessibility services are watched. */
    private void chooseServices() {
        final PackageManager pm = getPackageManager();
        // Some Android builds hide services of ordinary (non-system) apps from
        // AccessibilityManager for apps that are not accessibility tools, so ask PackageManager
        // directly and merge with what the accessibility manager reports.
        final Map<String, String> found = new HashMap<>();
        final Set<String> keys = new HashSet<>();
        try {
            Intent query = new Intent("android.accessibilityservice.AccessibilityService");
            for (ResolveInfo ri : pm.queryIntentServices(query, 0)) {
                if (ri == null || ri.serviceInfo == null
                        || ri.serviceInfo.packageName == null || ri.serviceInfo.name == null) {
                    continue;
                }
                String id = canonicalId(new ComponentName(ri.serviceInfo.packageName,
                        ri.serviceInfo.name).flattenToString());
                if (!keys.add(id)) {
                    continue;
                }
                String label;
                try {
                    label = String.valueOf(ri.serviceInfo.loadLabel(pm));
                } catch (Throwable t) {
                    label = ri.serviceInfo.packageName;
                }
                found.put(id, label);
            }
        } catch (Throwable t) {
            Keeper.log(this, "список служб: " + t.getMessage());
        }
        // Fallback for ROMs where PackageManager hides services even with <queries>.
        if (found.isEmpty()) {
            try {
                android.view.accessibility.AccessibilityManager am =
                        (android.view.accessibility.AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
                for (android.accessibilityservice.AccessibilityServiceInfo info
                        : am.getInstalledAccessibilityServiceList()) {
                    String id = canonicalId(info.getId());
                    if (id == null || id.isEmpty() || !keys.add(id)) {
                        continue;
                    }
                    String label;
                    try {
                        label = String.valueOf(info.getResolveInfo().loadLabel(pm));
                    } catch (Throwable t) {
                        label = Keeper.shortName(id);
                    }
                    found.put(id, label);
                }
            } catch (Throwable ignored) {
            }
        }

        if (found.isEmpty()) {
            toast("Служб доступности на телефоне не найдено");
            return;
        }

        // Short main names only: the long package/class string moves to a long-press popup.
        final List<String> ids = new ArrayList<>(found.keySet());
        ids.sort((a, b) -> found.get(a).compareToIgnoreCase(found.get(b)));
        final Map<String, Integer> seen = new HashMap<>();
        for (String id : ids) {
            String name = found.get(id);
            Integer n = seen.get(name);
            seen.put(name, n == null ? 1 : n + 1);
        }
        final String[] labels = new String[ids.size()];
        final boolean[] checked = new boolean[ids.size()];
        final Set<String> base = Keeper.split(Keeper.prefs(this).getString(Keeper.P_BASE, null));
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            String label = found.get(id);
            if (seen.get(label) != null && seen.get(label) > 1) {
                label += " (" + classLeaf(id) + ")";
            }
            labels[i] = label;
            checked[i] = base.contains(id);
        }

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(24), dp(18), dp(24), dp(2));
        TextView headTitle = new TextView(this);
        headTitle.setText("Следить за службами");
        headTitle.setTextSize(20);
        headTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        headTitle.setTextColor(attrColor(android.R.attr.textColorPrimary, cText));
        TextView headHint = new TextView(this);
        headHint.setText("Долгое нажатие на строку — полное имя службы");
        headHint.setTextSize(12);
        headHint.setTextColor(attrColor(android.R.attr.textColorSecondary, cMuted));
        headHint.setPadding(0, dp(4), 0, 0);
        head.addView(headTitle);
        head.addView(headHint);

        final android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setCustomTitle(head)
                .setMultiChoiceItems(labels, checked,
                        (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Сохранить", (d, which) -> {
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
                    if (chosen.isEmpty()) {
                        // Nothing to hold on to any more: do not keep a foreground service around.
                        stopService(new Intent(this, KeeperService.class));
                        Keeper.prefs(this).edit().putBoolean(Keeper.P_RUNNING, false).apply();
                        toast("Набор пуст — слежение выключено");
                    }
                    refreshStatus();
                })
                .setNegativeButton("Отмена", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getListView().setOnItemLongClickListener(
                (parent, view, position, rowId) -> {
                    new android.app.AlertDialog.Builder(MainActivity.this)
                            .setTitle(labels[position])
                            .setMessage(ids.get(position))
                            .setPositiveButton("OK", null)
                            .show();
                    return true;
                }));
        dialog.show();
    }

    /** Picks the ordinary apps this screen should offer shortcuts for (VPN, music, chat…). */
    private void chooseApps() {
        final PackageManager pm = getPackageManager();
        final Map<String, String> found = new HashMap<>();
        try {
            Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
                if (ri == null || ri.activityInfo == null || ri.activityInfo.packageName == null) {
                    continue;
                }
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || found.containsKey(pkg)) {
                    continue;
                }
                String label;
                try {
                    label = String.valueOf(ri.activityInfo.loadLabel(pm));
                } catch (Throwable t) {
                    label = pkg;
                }
                found.put(pkg, label);
            }
        } catch (Throwable t) {
            Keeper.log(this, "список приложений: " + t.getMessage());
        }
        if (found.isEmpty()) {
            toast("Приложений не найдено");
            return;
        }

        final List<String> all = new ArrayList<>(found.keySet());
        all.sort((a, b) -> found.get(a).compareToIgnoreCase(found.get(b)));
        final Set<String> chosen = Keeper.split(Keeper.prefs(this).getString(Keeper.P_APPS, null));
        final Map<String, Boolean> state = new HashMap<>();
        for (String pkg : all) {
            state.put(pkg, chosen.contains(pkg));
        }

        final android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, dp(14), pad, dp(6));

        TextView title = new TextView(this);
        title.setText("Приложения");
        title.setTextSize(20);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(attrColor(android.R.attr.textColorPrimary, cText));
        TextView hint = new TextView(this);
        hint.setText("Отметь приложения, которым нужен фон (VPN, музыка, мессенджеры)");
        hint.setTextSize(12);
        hint.setTextColor(attrColor(android.R.attr.textColorSecondary, cMuted));
        hint.setPadding(0, dp(4), 0, 0);
        root.addView(title);
        root.addView(hint);

        final android.widget.EditText search = new android.widget.EditText(this);
        search.setSingleLine(true);
        search.setHint("Поиск по названию");
        search.setTextSize(15);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        root.addView(search, slp);

        final List<String> visible = new ArrayList<>(all);
        final android.widget.ListView listView = new android.widget.ListView(this);
        listView.setDivider(null);
        final android.widget.BaseAdapter adapter = new android.widget.BaseAdapter() {
            @Override
            public int getCount() {
                return visible.size();
            }

            @Override
            public Object getItem(int position) {
                return visible.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                android.widget.CheckedTextView tv;
                if (convertView instanceof android.widget.CheckedTextView) {
                    tv = (android.widget.CheckedTextView) convertView;
                } else {
                    tv = (android.widget.CheckedTextView) getLayoutInflater().inflate(
                            android.R.layout.simple_list_item_multiple_choice, parent, false);
                }
                String pkg = visible.get(position);
                tv.setText(found.get(pkg));
                tv.setChecked(Boolean.TRUE.equals(state.get(pkg)));
                return tv;
            }
        };
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            String pkg = visible.get(position);
            state.put(pkg, !Boolean.TRUE.equals(state.get(pkg)));
            adapter.notifyDataSetChanged();
        });
        int listHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.5f);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listHeight);
        llp.topMargin = dp(6);
        root.addView(listView, llp);

        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                String q = s.toString().trim().toLowerCase(java.util.Locale.ROOT);
                visible.clear();
                for (String pkg : all) {
                    if (q.isEmpty()
                            || found.get(pkg).toLowerCase(java.util.Locale.ROOT).contains(q)
                            || pkg.toLowerCase(java.util.Locale.ROOT).contains(q)) {
                        visible.add(pkg);
                    }
                }
                adapter.notifyDataSetChanged();
                listView.setSelection(0);
            }
        });

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.END);
        android.widget.Button cancel = new android.widget.Button(this);
        cancel.setText("Отмена");
        cancel.setOnClickListener(v -> dialog.dismiss());
        android.widget.Button save = new android.widget.Button(this);
        save.setText("Сохранить");
        save.setOnClickListener(v -> {
            LinkedHashSet<String> picked = new LinkedHashSet<>();
            for (String pkg : all) {
                if (Boolean.TRUE.equals(state.get(pkg))) {
                    picked.add(pkg);
                }
            }
            Keeper.prefs(this).edit().putString(Keeper.P_APPS, Keeper.join(picked)).apply();
            lastAppsKey = "";
            dialog.dismiss();
            refreshStatus();
        });
        buttons.addView(cancel);
        buttons.addView(save);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(4);
        root.addView(buttons, blp);

        dialog.setContentView(root);
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(
                        (int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        });
        dialog.show();
    }

    /** Rebuilds the chosen-apps card, only when the selection actually changed. */
    private void rebuildApps() {
        if (appsCard == null) {
            return;
        }
        String key = Keeper.prefs(this).getString(Keeper.P_APPS, "");
        Set<String> pkgs = Keeper.split(key);
        if (appsButton != null) {
            appsButton.setText(pkgs.isEmpty()
                    ? "Выбрать приложения для настроек…"
                    : "Выбрать приложения для настроек… (" + pkgs.size() + ")");
        }
        if (key.equals(lastAppsKey)) {
            return;
        }
        lastAppsKey = key;
        appsCard.removeAllViews();
        if (pkgs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Пока ничего не выбрано.");
            empty.setTextSize(13);
            empty.setTextColor(cMuted);
            empty.setPadding(dp(4), dp(4), dp(4), dp(4));
            appsCard.addView(empty);
            return;
        }
        PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        for (final String pkg : pkgs) {
            String label;
            boolean unlimited = false;
            try {
                label = String.valueOf(getPackageManager().getApplicationInfo(pkg, 0)
                        .loadLabel(getPackageManager()));
            } catch (Throwable t) {
                label = pkg;
            }
            try {
                unlimited = power != null && power.isIgnoringBatteryOptimizations(pkg);
            } catch (Throwable ignored) {
            }
            TextView row = new TextView(this);
            row.setText(label + "\n" + (unlimited ? "фон: без ограничений" : "фон: ограничен"));
            row.setTextSize(14);
            row.setTextColor(cText);
            row.setLineSpacing(dp(2), 1f);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(rounded(cCodeBg, dp(12), cStroke));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            row.setLayoutParams(lp);
            row.setClickable(true);
            final String shown = label;
            row.setOnClickListener(v -> openAppActions(pkg, shown));
            appsCard.addView(row);
        }
    }

    /** One app: the handful of system screens that decide whether it survives in the background. */
    private void openAppActions(final String pkg, String label) {
        PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        boolean unlimited = false;
        try {
            unlimited = power != null && power.isIgnoringBatteryOptimizations(pkg);
        } catch (Throwable ignored) {
        }
        final String[] items = {
                unlimited ? "Работа в фоне: уже без ограничений"
                        : "Разрешить работу в фоне (запрос системы)",
                "Автозапуск в HyperOS…",
                "Настройки приложения (батарея, уведомления)…",
                "Как закрепить в недавних"
        };
        new android.app.AlertDialog.Builder(this)
                .setTitle(label)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        askBattery(pkg);
                    } else if (which == 1) {
                        openAutoStart(pkg);
                    } else if (which == 2) {
                        openAppDetails(pkg);
                    } else {
                        toast("Открой недавние, нажми и удерживай карточку приложения и выбери замок");
                    }
                })
                .show();
    }

    /** Android's own "allow this app to run in the background?" confirmation. */
    private void askBattery(String pkg) {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + pkg)));
        } catch (Throwable t) {
            toast("Система не дала запрос — открой настройки приложения");
            openAppDetails(pkg);
        }
    }

    /** HyperOS autostart list (Security app). The toggle itself is still the user's tap. */
    private void openAutoStart(String pkg) {
        Intent i = new Intent("miui.intent.action.OP_AUTO_START");
        i.addCategory(Intent.CATEGORY_DEFAULT);
        i.putExtra("package_name", pkg);
        try {
            startActivity(i);
        } catch (Throwable t) {
            toast("Не нашёл экран автозапуска");
            openAppDetails(pkg);
        }
    }

    private void openAppDetails(String pkg) {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + pkg)));
        } catch (Throwable t) {
            toast("Не получилось открыть настройки");
        }
    }

    /** Last part of a component's class: MLAccessibilityService for …world.MLAccessibilityService. */
    private static String classLeaf(String component) {
        int slash = component.indexOf('/');
        String cls = slash >= 0 ? component.substring(slash + 1) : component;
        int dot = cls.lastIndexOf('.');
        return dot >= 0 ? cls.substring(dot + 1) : cls;
    }

    /**
     * One spelling per component: "pkg/.Class" and "pkg/pkg.Class" are the same service, and the
     * system reports it in either form in different places.
     */
    private static String canonicalId(String raw) {
        if (raw == null) {
            return null;
        }
        ComponentName cn = ComponentName.unflattenFromString(raw);
        if (cn == null) {
            return raw;
        }
        String cls = cn.getClassName();
        if (cls.startsWith(".")) {
            cls = cn.getPackageName() + cls;
        }
        return new ComponentName(cn.getPackageName(), cls).flattenToString();
    }

    /** A colour from the current dialog/app theme, with a fallback for odd OEM themes. */
    private int attrColor(int attr, int fallback) {
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(attr, tv, true)) {
            if (tv.resourceId != 0) {
                try {
                    return getResources().getColor(tv.resourceId, getTheme());
                } catch (Throwable ignored) {
                }
            }
            return tv.data;
        }
        return fallback;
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
        android.app.NotificationChannel ch =
                nm.getNotificationChannel(quiet ? Keeper.CH_QUIET : Keeper.CH_VISIBLE);
        boolean muted = !nm.areNotificationsEnabled()
                || (ch != null && ch.getImportance() == android.app.NotificationManager.IMPORTANCE_NONE);
        sb.append("\nУведомления приложения: ")
                .append(muted ? "выключены в системе (уведомления не будет)" : "показываются");
        status.setText(sb.toString());
        if (noteButton != null) {
            noteButton.setText(quiet
                    ? "Уведомление: скрыто (тихий режим) — нажми, чтобы показывать"
                    : "Уведомление: показывается — нажми, чтобы скрыть");
            styleButton(noteButton, quiet ? STYLE_GOOD : STYLE_NORMAL);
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
        rebuildApps();
    }

    private void applyPalette() {
        boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if (night) {
            cPage = 0xFF0F1115;
            cCard = 0xFF1C1F26;
            cText = 0xFFF3F4F6;
            cMuted = 0xFFB0B6C0;
            cStroke = 0xFF343844;
            cCodeBg = 0xFF262A33;
        } else {
            cPage = 0xFFF3F4F6;
            cCard = 0xFFFFFFFF;
            cText = 0xFF111827;
            cMuted = 0xFF4B5563;
            cStroke = 0xFFE5E7EB;
            cCodeBg = 0xFFF7F8FA;
        }
    }

    private void addSection(String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(13);
        t.setTextColor(cMuted);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(4), dp(14), dp(4), dp(2));
        content.addView(t);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(rounded(cCard, dp(16), 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView addButton(String text, int style, View.OnClickListener listener) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(listener);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        styleButton(b, style);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        content.addView(b);
        return b;
    }

    private void styleButton(TextView b, int style) {
        boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        int bg;
        int fg;
        int stroke = 0;
        int ripple;
        if (style == STYLE_PRIMARY) {
            bg = 0xFF0D84FF;
            fg = 0xFFFFFFFF;
            ripple = 0x33FFFFFF;
        } else if (style == STYLE_DANGER) {
            bg = night ? 0xFF3A1D22 : 0xFFFFF1F2;
            fg = night ? 0xFFFF8A80 : 0xFFDC2626;
            stroke = night ? 0x66FF8A80 : 0x33DC2626;
            ripple = 0x22DC2626;
        } else if (style == STYLE_GOOD) {
            bg = night ? 0xFF143028 : 0xFFECFDF3;
            fg = night ? 0xFF6EE7B7 : 0xFF047857;
            stroke = night ? 0x666EE7B7 : 0x33047857;
            ripple = 0x22047857;
        } else {
            bg = night ? 0xFF262A33 : 0xFFFFFFFF;
            fg = cText;
            stroke = cStroke;
            ripple = night ? 0x22FFFFFF : 0x220D84FF;
        }
        GradientDrawable shape = rounded(bg, dp(14), stroke);
        GradientDrawable mask = rounded(0xFFFFFFFF, dp(14), 0);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, mask));
        b.setTextColor(fg);
    }

    private GradientDrawable rounded(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        if (stroke != 0) {
            d.setStroke(Math.max(1, dp(1)), stroke);
        }
        return d;
    }

    private void toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
