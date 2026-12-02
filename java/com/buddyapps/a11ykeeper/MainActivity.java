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
    private static final int STYLE_SELECTED = 4;

    private TextView statusPerm;
    private TextView statusRun;
    private TextView statusBase;
    private TextView statusNow;
    private TextView statusPause;
    private TextView statusNote;
    private TextView statusMissing;
    private TextView introState;
    private TextView noteButton;
    private TextView appsButton;
    private LinearLayout appsCard;
    private String lastAppsKey;
    /** Cached "runs without battery limits" per package; recomputed at most every few seconds. */
    private final java.util.HashMap<String, Boolean> battCache = new java.util.HashMap<>();
    private long battCacheAt;
    private LinearLayout nowList;
    private String lastNowKey;
    private final TextView[] profileButtons = new TextView[4];
    private TextView log;
    private LinearLayout content;
    private String sTheme;
    private String sAccent;
    private String sIcons;

    private boolean night;
    private int cPage;
    private int cCard;
    private int cText;
    private int cMuted;
    private int cStroke;
    private int cCodeBg;
    private int cAccent;
    /** Text colour that stays readable on top of cAccent (white or near-black). */
    private int cAccentFg;
    private int cGood;
    private int cBad;

    /** Accent themes: name and the two shades (day, night). */
    private static final String[] ACCENT_NAMES = {
            "Синий", "Зелёный", "Фиолетовый", "Оранжевый", "Розовый", "Бирюзовый"};
    private static final int[] ACCENT_DAY = {
            0xFF0D84FF, 0xFF10B981, 0xFF8B5CF6, 0xFFF59E0B, 0xFFEC4899, 0xFF14B8A6};
    private static final int[] ACCENT_NIGHT = {
            0xFF4DA3FF, 0xFF34D399, 0xFFA78BFA, 0xFFFBBF24, 0xFFF472B6, 0xFF2DD4BF};

    /** Colour schemes of the whole screen. */
    private static final String[] THEMES = {
            "system", "light", "dark", "amoled", "glass", "frost"};
    private static final String[] THEME_NAMES = {
            "Как в системе", "Светлая", "Тёмная", "Чёрная (AMOLED)",
            "Жидкое стекло", "Замороженное стекло"};
    // единая сетка отступов (размер в пикселях, высчитывается в applyPalette)
    private int sGap;      // между элементами
    private int sCardPad;  // по горизонтали внутри карточки
    private int sCardPadV; // по вертикали внутри карточки
    private int sSectionTop; // над заголовком секции
    private int sBtnRadius;  // скругление кнопки
    private int sCardRadius; // скругление карточки
    private int sRowRadius;  // скругление строки приложения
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
        sTheme = Keeper.prefs(this).getString(Keeper.P_THEME, "system");
        sAccent = Keeper.prefs(this).getString(Keeper.P_ACCENT, "0");
        sIcons = Keeper.prefs(this).getString(Keeper.P_ICONS, "letter");
        applyPalette();

        ScrollView scroll = new ScrollView(this);
        if (!isGlass()) {
            scroll.setBackgroundColor(cPage);
        }
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        final int pad = dp(16);
        final int padBottom = dp(24);
        content.setPadding(pad, pad, pad, padBottom);
        // Inset the scroll viewport itself, not the content: otherwise the top inset scrolls away
        // and text slides under the status bar.
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            scroll.setPadding(0, top, 0, bottom);
            return insets;
        });
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.setBackgroundColor(cPage);
        decorateBackground(frame);
        frame.addView(scroll, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        applyStatusBarIcons();

        TextView title = new TextView(this);
        title.setText("A11y Keeper");
        title.setTextSize(24);
        title.setTextColor(cText);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(0, 0, 0, dp(6));
        content.addView(title);

        final boolean permNow = Keeper.hasPermission(this);
        boolean introOpen = Keeper.prefs(this).getBoolean("intro_open", !permNow);

        LinearLayout introHead = new LinearLayout(this);
        introHead.setOrientation(LinearLayout.HORIZONTAL);
        introHead.setGravity(Gravity.CENTER_VERTICAL);
        introHead.setPadding(sCardPad, dp(12), dp(10), dp(12));
        introHead.setBackground(ripple(cCard, sBtnRadius, cStroke,
                night ? 0x22FFFFFF : 0x11000000));
        LinearLayout.LayoutParams ihlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ihlp.topMargin = sGap;
        introHead.setLayoutParams(ihlp);

        LinearLayout headCol = new LinearLayout(this);
        headCol.setOrientation(LinearLayout.VERTICAL);
        headCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView headTitle = new TextView(this);
        headTitle.setText("Настройка и советы");
        headTitle.setTextSize(15);
        headTitle.setTextColor(cText);
        headTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        introState = new TextView(this);
        introState.setText(permNow ? "разрешение уже есть" : "нужно разрешение");
        introState.setTextSize(12);
        introState.setTextColor(permNow ? cGood : cBad);
        introState.setPadding(0, dp(2), 0, 0);
        headCol.addView(headTitle);
        headCol.addView(introState);
        introHead.addView(headCol);

        final TextView chev = new TextView(this);
        chev.setText(introOpen ? "▾" : "▸");
        chev.setTextSize(18);
        chev.setTextColor(cMuted);
        chev.setPadding(dp(10), 0, dp(4), 0);
        introHead.addView(chev);

        final LinearLayout introBody = new LinearLayout(this);
        introBody.setOrientation(LinearLayout.VERTICAL);

        TextView about = new TextView(this);
        about.setText("HyperOS выкидывает приложение из списка служб специальных возможностей "
                + "(при очистке памяти, ультра-энергосбережении и т.п.). Это приложение раз в несколько "
                + "секунд сверяет список с сохранённым и возвращает пропавшие службы.\n\n"
                + "Нужно одно разрешение. Проще всего выдать его командой в приложении ADB на телефоне:");
        about.setTextSize(14);
        about.setTextColor(cMuted);
        about.setPadding(0, dp(10), 0, dp(10));
        introBody.addView(about);

        final String cmd = "pm grant " + getPackageName() + " " + Keeper.PERM;
        TextView cmdView = new TextView(this);
        cmdView.setText(cmd);
        cmdView.setTextIsSelectable(true);
        cmdView.setTypeface(Typeface.MONOSPACE);
        cmdView.setTextSize(12);
        cmdView.setTextColor(cText);
        cmdView.setBackground(rounded(cCodeBg, dp(12), cStroke));
        cmdView.setPadding(dp(12), dp(12), dp(60), dp(12));
        android.widget.FrameLayout codeWrap = new android.widget.FrameLayout(this);
        codeWrap.addView(cmdView, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        android.widget.ImageView copy = new android.widget.ImageView(this);
        copy.setImageResource(R.drawable.ic_copy);
        copy.setColorFilter(cText);
        copy.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        copy.setPadding(dp(9), dp(9), dp(9), dp(9));
        copy.setContentDescription("Скопировать команду");
        copy.setBackground(ripple(night ? 0x1FFFFFFF : 0x14000000, dp(10), 0,
                night ? 0x33FFFFFF : 0x220D84FF));
        copy.setClickable(true);
        copy.setFocusable(true);
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("command", cmd));
            toast("Скопировано");
        });
        android.widget.FrameLayout.LayoutParams copyLp =
                new android.widget.FrameLayout.LayoutParams(dp(38), dp(38),
                        Gravity.END | Gravity.BOTTOM);
        copyLp.setMargins(0, 0, dp(6), dp(6));
        codeWrap.addView(copy, copyLp);
        LinearLayout.LayoutParams cwlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cwlp.topMargin = sGap;
        introBody.addView(codeWrap, cwlp);

        TextView dkmaHint = new TextView(this);
        dkmaHint.setText("HyperOS (MIUI) душит фон сильнее обычного Android: помогает закрепление "
                + "в недавних, автозапуск, «Без ограничений» в батарее и отключение оптимизаций MIUI. "
                + "На dontkillmyapp.com собраны шаги для Xiaomi и видно, насколько производитель "
                + "мешает фоновой работе.");
        dkmaHint.setTextSize(12);
        dkmaHint.setTextColor(cMuted);
        dkmaHint.setPadding(0, dp(12), 0, dp(6));
        introBody.addView(dkmaHint);
        addButtonTo(introBody, "Открыть dontkillmyapp.com", STYLE_NORMAL,
                v -> openUrl("https://dontkillmyapp.com/"));

        introBody.setVisibility(introOpen ? View.VISIBLE : View.GONE);
        introHead.setOnClickListener(v -> {
            boolean open = introBody.getVisibility() != View.VISIBLE;
            introBody.setVisibility(open ? View.VISIBLE : View.GONE);
            chev.setText(open ? "▾" : "▸");
            Keeper.prefs(this).edit().putBoolean("intro_open", open).apply();
        });
        content.addView(introHead);
        content.addView(introBody);

        LinearLayout statusCard = card();
        statusPerm = kv(statusCard, "Разрешение");
        statusRun = kv(statusCard, "Слежение");
        statusBase = kv(statusCard, "В наборе");
        statusNow = kv(statusCard, "Включено");
        statusPause = kv(statusCard, "Пауза");
        statusNote = kv(statusCard, "Уведомления");
        statusMissing = new TextView(this);
        statusMissing.setTextSize(13);
        statusMissing.setTextColor(cBad);
        statusMissing.setPadding(0, dp(6), 0, 0);
        statusMissing.setVisibility(View.GONE);
        statusCard.addView(statusMissing);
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
            saveActiveProfile();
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
        appsHint.setPadding(0, sGap, 0, dp(6));
        content.addView(appsHint);
        appsCard = new LinearLayout(this);
        appsCard.setOrientation(LinearLayout.VERTICAL);
        content.addView(appsCard);

        addSection("Уведомление");

        noteButton = addButton("", STYLE_NORMAL, v -> {
            boolean q = !Keeper.prefs(this).getBoolean(Keeper.P_QUIET, false);
            // commit(), not apply(): the choice must survive a service restart or a kill right after.
            boolean saved = Keeper.prefs(this).edit().putBoolean(Keeper.P_QUIET, q).commit();
            saveActiveProfile();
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
        noteAbout.setPadding(0, sGap, 0, 0);
        content.addView(noteAbout);

        addSection("Оформление");
        addButton("Тема оформления", STYLE_NORMAL, v -> chooseTheme());
        addButton("Цвет оформления", STYLE_NORMAL, v -> chooseAccent());
        addButton("Значки у приложений", STYLE_NORMAL, v -> chooseIcons());

        addSection("Профили");
        TextView profHint = new TextView(this);
        profHint.setText("Нажмите профиль — он выберется и запомнит текущие настройки. Дальше всё, что "
                + "меняете (тема, цвет, значки, уведомления, набор служб), сохраняется в нём само. "
                + "Другой профиль — другие настройки. Долгое нажатие — перезаписать или очистить.");
        profHint.setTextSize(12);
        profHint.setTextColor(cMuted);
        profHint.setPadding(0, 0, 0, dp(6));
        content.addView(profHint);
        for (int i = 1; i <= 3; i++) {
            final int n = i;
            TextView b = addButton("Профиль " + n, STYLE_NORMAL, v -> openProfile(n));
            b.setOnLongClickListener(v -> {
                profileMenu(n);
                return true;
            });
            profileButtons[i] = b;
        }

        addSection("Сейчас и журнал");

        LinearLayout infoCard = card();
        nowList = new LinearLayout(this);
        nowList.setOrientation(LinearLayout.VERTICAL);
        infoCard.addView(nowList);

        log = new TextView(this);
        log.setTextSize(12);
        log.setTextColor(cMuted);
        log.setTypeface(Typeface.MONOSPACE);
        log.setPadding(0, dp(10), 0, 0);
        infoCard.addView(log);
        content.addView(infoCard);

        // A recreation (theme, accent, profile) must not poke the service; only a fresh launch
        // after the app was killed needs it back.
        if (savedInstanceState == null
                && Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false)) {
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

    /** Draws the screen under the status bar, so its icons must follow the current theme. */
    private void applyStatusBarIcons() {
        try {
            getWindow().setStatusBarColor(0x00000000);
        } catch (Throwable ignored) {
        }
        boolean light = !night;
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsAppearance(
                        light ? android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0,
                        android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    light ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0);
        }
    }

    private void startService() {
        if (!Keeper.startWatch(this)) {
            toast("Не удалось запустить слежение — проверь разрешение");
        }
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
                    saveActiveProfile();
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

    /** Lets the user pick the colour scheme: system, light, dark, AMOLED or a glass finish. */
    private void chooseTheme() {
        int checked = 0;
        for (int i = 0; i < THEMES.length; i++) {
            if (THEMES[i].equals(sTheme)) {
                checked = i;
            }
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Тема оформления")
                .setSingleChoiceItems(THEME_NAMES, checked, (d, which) -> {
                    String pick = THEMES[which];
                    Keeper.prefs(this).edit().putString(Keeper.P_THEME, pick).apply();
                    sTheme = pick;
                    saveActiveProfile();
                    Keeper.log(this, "оформление: тема " + THEME_NAMES[which].toLowerCase(java.util.Locale.ROOT));
                    d.dismiss();
                    recreate();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** Picks the accent colour used by the main button and the app badges. */
    private void chooseAccent() {
        int checked = 0;
        try {
            checked = Integer.parseInt(sAccent);
        } catch (Throwable ignored) {
        }
        if (checked < 0 || checked >= ACCENT_NAMES.length) {
            checked = 0;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Цвет оформления")
                .setSingleChoiceItems(ACCENT_NAMES, checked, (d, which) -> {
                    Keeper.prefs(this).edit().putString(Keeper.P_ACCENT, String.valueOf(which)).apply();
                    sAccent = String.valueOf(which);
                    saveActiveProfile();
                    Keeper.log(this, "оформление: цвет " + ACCENT_NAMES[which].toLowerCase(java.util.Locale.ROOT));
                    d.dismiss();
                    recreate();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** Picks how each chosen app is marked in its row: a letter, a dot, or nothing. */
    private void chooseIcons() {
        final String[] values = {"letter", "dot", "none"};
        final String[] items = {"Буква приложения", "Цветная точка", "Без значков"};
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(sIcons)) {
                checked = i;
            }
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Значки у приложений")
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    Keeper.prefs(this).edit().putString(Keeper.P_ICONS, values[which]).apply();
                    sIcons = values[which];
                    saveActiveProfile();
                    d.dismiss();
                    recreate();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /**
     * Tapping a profile selects it: an empty slot adopts the current settings, a filled one applies
     * its settings. Every later change is written back into the selected profile automatically.
     * A long press opens the slot menu (overwrite or clear).
     */
    private void openProfile(int n) {
        int active = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
        if (active == n) {
            toast("Профиль " + n + " уже выбран");
            return;
        }
        String payload = Keeper.prefs(this).getString(Keeper.profileKey(n), null);
        String[] parts = Keeper.profileUnpack(payload);
        if (payload != null && !payload.isEmpty() && parts == null) {
            // A damaged/old-format slot: never overwrite it silently, ask first.
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Профиль " + n)
                    .setMessage("Сохранённые настройки профиля повреждены (старый формат). "
                            + "Применить их нельзя. Записать сюда текущие настройки?")
                    .setPositiveButton("Перезаписать", (d, which) -> {
                        Keeper.prefs(this).edit()
                                .putString(Keeper.profileKey(n), currentProfile())
                                .putInt(Keeper.P_ACTIVE_PROFILE, n)
                                .apply();
                        Keeper.log(this, "профиль " + n + ": повреждён и перезаписан");
                        refreshStatus();
                        toast("Профиль " + n + " выбран");
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
            return;
        }
        if (parts == null) {
            // Empty slot: adopt the current settings and select it.
            Keeper.prefs(this).edit()
                    .putString(Keeper.profileKey(n), currentProfile())
                    .putInt(Keeper.P_ACTIVE_PROFILE, n)
                    .apply();
            Keeper.log(this, "профиль " + n + ": выбран (сохранены текущие настройки)");
            refreshStatus();
            toast("Профиль " + n + " выбран");
            return;
        }
        // Filled slot: apply it right away, then keep saving changes into it.
        final String theme = parts[0];
        final String accent = parts[2];
        final String icons = parts[3];
        final boolean quiet = "1".equals(parts[1]);
        final Set<String> baseline = Keeper.split(parts[4]);
        sTheme = theme;
        sAccent = accent;
        sIcons = icons;
        Keeper.prefs(this).edit()
                .putString(Keeper.P_THEME, theme)
                .putString(Keeper.P_ACCENT, accent)
                .putString(Keeper.P_ICONS, icons)
                .putBoolean(Keeper.P_QUIET, quiet)
                .putString(Keeper.P_BASE, Keeper.join(baseline))
                .putInt(Keeper.P_ACTIVE_PROFILE, n)
                .apply();
        Keeper.log(this, "профиль " + n + ": выбран");
        // A different notification mode needs the running note rebuilt.
        if (Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false)) {
            startService();
        }
        toast("Профиль " + n + " выбран");
        recreate();
    }

    /** Keeps the selected profile in sync: any change of appearance or set is saved into it. */
    private void saveActiveProfile() {
        int n = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
        if (n < 1 || n > 3) {
            return;
        }
        Keeper.prefs(this).edit()
                .putString(Keeper.profileKey(n), currentProfile())
                .apply();
    }

    /** Long press on a profile: overwrite it with the current settings, or clear the slot. */
    private void profileMenu(final int n) {
        final String[] items = {"Перезаписать текущими настройками", "Очистить профиль"};
        new android.app.AlertDialog.Builder(this)
                .setTitle("Профиль " + n)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        Keeper.prefs(this).edit()
                                .putString(Keeper.profileKey(n), currentProfile())
                                .putInt(Keeper.P_ACTIVE_PROFILE, n)
                                .apply();
                        Keeper.log(this, "профиль " + n + ": перезаписан текущими настройками");
                        refreshStatus();
                        toast("Профиль " + n + " обновлён");
                    } else {
                        int active = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
                        android.content.SharedPreferences.Editor e = Keeper.prefs(this).edit()
                                .remove(Keeper.profileKey(n));
                        if (active == n) {
                            e.remove(Keeper.P_ACTIVE_PROFILE);
                        }
                        e.apply();
                        Keeper.log(this, "профиль " + n + ": очищен");
                        refreshStatus();
                        toast("Профиль " + n + " очищен");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** Packs the settings as they are now, for a profile slot. */
    private String currentProfile() {
        String theme = sTheme == null || sTheme.isEmpty() ? "system" : sTheme;
        String accent = sAccent == null || sAccent.isEmpty() ? "0" : sAccent;
        String icons = sIcons == null || sIcons.isEmpty() ? "letter" : sIcons;
        boolean quiet = Keeper.prefs(this).getBoolean(Keeper.P_QUIET, false);
        Set<String> baseline = Keeper.split(Keeper.prefs(this).getString(Keeper.P_BASE, null));
        return Keeper.profilePack(theme, quiet, accent, icons, baseline);
    }

    private String themeName(String theme) {
        for (int i = 0; i < THEMES.length; i++) {
            if (THEMES[i].equals(theme)) {
                return THEME_NAMES[i].toLowerCase(java.util.Locale.ROOT);
            }
        }
        return THEME_NAMES[0].toLowerCase(java.util.Locale.ROOT);
    }

    private String accentName(String accent) {
        int i = 0;
        try {
            i = Integer.parseInt(accent);
        } catch (Throwable ignored) {
        }
        return i >= 0 && i < ACCENT_NAMES.length ? ACCENT_NAMES[i] : ACCENT_NAMES[0];
    }

    /** Cached battery-optimisation state: querying every package on every 2 s tick was wasteful. */
    private boolean battCached(PowerManager power, String pkg) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - battCacheAt > 10000L) {
            battCache.clear();
            battCacheAt = now;
        }
        Boolean cached = battCache.get(pkg);
        if (cached == null) {
            boolean unlimited = false;
            try {
                unlimited = power != null && power.isIgnoringBatteryOptimizations(pkg);
            } catch (Throwable ignored) {
            }
            cached = unlimited;
            battCache.put(pkg, cached);
        }
        return cached;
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
        PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        // The signature carries the battery state too, so the rows refresh when it changes.
        StringBuilder sig = new StringBuilder(key);
        for (String pkg : pkgs) {
            sig.append(battCached(power, pkg) ? "|1" : "|0");
        }
        if (sig.toString().equals(lastAppsKey)) {
            return;
        }
        lastAppsKey = sig.toString();
        appsCard.removeAllViews();
        if (pkgs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Пока ничего не выбрано.");
            empty.setTextSize(13);
            empty.setTextColor(cMuted);
            empty.setPadding(0, sGap, 0, sGap);
            appsCard.addView(empty);
            return;
        }
        int index = 0;
        for (final String pkg : pkgs) {
            String label;
            boolean unlimited;
            try {
                label = String.valueOf(getPackageManager().getApplicationInfo(pkg, 0)
                        .loadLabel(getPackageManager()));
            } catch (Throwable t) {
                label = pkg;
            }
            unlimited = battCached(power, pkg);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(sCardPad, sCardPadV, dp(10), sCardPadV);
            row.setBackground(ripple(cCard, sRowRadius, cStroke,
                    night ? 0x22FFFFFF : 0x11000000));

            if ("letter".equals(sIcons)) {
                TextView badge = new TextView(this);
                badge.setText(initial(label));
                badge.setTextSize(15);
                badge.setTextColor(cAccentFg);
                badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(circle(cAccent));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(36), dp(36));
                blp.rightMargin = dp(12);
                row.addView(badge, blp);
            } else if ("dot".equals(sIcons)) {
                View dot = new View(this);
                dot.setBackground(circle(cAccent));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(10), dp(10));
                dlp.rightMargin = dp(14);
                row.addView(dot, dlp);
            }

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = new TextView(this);
            name.setText(label);
            name.setTextSize(15);
            name.setTextColor(cText);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            TextView sub = new TextView(this);
            sub.setText(unlimited ? "фон: без ограничений" : "фон: ограничен");
            sub.setTextSize(12);
            sub.setTextColor(unlimited ? cGood : cBad);
            sub.setPadding(0, dp(2), 0, 0);
            col.addView(name);
            col.addView(sub);
            row.addView(col);

            TextView chevron = new TextView(this);
            chevron.setText("›");
            chevron.setTextSize(18);
            chevron.setTextColor(cMuted);
            chevron.setGravity(Gravity.CENTER);
            chevron.setPadding(dp(6), 0, 0, 0);
            row.addView(chevron);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = index == 0 ? 0 : sGap;
            row.setLayoutParams(lp);
            row.setClickable(true);
            row.setFocusable(true);
            final String shown = label;
            row.setOnClickListener(v -> openAppActions(pkg, shown));
            appsCard.addView(row);
            index++;
        }
    }

    /** First letter of an app name, for the round badge in the apps card. */
    private String initial(String label) {
        String s = label == null ? "" : label.trim();
        if (s.isEmpty()) {
            return "?";
        }
        return s.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
    }

    private GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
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

    /** Opens a web page in whatever browser the phone has. */
    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            toast("Не получилось открыть ссылку");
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

    private static LinkedHashSet<String> canonicalAll(Set<String> ids) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String id : ids) {
            String c = canonicalId(id);
            if (c != null && !c.isEmpty()) {
                out.add(c);
            }
        }
        return out;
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

    /** One service in the "currently on" list: short name here, full component on tap. */
    private TextView serviceRow(String comp) {
        TextView row = new TextView(this);
        row.setText("· " + serviceLabel(comp));
        row.setTextSize(12);
        row.setTextColor(cText);
        row.setPadding(0, dp(4), 0, dp(4));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription("Показать полное имя службы");
        row.setOnClickListener(v -> showService(comp));
        return row;
    }

    /** App name and the service's class, short enough for one line: "Mika · MikaAccessibilityService". */
    private String serviceLabel(String comp) {
        String pkg = comp == null ? "" : comp;
        String cls = "";
        int slash = pkg.indexOf('/');
        if (slash > 0) {
            cls = pkg.substring(slash + 1);
            pkg = pkg.substring(0, slash);
        }
        int dot = cls.lastIndexOf('.');
        if (dot >= 0) {
            cls = cls.substring(dot + 1);
        }
        String app;
        try {
            app = String.valueOf(getPackageManager().getApplicationInfo(pkg, 0)
                    .loadLabel(getPackageManager()));
        } catch (Throwable t) {
            app = pkg;
        }
        return cls.isEmpty() ? app : app + " · " + cls;
    }

    private void showService(String comp) {
        final String full = comp == null ? "" : comp;
        TextView msg = new TextView(this);
        msg.setText(full);
        msg.setTextIsSelectable(true);
        msg.setTypeface(Typeface.MONOSPACE);
        msg.setTextSize(13);
        msg.setTextColor(cText);
        msg.setPadding(dp(20), dp(8), dp(20), dp(8));
        new android.app.AlertDialog.Builder(this)
                .setTitle("Служба")
                .setView(msg)
                .setPositiveButton("Скопировать", (d, which) -> {
                    ClipboardManager cm =
                            (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("service", full));
                    toast("Скопировано");
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void refreshStatus() {
        boolean perm = Keeper.hasPermission(this);
        Set<String> base = canonicalAll(Keeper.split(Keeper.prefs(this).getString(Keeper.P_BASE, null)));
        Set<String> now = canonicalAll(Keeper.split(Keeper.read(this)));
        LinkedHashSet<String> missing = new LinkedHashSet<>(base);
        missing.removeAll(now);

        long pauseUntil = Keeper.prefs(this).getLong(Keeper.P_PAUSE_UNTIL, 0L);
        long leftS = Math.max(0, (pauseUntil - System.currentTimeMillis()) / 1000);
        boolean running = Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false);

        boolean quiet = Keeper.prefs(this).getBoolean(Keeper.P_QUIET, false);
        android.app.NotificationManager nm =
                (android.app.NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        android.app.NotificationChannel ch =
                nm.getNotificationChannel(quiet ? Keeper.CH_QUIET : Keeper.CH_VISIBLE);
        boolean muted = !nm.areNotificationsEnabled()
                || (ch != null && ch.getImportance() == android.app.NotificationManager.IMPORTANCE_NONE);

        if (statusPerm != null) {
            value(statusPerm, perm ? "есть" : "нет", perm ? cGood : cBad);
            if (introState != null) {
                introState.setText(perm ? "разрешение уже есть" : "нужно разрешение");
                introState.setTextColor(perm ? cGood : cBad);
            }
            value(statusRun, running ? "включено" : "выключено", running ? cGood : cMuted);
            value(statusBase, String.valueOf(base.size()), cText);
            value(statusNow, String.valueOf(now.size()), cText);
            value(statusPause, leftS > 0 ? (leftS / 60) + " мин " + (leftS % 60) + " с" : "нет",
                    leftS > 0 ? cAccent : cMuted);
            value(statusNote, muted ? "выключены в системе" : "показываются", muted ? cBad : cText);
        }
        if (statusMissing != null) {
            if (missing.isEmpty()) {
                statusMissing.setVisibility(View.GONE);
            } else {
                StringBuilder sb = new StringBuilder("Не хватает: ");
                boolean first = true;
                for (String m : missing) {
                    if (!first) {
                        sb.append(", ");
                    }
                    first = false;
                    sb.append(serviceLabel(m));
                }
                statusMissing.setText(sb.toString());
                statusMissing.setVisibility(View.VISIBLE);
            }
        }
        if (noteButton != null) {
            noteButton.setText(quiet
                    ? "Уведомление: скрыто (тихий режим) — нажми, чтобы показывать"
                    : "Уведомление: показывается — нажми, чтобы скрыть");
            styleButton(noteButton, quiet ? STYLE_GOOD : STYLE_NORMAL);
        }

        int activeProfile = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
        for (int i = 1; i <= 3; i++) {
            TextView b = profileButtons[i];
            if (b == null) {
                continue;
            }
            String label = i == activeProfile ? "Профиль " + i + " · выбран" : "Профиль " + i;
            if (!label.contentEquals(b.getText())) {
                b.setText(label);
                styleButton(b, i == activeProfile ? STYLE_SELECTED : STYLE_NORMAL);
            }
        }
        if (nowList != null) {
            String nowKey = android.text.TextUtils.join("\n", now);
            if (!nowKey.equals(lastNowKey)) {
                lastNowKey = nowKey;
                nowList.removeAllViews();
                if (now.isEmpty()) {
                    TextView empty = new TextView(this);
                    empty.setText("(пусто)");
                    empty.setTextSize(12);
                    empty.setTextColor(cMuted);
                    nowList.addView(empty);
                }
                for (String comp : now) {
                    nowList.addView(serviceRow(comp));
                }
            }
        }

        String text = Keeper.logText(this);
        log.setText(text.isEmpty() ? "Событий пока нет." : text);
        rebuildApps();
    }

    /** Picks black or white text for a filled accent control, whichever is easier to read. */
    private static int onAccent(int color) {
        double r = ((color >> 16) & 0xFF) / 255.0;
        double g = ((color >> 8) & 0xFF) / 255.0;
        double b = (color & 0xFF) / 255.0;
        r = r <= 0.03928 ? r / 12.92 : Math.pow((r + 0.055) / 1.055, 2.4);
        g = g <= 0.03928 ? g / 12.92 : Math.pow((g + 0.055) / 1.055, 2.4);
        b = b <= 0.03928 ? b / 12.92 : Math.pow((b + 0.055) / 1.055, 2.4);
        double lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        double withWhite = 1.05 / (lum + 0.05);
        double withBlack = (lum + 0.05) / 0.05;
        // Keep the familiar white text unless it really fails and dark text does better.
        return (withWhite < 3.0 && withBlack > withWhite) ? 0xFF0B1020 : 0xFFFFFFFF;
    }

    /** One "label — value" line of the status card; returns the value view. */
    private TextView kv(LinearLayout parent, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(3), 0, dp(3));
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(13);
        l.setTextColor(cMuted);
        l.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.38f));
        TextView v = new TextView(this);
        v.setTextSize(14);
        v.setTextColor(cText);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setMaxLines(2);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.62f));
        row.addView(l);
        row.addView(v);
        parent.addView(row);
        return v;
    }

    private void value(TextView v, String text, int color) {
        v.setText(text);
        v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    private void applyPalette() {
        String t = sTheme == null ? "system" : sTheme;
        if ("dark".equals(t) || "amoled".equals(t) || "glass".equals(t)) {
            night = true;
        } else if ("light".equals(t) || "frost".equals(t)) {
            night = false;
        } else {
            night = (getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        }
        if ("amoled".equals(t)) {
            cPage = 0xFF000000;
            cCard = 0xFF0B0B0D;
            cText = 0xFFF5F5F5;
            cMuted = 0xFF9CA3AF;
            cStroke = 0xFF232327;
            cCodeBg = 0xFF111113;
            cGood = 0xFF6EE7B7;
            cBad = 0xFFFF8A80;
        } else if ("glass".equals(t)) {
            cPage = 0xFF0B1020;
            cCard = 0x59FFFFFF;
            cText = 0xFFFFFFFF;
            cMuted = 0xD9FFFFFF;
            cStroke = 0x80FFFFFF;
            cCodeBg = 0x33FFFFFF;
            cGood = 0xFF6EE7B7;
            cBad = 0xFFFF8A80;
        } else if ("frost".equals(t)) {
            cPage = 0xFFEAF0F8;
            cCard = 0xD9FFFFFF;
            cText = 0xFF0B1220;
            cMuted = 0xFF475569;
            cStroke = 0xFFFFFFFF;
            cCodeBg = 0xA6FFFFFF;
            cGood = 0xFF047857;
            cBad = 0xFFDC2626;
        } else if (night) {
            cPage = 0xFF0F1115;
            cCard = 0xFF1C1F26;
            cText = 0xFFF3F4F6;
            cMuted = 0xFFB0B6C0;
            cStroke = 0xFF343844;
            cCodeBg = 0xFF262A33;
            cGood = 0xFF6EE7B7;
            cBad = 0xFFFF8A80;
        } else {
            cPage = 0xFFF3F4F6;
            cCard = 0xFFFFFFFF;
            cText = 0xFF111827;
            cMuted = 0xFF4B5563;
            cStroke = 0xFFE5E7EB;
            cCodeBg = 0xFFF7F8FA;
            cGood = 0xFF047857;
            cBad = 0xFFDC2626;
        }
        int accent = 0;
        try {
            accent = Integer.parseInt(sAccent == null ? "0" : sAccent);
        } catch (Throwable ignored) {
        }
        if (accent < 0 || accent >= ACCENT_NAMES.length) {
            accent = 0;
        }
        cAccent = night ? ACCENT_NIGHT[accent] : ACCENT_DAY[accent];
        cAccentFg = onAccent(cAccent);
        sGap = dp(8);
        sCardPad = dp(16);
        sCardPadV = dp(12);
        sSectionTop = dp(16);
        sBtnRadius = dp(14);
        sCardRadius = isGlass() ? dp(20) : dp(16);
        sRowRadius = isGlass() ? dp(16) : dp(12);
    }

    private boolean isGlass() {
        return "glass".equals(sTheme) || "frost".equals(sTheme);
    }

    /**
     * Paints the soft gradient and the big blurred glows behind the content for the glass themes.
     * Every view here is decorative and never takes touches.
     */
    private void decorateBackground(android.widget.FrameLayout frame) {
        if (!isGlass()) {
            return;
        }
        boolean dark = "glass".equals(sTheme);
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable(
                        dark ? android.graphics.drawable.GradientDrawable.Orientation.TL_BR
                                : android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        dark ? new int[]{0xFF0B1020, 0xFF1A1240, 0xFF08222B}
                                : new int[]{0xFFEAF2FF, 0xFFF1E9FF, 0xFFE4F6F3});
        frame.setBackground(bg);
        glow(frame, dp(300), dp(210), -dp(70), -dp(60),
                dark ? 0x66A78BFA : 0x88A5B4FC);
        glow(frame, dp(260), dp(180), -dp(60), dp(200),
                dark ? 0x554DA3FF : 0x77FFFFFF);
        glow(frame, dp(320), dp(250), dp(120), -dp(90),
                dark ? 0x446EE7B7 : 0x66C4B5FD);
    }

    /** One soft round light, blurred on Android 12+ where the blur effect exists. */
    private void glow(android.widget.FrameLayout parent, int w, int h, int x, int y, int color) {
        View v = new View(this);
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        d.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        d.setGradientRadius(Math.max(w, h) / 2f);
        d.setColors(new int[]{color, color & 0x00FFFFFF});
        v.setBackground(d);
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                v.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                        dp(70), dp(70), android.graphics.Shader.TileMode.CLAMP));
            } catch (Throwable ignored) {
            }
        }
        v.setClickable(false);
        v.setFocusable(false);
        android.widget.FrameLayout.LayoutParams lp =
                new android.widget.FrameLayout.LayoutParams(w, h);
        lp.leftMargin = x;
        lp.topMargin = y;
        parent.addView(v, lp);
    }

    private void addSection(String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(13);
        t.setTextColor(cMuted);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(0, sSectionTop, 0, dp(4));
        content.addView(t);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(sCardPad, sCardPadV, sCardPad, sCardPadV);
        card.setBackground(rounded(cCard, sCardRadius, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = sGap;
        card.setLayoutParams(lp);
        return card;
    }

    private TextView addButton(String text, int style, View.OnClickListener listener) {
        return addButtonTo(content, text, style, listener);
    }

    private TextView addButtonTo(LinearLayout parent, String text, int style,
            View.OnClickListener listener) {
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
        lp.topMargin = sGap;
        b.setLayoutParams(lp);
        parent.addView(b);
        return b;
    }

    private void styleButton(TextView b, int style) {
        int bg;
        int fg;
        int stroke = 0;
        int ripple;
        if (style == STYLE_PRIMARY) {
            bg = cAccent;
            fg = cAccentFg;
            ripple = cAccentFg == 0xFFFFFFFF ? 0x33FFFFFF : 0x33000000;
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
        } else if (style == STYLE_SELECTED) {
            bg = (cAccent & 0x00FFFFFF) | 0x22000000;
            fg = cAccent;
            stroke = (cAccent & 0x00FFFFFF) | 0x55000000;
            ripple = (cAccent & 0x00FFFFFF) | 0x33000000;
        } else {
            bg = night ? 0xFF262A33 : 0xFFFFFFFF;
            fg = cText;
            stroke = cStroke;
            ripple = night ? 0x22FFFFFF : 0x220D84FF;
        }
        b.setBackground(ripple(bg, sBtnRadius, stroke, ripple));
        b.setTextColor(fg);
    }

    /** A rounded surface with a touch ripple, used by buttons and app rows. */
    private RippleDrawable ripple(int bg, int radius, int stroke, int rippleColor) {
        GradientDrawable shape = rounded(bg, radius, stroke);
        GradientDrawable mask = rounded(cPage, radius, 0);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), shape, mask);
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
