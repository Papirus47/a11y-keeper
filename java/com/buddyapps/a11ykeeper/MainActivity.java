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
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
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
    private TextView statusCounts;
    private android.widget.TextView restartButton;
    private android.widget.TextView soundButton;

    private String soundLabel() {
        return Keeper.prefs(this).getBoolean(Keeper.P_SOUND, true) ? "Звуки: вкл" : "Звуки: выкл";
    }
    private TextView introState;
    private android.widget.ImageView iconPerm;
    private android.widget.ImageView iconRun;
    private android.widget.ImageView iconNote;
    private android.widget.ImageView iconServices;
    private android.widget.ImageView iconApps;
    private TextView capPerm;
    private TextView capRun;
    private TextView capNote;
    private TextView capServices;
    private TextView capApps;
    private TextView checkPerm;
    private LinearLayout permBlock;
    private boolean introOpen;
    private android.widget.ImageView noteButton;
    private TextView runButton;
    private String lastLogText;
    private TextView appsButton;
    private TextView servicesButton;
    private LinearLayout appsCard;
    private LinearLayout servicesCard;
    private String lastServicesKey;
    private String lastAppsKey;
    /** Cached "runs without battery limits" per package; recomputed at most every few seconds. */
    private final java.util.HashMap<String, Boolean> battCache = new java.util.HashMap<>();
    private long battCacheAt;
    private LinearLayout nowList;
    private String lastNowKey;
    private android.widget.ScrollView scroll;
    private final TextView[] profileButtons = new TextView[4];
    private TextView log;
    private boolean logCompact = true;
    private LinearLayout content;
    private LinearLayout pageMain;
    private LinearLayout pageCode;
    private String sTheme;
    private String sStyle;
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

    /** Background schemes of the whole screen. */
    private static final String[] THEMES = {
            "system", "light", "dark", "amoled"};
    private static final String[] THEME_NAMES = {
            "Как в системе", "Светлая", "Тёмная", "Чёрная (AMOLED)"};
    /** Independent style layer applied over the background. */
    private static final String[] STYLES = {
            "solid", "glass", "frost", "neon"};
    private static final String[] STYLE_NAMES = {
            "Плотный", "Жидкое стекло", "Замороженное стекло", "Неон"};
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
        applyLauncherIcon();
        sTheme = Keeper.prefs(this).getString(Keeper.P_THEME, "system");
        sStyle = Keeper.prefs(this).getString(Keeper.P_STYLE, "");
        // Migration: older versions stored the glass finishes as themes.
        if (sStyle == null || sStyle.isEmpty()) {
            if ("glass".equals(sTheme) || "frost".equals(sTheme)) {
                sStyle = sTheme;
                sTheme = "system";
                Keeper.prefs(this).edit()
                        .putString(Keeper.P_THEME, sTheme)
                        .putString(Keeper.P_STYLE, sStyle)
                        .apply();
            } else {
                sStyle = "solid";
            }
        }
        sAccent = Keeper.prefs(this).getString(Keeper.P_ACCENT, "0");
        sIcons = Keeper.prefs(this).getString(Keeper.P_ICONS, "letter");
        applyPalette();

        setContentView(R.layout.activity_main);
        scroll = findViewById(R.id.scroll);
        content = findViewById(R.id.content);
        // Горизонтальные отступы — из разметки (сетка 16 dp), вертикальные — системные
        // вставки (статус-бар с вырезом, навигация/жесты снизу): содержимое не уезжает под них.
        final int pad = getResources().getDimensionPixelSize(R.dimen.screen_padding_horizontal);
        content.setPadding(pad, 0, pad, 0);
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
        android.widget.FrameLayout frame = findViewById(R.id.root);
        frame.setBackgroundColor(cPage);
        decorateBackground(frame);
        applyStatusBarIcons();

        TextView title = new TextView(this);
        title.setText("A11y Keeper");
        title.setTextAppearance(this, R.style.TextAppearance_A11yKeeper_DisplayLarge);
        title.setTextColor(cText);
        title.setPadding(0, 0, 0, dp(14));
        content.addView(title);
        buildTabRow();
        pageMain = new LinearLayout(this);
        pageMain.setOrientation(LinearLayout.VERTICAL);
        pageCode = new LinearLayout(this);
        pageCode.setOrientation(LinearLayout.VERTICAL);
        pageCode.setVisibility(View.GONE);
        content.addView(pageMain);
        content.addView(pageCode);
        buildCodeTab();

        final boolean permNow = Keeper.hasPermission(this);
        introOpen = Keeper.prefs(this).getBoolean("intro_open", !permNow);

        LinearLayout introHead = new LinearLayout(this);
        introHead.setOrientation(LinearLayout.HORIZONTAL);
        introHead.setGravity(Gravity.CENTER_VERTICAL);
        introHead.setPadding(sCardPad, dp(12), dp(10), dp(12));
        introHead.setBackground(ripple(cCard, sCardRadius, cStroke,
                night ? 0x22FFFFFF : 0x11000000));
        LinearLayout.LayoutParams ihlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ihlp.topMargin = sGap;
        introHead.setLayoutParams(ihlp);

        LinearLayout headCol = new LinearLayout(this);
        headCol.setOrientation(LinearLayout.VERTICAL);
        headCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout iconRow = new LinearLayout(this);
        iconRow.setOrientation(LinearLayout.HORIZONTAL);
        iconRow.setPadding(0, dp(2), 0, 0);
        iconServices = statusIcon(R.drawable.ic_services, "Службы");
        iconServices.setClickable(true);
        iconApps = statusIcon(R.drawable.ic_apps, "Приложения");
        iconApps.setClickable(true);
        iconRun = statusIcon(R.drawable.ic_eye, "Отслеживание");
        iconRun.setClickable(true);
        iconNote = statusIcon(R.drawable.ic_chat, "Уведомления");
        iconNote.setClickable(true);
        iconPerm = statusIcon(R.drawable.ic_perm, "Разрешение");
        iconPerm.setClickable(true);
        capServices = statusCap();
        capApps = statusCap();
        capRun = statusCap();
        capNote = statusCap();
        capPerm = statusCap();
        iconServices.setOnClickListener(v -> chooseServices());
        iconApps.setOnClickListener(v -> chooseApps());
        iconRun.setOnClickListener(v -> { if (runButton != null) runButton.performClick(); });
        iconNote.setOnClickListener(v -> { if (noteButton != null) noteButton.performClick(); });
        iconPerm.setOnClickListener(v -> {
            refreshStatus();
            toast(Keeper.hasPermission(this)
                    ? "Разрешение есть, запись работает"
                    : "Разрешения нет — вкладка «Код»");
        });
        iconRow.addView(statusCell(iconServices, capServices));
        iconRow.addView(statusCell(iconApps, capApps));
        iconRow.addView(statusCell(iconRun, capRun));
        iconRow.addView(statusCell(iconNote, capNote));
        iconRow.addView(statusCell(iconPerm, capPerm));
        headCol.addView(iconRow);
        showCaptions(introOpen);
        introHead.addView(headCol);

        final TextView chev = new TextView(this);
        chev.setText(introOpen ? "▲" : "▼");
        chev.setTextSize(13);
        chev.setTextColor(cMuted);
        chev.setGravity(Gravity.CENTER);
        chev.setMinWidth(dp(56));
        chev.setMinHeight(dp(24));
        chev.setPadding(dp(16), dp(2), dp(16), dp(2));
        chev.setBackground(ripple(night ? 0x22FFFFFF : 0x11000000, dp(10), cStroke, 0x22000000));
        chev.setContentDescription(introOpen ? "Свернуть" : "Развернуть");
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chevLp.gravity = Gravity.CENTER_HORIZONTAL;
        chevLp.topMargin = dp(3);
        chev.setLayoutParams(chevLp);
        headCol.addView(chev);

        final LinearLayout introBody = new LinearLayout(this);
        introBody.setOrientation(LinearLayout.VERTICAL);

        statusCounts = new TextView(this);
        statusCounts.setTextSize(13);
        statusCounts.setTextColor(cText);
        statusCounts.setPadding(0, dp(10), 0, 0);
        introBody.addView(statusCounts);

        statusMissing = new TextView(this);
        statusMissing.setTextSize(13);
        statusMissing.setTextColor(cBad);
        statusMissing.setPadding(0, dp(6), 0, 0);
        statusMissing.setVisibility(View.GONE);
        introBody.addView(statusMissing);

        restartButton = smallButton("Перезапустить службу", v -> restartMissing());
        restartButton.setVisibility(View.GONE);
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rbLp.topMargin = dp(8);
        introBody.addView(restartButton, rbLp);

        permBlock = new LinearLayout(this);
        permBlock.setOrientation(LinearLayout.VERTICAL);

        checkPerm = new TextView(this);
        checkPerm.setText("Проверить разрешение");
        checkPerm.setTextSize(14);
        checkPerm.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        checkPerm.setGravity(Gravity.CENTER);
        checkPerm.setMinHeight(dp(44));
        checkPerm.setPadding(dp(10), dp(10), dp(10), dp(10));
        checkPerm.setClickable(true);
        checkPerm.setFocusable(true);
        checkPerm.setOnClickListener(v -> {
            refreshStatus();
            if (!Keeper.hasPermission(this)) {
                toast("Разрешения пока нет");
                return;
            }
            String error = Keeper.write(this, Keeper.read(this));
            toast(error == null ? "Разрешение есть, запись работает" : "Не получилось: " + error);
            refreshStatus();
        });
        styleButton(checkPerm, STYLE_NORMAL);
        LinearLayout.LayoutParams cplp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cplp.topMargin = sGap;

        introBody.addView(permBlock, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView permAbout = new TextView(this);
        permAbout.setText("Нужно одно разрешение. Проще всего выдать его командой в приложении ADB на телефоне:");
        permAbout.setTextSize(14);
        permAbout.setTextColor(cMuted);
        permAbout.setPadding(0, dp(10), 0, dp(10));
        permBlock.addView(permAbout);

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
        permBlock.addView(codeWrap, cwlp);
        permBlock.addView(checkPerm, cplp);

        introBody.setVisibility(introOpen ? View.VISIBLE : View.GONE);
        introHead.setOnClickListener(v -> {
            introOpen = introBody.getVisibility() != View.VISIBLE;
            introBody.setVisibility(introOpen ? View.VISIBLE : View.GONE);
            chev.setText(introOpen ? "▲" : "▼");
            chev.setContentDescription(introOpen ? "Свернуть" : "Развернуть");
            Keeper.prefs(this).edit().putBoolean("intro_open", introOpen).apply();
            showCaptions(introOpen);
            refreshStatus();
        });
        pageMain.addView(introHead);
        chev.setOnClickListener(v -> introHead.performClick());
        pageMain.addView(introBody);

        addSection("Отслеживание");

        LinearLayout pickRow = new LinearLayout(this);
        pickRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pickLp.topMargin = sGap;
        pickRow.setLayoutParams(pickLp);
        appsButton = new TextView(this);
        appsButton.setText("Приложения…");
        appsButton.setTextSize(14);
        appsButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        appsButton.setGravity(Gravity.CENTER);
        appsButton.setMinHeight(dp(48));
        appsButton.setPadding(dp(10), dp(10), dp(10), dp(10));
        appsButton.setClickable(true);
        appsButton.setFocusable(true);
        appsButton.setOnClickListener(v -> chooseApps());
        styleButton(appsButton, STYLE_NORMAL);
        LinearLayout.LayoutParams halfLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        halfLp.rightMargin = sGap;
        pickRow.addView(appsButton, halfLp);

        TextView servicesBtn = new TextView(this);
        servicesButton = servicesBtn;
        servicesBtn.setText("Службы…");
        servicesBtn.setTextSize(14);
        servicesBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        servicesBtn.setGravity(Gravity.CENTER);
        servicesBtn.setMinHeight(dp(48));
        servicesBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        servicesBtn.setClickable(true);
        servicesBtn.setFocusable(true);
        servicesBtn.setOnClickListener(v -> chooseServices());
        styleButton(servicesBtn, STYLE_NORMAL);
        pickRow.addView(servicesBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        addButton("Пауза (до выключения экрана)", STYLE_NORMAL, v -> {
            // Ten minutes at most, but ends as soon as the screen goes off: the user is done editing.
            Keeper.prefs(this).edit()
                    .putLong(Keeper.P_PAUSE_UNTIL, System.currentTimeMillis() + 10 * 60 * 1000L).apply();
            Keeper.log(this, "пауза: не трогаю настройки");
            refreshStatus();
            toast("Пауза: не трогаю настройки, пока экран включён");
        });

        runButton = addButton("Остановить слежение", STYLE_DANGER, v -> {
            boolean on = Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false);
            if (on) {
                stopService(new Intent(this, KeeperService.class));
                Keeper.prefs(this).edit().putBoolean(Keeper.P_RUNNING, false).apply();
                toast("Слежение остановлено");
            } else {
                String base = Keeper.prefs(this).getString(Keeper.P_BASE, "");
                if (base == null || base.isEmpty()) {
                    toast("Сначала запомни набор служб");
                } else {
                    startService();
                    toast("Слежение включено");
                }
            }
            refreshStatus();
        });

        final TextView appsTitle = new TextView(this);
        appsTitle.setText("Приложения и службы");
        appsTitle.setTextSize(13);
        appsTitle.setTextColor(cMuted);
        appsTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        appsTitle.setPadding(0, sSectionTop, 0, dp(4));
        final TextView appsHint = new TextView(this);
        appsHint.setText("Нажми «Приложения…» или «Службы…», чтобы выбрать. Ниже — то, что уже "
                + "добавили: слева приложения, справа службы. Нажми на строку — откроются настройки "
                + "или полное имя.");
        appsHint.setTextSize(12);
        appsHint.setTextColor(cMuted);
        appsHint.setPadding(0, dp(2), 0, dp(4));
        final boolean hintOpen = Keeper.prefs(this).getBoolean("apps_hint_open", false);
        appsHint.setVisibility(hintOpen ? View.VISIBLE : View.GONE);
        appsTitle.setClickable(true);
        appsTitle.setFocusable(true);
        appsTitle.setContentDescription("Приложения и службы. Нажми для подсказки");
        appsTitle.setOnClickListener(v -> {
            boolean open = appsHint.getVisibility() != View.VISIBLE;
            appsHint.setVisibility(open ? View.VISIBLE : View.GONE);
            Keeper.prefs(this).edit().putBoolean("apps_hint_open", open).apply();
        });
        pageMain.addView(appsTitle);
        pageMain.addView(appsHint);
        pageMain.addView(pickRow);

        LinearLayout twoCol = new LinearLayout(this);
        twoCol.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tclp.topMargin = dp(2);
        pageMain.addView(twoCol, tclp);

        appsCard = new LinearLayout(this);
        appsCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        acLp.rightMargin = sGap;
        twoCol.addView(appsCard, acLp);

        servicesCard = new LinearLayout(this);
        servicesCard.setOrientation(LinearLayout.VERTICAL);
        twoCol.addView(servicesCard, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        addButton("Запомнить набор и начать работу", STYLE_PRIMARY, v -> {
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
            toast("Набор запомнен, работаю");
        });

        addSection("Уведомление");

        LinearLayout noteRow = new LinearLayout(this);
        noteRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams nrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nrLp.topMargin = sGap;
        pageMain.addView(noteRow, nrLp);

        noteButton = noteIconTile(R.drawable.ic_bell, "Уведомление");
        noteButton.setOnClickListener(v -> {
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
                    : q ? "Уведомление скрыто — службы продолжают работать"
                    : "Уведомление снова видно — службы работают");
        });
        // Long press opens the system channel settings instead of a second gear button.
        noteButton.setLongClickable(true);
        noteButton.setOnLongClickListener(v -> {
            openNoteSettings();
            return true;
        });
        noteButton.setContentDescription("Уведомление. Нажми — переключить тихий режим, "
                + "удерживай — настройки уведомлений");
        LinearLayout.LayoutParams halfNote = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        halfNote.rightMargin = sGap;
        noteRow.addView(noteButton, halfNote);

        soundButton = smallButton(soundLabel(), v -> {
            boolean on = !Keeper.prefs(this).getBoolean(Keeper.P_SOUND, true);
            Keeper.prefs(this).edit().putBoolean(Keeper.P_SOUND, on).apply();
            ((TextView) v).setText(soundLabel());
            Keeper.log(this, on ? "звуки: включены" : "звуки: выключены");
            toast(on ? "Короткие звуки включены" : "Короткие звуки выключены");
        });
        soundButton.setContentDescription("Звуки событий. Нажми, чтобы включить или выключить");
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        noteRow.addView(soundButton, sbLp);

        addSection("Оформление");
        TextView themeButton = new TextView(this);
        themeButton.setText("Оформление");
        themeButton.setTextSize(15);
        themeButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        themeButton.setGravity(Gravity.CENTER);
        themeButton.setMinHeight(dp(52));
        themeButton.setPadding(dp(12), dp(12), dp(12), dp(12));
        android.graphics.drawable.GradientDrawable themeDraw =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{cPage, cAccent});
        themeDraw.setCornerRadius(dp(14));
        themeDraw.setStroke(dp(1), cStroke);
        themeButton.setBackground(themeDraw);
        int mix = 0xFF000000
                | ((((cPage >> 16) & 0xFF) + ((cAccent >> 16) & 0xFF)) / 2) << 16
                | ((((cPage >> 8) & 0xFF) + ((cAccent >> 8) & 0xFF)) / 2) << 8
                | (((cPage & 0xFF) + (cAccent & 0xFF)) / 2);
        themeButton.setTextColor(onAccent(mix));
        themeButton.setClickable(true);
        themeButton.setFocusable(true);
        themeButton.setContentDescription("Оформление: фон, стиль, цвет");
        themeButton.setOnClickListener(v -> chooseAppearance());
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = sGap;
        pageMain.addView(themeButton, tlp);

        buildIconPicker();

        TextView profTitle = new TextView(this);
        profTitle.setText("Профили");
        profTitle.setTextSize(13);
        profTitle.setTextColor(cMuted);
        profTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        profTitle.setGravity(Gravity.CENTER);
        profTitle.setPadding(0, sSectionTop, 0, dp(4));
        profTitle.setClickable(true);
        profTitle.setFocusable(true);
        profTitle.setContentDescription("Профили. Нажми для подсказки");
        profTitle.setOnClickListener(v -> toast(sectionHelp("Профили")));
        pageMain.addView(profTitle, 0);
        boolean profOpen = Keeper.prefs(this).getBoolean("prof_hint_open", false);
        final TextView profHint = new TextView(this);
        profHint.setText("Нажмите профиль — он выберется и запомнит текущие настройки. Дальше всё, что "
                + "меняете (тема, цвет, уведомления, набор служб), сохраняется в нём само. "
                + "Другой профиль — другие настройки. Долгое нажатие — перезаписать или очистить.");
        profHint.setTextSize(12);
        profHint.setTextColor(cMuted);
        profHint.setPadding(0, dp(4), 0, 0);
        profHint.setVisibility(profOpen ? View.VISIBLE : View.GONE);
        final TextView profToggle = new TextView(this);
        profToggle.setText(profOpen ? "Подсказка ▾" : "Подсказка ▸");
        profToggle.setTextSize(12);
        profToggle.setTextColor(cMuted);
        profToggle.setGravity(Gravity.CENTER);
        profToggle.setPadding(0, dp(8), 0, 0);
        profToggle.setClickable(true);
        profToggle.setFocusable(true);
        profToggle.setOnClickListener(v -> {
            boolean open = profHint.getVisibility() != View.VISIBLE;
            profHint.setVisibility(open ? View.VISIBLE : View.GONE);
            profToggle.setText(open ? "Подсказка ▾" : "Подсказка ▸");
            Keeper.prefs(this).edit().putBoolean("prof_hint_open", open).apply();
            refreshStatus();
        });
        LinearLayout profileRow = new LinearLayout(this);
        profileRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.topMargin = dp(2);
        pageMain.addView(profileRow, 1, prlp);
        for (int i = 1; i <= 3; i++) {
            final int n = i;
            TextView b = new TextView(this);
            b.setText("Профиль " + n);
            b.setTextSize(15);
            b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            b.setGravity(Gravity.CENTER);
            b.setMinHeight(dp(48));
            b.setPadding(dp(4), dp(12), dp(4), dp(12));
            b.setClickable(true);
            b.setFocusable(true);
            b.setOnClickListener(v -> openProfile(n));
            b.setOnLongClickListener(v -> {
                profileMenu(n);
                return true;
            });
            styleButton(b, STYLE_NORMAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 3 ? sGap : 0;
            profileRow.addView(b, lp);
            profileButtons[i] = b;
        }
        pageMain.addView(profToggle, 2);
        pageMain.addView(profHint, 3);

        addSection("Сейчас и журнал");

        LinearLayout rateRow = new LinearLayout(this);
        rateRow.setOrientation(LinearLayout.HORIZONTAL);
        rateRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView rateHint = new TextView(this);
        rateHint.setTextSize(11);
        rateHint.setTextColor(cMuted);
        rateHint.setPadding(0, 0, 0, dp(6));
        rateHint.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updateRateHint(rateHint);
        rateRow.addView(rateHint);
        TextView rateButton = smallButton("Проверка…", v -> chooseRates(rateHint));
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rblp.leftMargin = sGap;
        rblp.bottomMargin = dp(6);
        rateRow.addView(rateButton, rblp);
        pageMain.addView(rateRow);

        LinearLayout infoCard = card();
        nowList = new LinearLayout(this);
        nowList.setOrientation(LinearLayout.VERTICAL);
        infoCard.addView(nowList);

        log = new TextView(this);
        log.setTextSize(12);
        log.setTextColor(cMuted);
        log.setTypeface(Typeface.MONOSPACE);
        log.setPadding(0, dp(10), 0, dp(12));
        log.setMaxLines(8);
        log.setEllipsize(android.text.TextUtils.TruncateAt.END);
        infoCard.addView(log);

        LinearLayout logRow = new LinearLayout(this);
        logRow.setOrientation(LinearLayout.HORIZONTAL);
        logRow.setPadding(0, dp(8), 0, 0);
        TextView logAll = smallButton("Вид: кратко", v -> {
            logCompact = !logCompact;
            ((TextView) v).setText(logCompact ? "Вид: кратко" : "Вид: весь");
            log.setMaxLines(logCompact ? 8 : 60);
            log.setEllipsize(logCompact ? android.text.TextUtils.TruncateAt.END : null);
            refreshStatus();
        });
        TextView logClear = smallButton("Очистить", v -> {
            Keeper.prefs(this).edit().putString(Keeper.P_LOG, "").apply();
            toast("Журнал очищен");
            refreshStatus();
        });
        logRow.addView(logAll);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.leftMargin = sGap;
        logRow.addView(logClear, llp);
        infoCard.addView(logRow);
        pageMain.addView(infoCard);

        // «Остановить слежение» moves to the very bottom: it is used rarely and must not sit
        // next to the everyday controls.
        pageMain.removeView(runButton);
        pageMain.addView(runButton);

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

        // Theme/accent/profile changes recreate the screen: keep the place the user was reading.
        if (savedInstanceState != null) {
            final int scrollY = savedInstanceState.getInt("scroll_y", 0);
            if (scrollY > 0 && scroll != null) {
                scroll.post(() -> scroll.scrollTo(0, scrollY));
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scroll != null) {
            outState.putInt("scroll_y", scroll.getScrollY());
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

    /** Число «Главное» / «Код»; выбор хранится до конца сессии. */
    private void buildTabRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(2), 0, dp(4));

        TextView main = tabButton("Главное");
        TextView code = tabButton("Код");
        final TextView[] tabs = {main, code};

        for (int i = 0; i < 2; i++) {
            final int which = i;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i == 0) {
                lp.rightMargin = sGap;
            }
            row.addView(tabs[i], lp);
            tabs[i].setOnClickListener(v -> {
                boolean toCode = which == 1;
                pageMain.setVisibility(toCode ? View.GONE : View.VISIBLE);
                pageCode.setVisibility(toCode ? View.VISIBLE : View.GONE);
                styleButton(tabs[0], toCode ? STYLE_NORMAL : STYLE_SELECTED);
                styleButton(tabs[1], toCode ? STYLE_SELECTED : STYLE_NORMAL);
            });
        }
        styleButton(main, STYLE_SELECTED);
        styleButton(code, STYLE_NORMAL);
        content.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private TextView tabButton(String text) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(40));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** Вкладка «Код»: разрешение, версия, репозиторий и длинные технические тексты. */
    private void buildCodeTab() {
        TextView head = new TextView(this);
        head.setText("Разрешение и команда ADB");
        head.setTextAppearance(this, R.style.TextAppearance_A11yKeeper_Section);
        head.setTextColor(cMuted);
        head.setPadding(0, sSectionTop, 0, dp(4));
        pageCode.addView(head);

        TextView permText = new TextView(this);
        permText.setText("Разрешение WRITE_SECURE_SETTINGS нельзя выдать обычным диалогом — "
                + "только через ADB (в том числе через приложение ADB на самом телефоне "
                + "по Wi-Fi отладке). Команда ниже выдаёт его:");
        permText.setTextSize(14);
        permText.setTextColor(cMuted);
        permText.setPadding(0, dp(4), 0, dp(8));
        pageCode.addView(permText);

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
        pageCode.addView(codeWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addButtonTo(pageCode, "Проверить разрешение", STYLE_NORMAL, v -> {
            refreshStatus();
            if (!Keeper.hasPermission(this)) {
                toast("Разрешения пока нет");
                return;
            }
            String error = Keeper.write(this, Keeper.read(this));
            toast(error == null ? "Разрешение есть, запись работает" : "Не получилось: " + error);
            refreshStatus();
        });

        addSectionTo(pageCode, "О приложении");
        LinearLayout info = card();
        String[] rows = {
                "Версия: " + versionName() + " (код " + versionCode() + ")",
                "Пакет: " + getPackageName(),
                "Минимальный Android: 8.0 (API 26), целевой: Android 16 (API 36)",
                "Сборка: без Gradle (aapt2 + d8 + apksigner)"};
        for (String r : rows) {
            TextView line = new TextView(this);
            line.setText(r);
            line.setTextSize(13);
            line.setTextColor(cText);
            line.setSingleLine(false);
            line.setPadding(0, dp(4), 0, dp(4));
            info.addView(line);
        }
        pageCode.addView(info);

        addButtonTo(pageCode, "Открыть репозиторий на GitHub", STYLE_NORMAL,
                v -> openUrl("https://github.com/Papirus47/a11y-keeper"));

        addSectionTo(pageCode, "HyperOS и фоновая работа");
        TextView hyper = new TextView(this);
        hyper.setText("HyperOS выкидывает приложение из списка служб специальных возможностей "
                + "(при очистке памяти, ультра-энергосбережении и т.п.). Это приложение "
                + "периодически сверяет список с сохранённым и возвращает пропавшие службы.\n\n"
                + "HyperOS (MIUI) душит фон сильнее обычного Android: помогает закрепление "
                + "в недавних, автозапуск, «Без ограничений» в батарее и отключение оптимизаций MIUI. "
                + "На dontkillmyapp.com собраны шаги для Xiaomi и видно, насколько производитель "
                + "мешает фоновой работе.");
        hyper.setTextSize(14);
        hyper.setTextColor(cMuted);
        hyper.setPadding(0, dp(2), 0, dp(8));
        pageCode.addView(hyper);
        addButtonTo(pageCode, "Открыть dontkillmyapp.com", STYLE_NORMAL,
                v -> openUrl("https://dontkillmyapp.com/"));
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private int versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Заголовок секции внутри произвольной вкладки. */
    private void addSectionTo(LinearLayout parent, String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextAppearance(this, R.style.TextAppearance_A11yKeeper_Section);
        t.setTextColor(cMuted);
        t.setPadding(0, sSectionTop, 0, dp(8));
        parent.addView(t);
    }

    /** Names of the ten launcher icons shown in «Оформление». */
    private static final String[] LAUNCHER_ICON_NAMES = {
            "Щит", "Глаз", "Замок", "Ключ", "Щит-весы", "Батарея", "Шестерёнка",
            "Колокол", "Пульс", "Сеть"};

    /**
     * Re-asserts which launcher alias is enabled. After an APK update Android resets component
     * enabled flags to the manifest defaults (alias 1), so the saved choice is applied again on
     * every launch — the icon stays until the app is opened once, then comes back.
     */
    private void applyLauncherIcon() {
        int chosen;
        try {
            chosen = Integer.parseInt(Keeper.prefs(this).getString(Keeper.P_LAUNCHER, "1"));
        } catch (Throwable t) {
            chosen = 1;
        }
        if (chosen < 1 || chosen > 10) {
            chosen = 1;
        }
        applyLauncherIcon(chosen);
    }

    private void applyLauncherIcon(int chosen) {
        PackageManager pm = getPackageManager();
        for (int i = 1; i <= 10; i++) {
            ComponentName alias = new ComponentName(this, getPackageName() + ".Launcher" + i);
            int state = (i == chosen)
                    ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            try {
                pm.setComponentEnabledSetting(alias, state,
                        PackageManager.DONT_KILL_APP);
            } catch (Throwable t) {
                Keeper.log(this, "иконка " + i + ": " + t.getMessage());
            }
        }
    }

    /**
     * One button showing the chosen launcher icon; tapping it opens a list of all ten,
     * where the user picks another one.
     */
    private void buildIconPicker() {
        TextView head = new TextView(this);
        head.setText("Иконки");
        head.setTextAppearance(this, R.style.TextAppearance_A11yKeeper_Section);
        head.setTextColor(cMuted);
        head.setPadding(0, sSectionTop, 0, dp(8));
        head.setClickable(true);
        head.setFocusable(true);
        head.setContentDescription("Иконки. Нажми для подсказки");
        head.setOnClickListener(v -> toast("Нажми на кнопку и выбери значок — он появится "
                + "в лаунчере. После обновления приложения значок остаётся."));
        pageMain.addView(head);

        int saved;
        try {
            saved = Integer.parseInt(Keeper.prefs(this).getString(Keeper.P_LAUNCHER, "1"));
        } catch (Throwable t) {
            saved = 1;
        }
        if (saved < 1 || saved > 10) {
            saved = 1;
        }

        final int chosen = saved;
        android.widget.ImageView button = new android.widget.ImageView(this);
        try {
            int fg = getResources().getIdentifier(
                    "ic_launcher_fg_" + chosen, "drawable", getPackageName());
            int bg = getResources().getIdentifier(
                    "icon_bg_" + chosen, "color", getPackageName());
            button.setImageResource(fg);
            button.setBackground(rounded(getResources().getColor(bg, getTheme()),
                    dp(16), cStroke));
        } catch (Throwable t) {
            button.setImageResource(android.R.drawable.sym_def_app_icon);
        }
        button.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setMinimumHeight(dp(64));
        button.setContentDescription("Иконка: " + LAUNCHER_ICON_NAMES[chosen - 1]
                + ". Нажми, чтобы выбрать другую");
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(v -> chooseLauncherIcon());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pageMain.addView(button, blp);
    }

    /** The list of all ten launcher icons; the chosen one is marked. */
    private void chooseLauncherIcon() {
        int saved;
        try {
            saved = Integer.parseInt(Keeper.prefs(this).getString(Keeper.P_LAUNCHER, "1"));
        } catch (Throwable t) {
            saved = 1;
        }
        if (saved < 1 || saved > 10) {
            saved = 1;
        }
        final int chosenNow = saved;

        android.widget.ListView list = new android.widget.ListView(this);
        list.setDivider(null);
        list.setAdapter(new android.widget.BaseAdapter() {
            @Override
            public int getCount() {
                return 10;
            }

            @Override
            public Object getItem(int position) {
                return position;
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                int n = position + 1;
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(4), dp(12), dp(4));
                row.setMinimumHeight(dp(56));
                android.widget.ImageView cell = new android.widget.ImageView(MainActivity.this);
                try {
                    int fg = getResources().getIdentifier(
                            "ic_launcher_fg_" + n, "drawable", getPackageName());
                    int bg = getResources().getIdentifier(
                            "icon_bg_" + n, "color", getPackageName());
                    cell.setImageResource(fg);
                    cell.setBackground(rounded(getResources().getColor(bg, getTheme()),
                            dp(12), n == chosenNow ? cAccent : 0));
                } catch (Throwable t) {
                    cell.setImageResource(android.R.drawable.sym_def_app_icon);
                }
                cell.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(40), dp(40));
                clp.rightMargin = dp(12);
                row.addView(cell, clp);
                TextView name = new TextView(MainActivity.this);
                name.setText((n == chosenNow ? "✓ " : "") + LAUNCHER_ICON_NAMES[position]);
                name.setTextSize(14);
                name.setTextColor(n == chosenNow ? cAccentFg : cText);
                row.addView(name, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                return row;
            }
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            int n = position + 1;
            Keeper.prefs(this).edit()
                    .putString(Keeper.P_LAUNCHER, String.valueOf(n)).apply();
            applyLauncherIcon(n);
            Keeper.log(this, "иконка: " + LAUNCHER_ICON_NAMES[position]);
            toast("Иконка: " + LAUNCHER_ICON_NAMES[position]);
            recreate();
        });
        new android.app.AlertDialog.Builder(this)
                .setTitle("Иконка приложения")
                .setView(list)
                .setNegativeButton("Отмена", null)
                .show();
    }


    /** The «Перезапустить службу» button: puts the services that dropped out back in. */
    private void restartMissing() {
        Set<String> base = Keeper.split(Keeper.prefs(this).getString(Keeper.P_BASE, null));
        if (base.isEmpty()) {
            toast("Набор служб ещё не сохранён");
            return;
        }
        if (!Keeper.hasPermission(this)) {
            toast("Нет разрешения WRITE_SECURE_SETTINGS");
            return;
        }
        LinkedHashSet<String> merged = new LinkedHashSet<>(Keeper.split(Keeper.read(this)));
        LinkedHashSet<String> missing = new LinkedHashSet<>(base);
        missing.removeAll(merged);
        merged.addAll(missing);
        if (missing.isEmpty()) {
            toast("Все службы уже на месте");
        } else {
            String error = Keeper.write(this, Keeper.join(merged));
            Keeper.log(this, error == null
                    ? "перезапустил: " + missing.size()
                    : "не смог перезапустить: " + error);
            toast(error == null ? "Вернул службы: " + missing.size()
                    : "Не получилось: " + error);
        }
        refreshStatus();
    }

    /** The «Проверка» line: the current poll intervals, in seconds. */
    private void updateRateHint(TextView rateHint) {
        long on = Keeper.rateOn(this) / 1000L;
        long off = Keeper.rateOff(this) / 1000L;
        rateHint.setText("Проверка: каждые " + on + " с при включённом экране, "
                + off + " с — в фоне. «↺» — когда службу возвращали в последний раз.");
    }

    /** Presets plus a manual entry for the two poll intervals (seconds). */
    private void chooseRates(TextView rateHint) {
        long on = Keeper.rateOn(this) / 1000L;
        long off = Keeper.rateOff(this) / 1000L;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));

        TextView presetHead = new TextView(this);
        presetHead.setText("Готовые наборы");
        presetHead.setTextSize(12);
        presetHead.setTextColor(cMuted);
        presetHead.setPadding(0, dp(4), 0, dp(6));
        box.addView(presetHead);

        final long[][] presets = {{15, 60}, {5, 30}, {30, 120}, {60, 300}};
        final String[] presetNames = {"Рекомендовано: 15 с экран / 60 с фон",
                "Быстрая: 5 с / 30 с", "Экономная: 30 с / 120 с", "Бережная: 60 с / 300 с"};
        for (int i = 0; i < presets.length; i++) {
            final int which = i;
            boolean selected = presets[i][0] == on && presets[i][1] == off;
            TextView row = new TextView(this);
            row.setText((selected ? "✓ " : "") + presetNames[i]);
            row.setTextSize(13);
            row.setTextColor(cText);
            row.setMinHeight(dp(40));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(4), dp(8), dp(4));
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(ripple(cCard, dp(10), cStroke,
                    night ? 0x22FFFFFF : 0x11000000));
            row.setOnClickListener(v -> applyRates(presets[which][0], presets[which][1], rateHint));
            box.addView(row);
        }

        TextView manualHead = new TextView(this);
        manualHead.setText("Свои цифры (секунды, от 5 до 900)");
        manualHead.setTextSize(12);
        manualHead.setTextColor(cMuted);
        manualHead.setPadding(0, dp(12), 0, dp(6));
        box.addView(manualHead);

        LinearLayout inputs = new LinearLayout(this);
        inputs.setOrientation(LinearLayout.HORIZONTAL);
        android.widget.EditText onEdit = new android.widget.EditText(this);
        onEdit.setSingleLine(true);
        onEdit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        onEdit.setHint("экран (" + on + ")");
        onEdit.setText(String.valueOf(on));
        android.widget.EditText offEdit = new android.widget.EditText(this);
        offEdit.setSingleLine(true);
        offEdit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        offEdit.setHint("фон (" + off + ")");
        offEdit.setText(String.valueOf(off));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.rightMargin = sGap;
        inputs.addView(onEdit, ilp);
        inputs.addView(offEdit, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(inputs);

        new android.app.AlertDialog.Builder(this)
                .setTitle("Частота проверки")
                .setView(box)
                .setPositiveButton("Сохранить", (d, which) -> {
                    long newOn = parseRate(onEdit.getText().toString(), on);
                    long newOff = parseRate(offEdit.getText().toString(), off);
                    applyRates(newOn, newOff, rateHint);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private long parseRate(String text, long fallback) {
        try {
            return Math.min(900L, Math.max(5L, Long.parseLong(text.trim())));
        } catch (Throwable t) {
            return fallback;
        }
    }

    /** Saves the two intervals, restarts the watch and refreshes the hint line. */
    private void applyRates(long onSec, long offSec, TextView rateHint) {
        Keeper.prefs(this).edit()
                .putLong(Keeper.P_RATE_ON, onSec * 1000L)
                .putLong(Keeper.P_RATE_OFF, offSec * 1000L)
                .apply();
        Keeper.log(this, "проверка: " + onSec + " с экран, " + offSec + " с фон");
        if (Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false)) {
            startService();
        }
        updateRateHint(rateHint);
        refreshStatus();
        toast("Проверка: " + onSec + " с экран, " + offSec + " с фон");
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
        // The services already in the saved set go to the top of the list.
        final List<String> ids = new ArrayList<>(found.keySet());
        final Set<String> savedBase = Keeper.split(
                Keeper.prefs(this).getString(Keeper.P_BASE, null));
        ids.sort((a, b) -> {
            boolean ca = savedBase.contains(a);
            boolean cb = savedBase.contains(b);
            if (ca != cb) {
                return ca ? -1 : 1;
            }
            return found.get(a).compareToIgnoreCase(found.get(b));
        });
        final Map<String, Integer> seen = new HashMap<>();
        for (String id : ids) {
            String name = found.get(id);
            Integer n = seen.get(name);
            seen.put(name, n == null ? 1 : n + 1);
        }
        final String[] labels = new String[ids.size()];
        final boolean[] checked = new boolean[ids.size()];
        final Set<String> base = savedBase;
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
        // The apps already chosen go to the top of the list.
        final Set<String> chosen = Keeper.split(Keeper.prefs(this).getString(Keeper.P_APPS, null));
        all.sort((a, b) -> {
            boolean ca = chosen.contains(a);
            boolean cb = chosen.contains(b);
            if (ca != cb) {
                return ca ? -1 : 1;
            }
            return found.get(a).compareToIgnoreCase(found.get(b));
        });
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
                String pkg = visible.get(position);
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(4), dp(2), 0, dp(2));
                row.setMinimumHeight(dp(48));
                android.widget.ImageView icon = new android.widget.ImageView(MainActivity.this);
                try {
                    icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
                } catch (Throwable t) {
                    icon.setImageResource(android.R.drawable.sym_def_app_icon);
                }
                icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(30), dp(30));
                ilp.rightMargin = dp(10);
                row.addView(icon, ilp);
                android.widget.CheckedTextView tv = (android.widget.CheckedTextView)
                        getLayoutInflater().inflate(
                                android.R.layout.simple_list_item_multiple_choice, parent, false);
                tv.setText(found.get(pkg));
                tv.setChecked(Boolean.TRUE.equals(state.get(pkg)));
                row.addView(tv, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                return row;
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

    /**
     * One dialog, two columns: backgrounds on the left, button/accent colours on the right.
     * Picking either one applies it, saves it into the active profile and rebuilds the screen
     * (the scroll position is restored by onSaveInstanceState).
     */
    private void chooseAppearance() {
        int themeChecked = 0;
        for (int i = 0; i < THEMES.length; i++) {
            if (THEMES[i].equals(sTheme)) {
                themeChecked = i;
            }
        }
        int styleChecked = 0;
        for (int i = 0; i < STYLES.length; i++) {
            if (STYLES[i].equals(sStyle)) {
                styleChecked = i;
            }
        }
        int accentChecked = 0;
        try {
            accentChecked = Integer.parseInt(sAccent);
        } catch (Throwable ignored) {
        }
        if (accentChecked < 0 || accentChecked >= ACCENT_NAMES.length) {
            accentChecked = 0;
        }

        final android.app.AlertDialog[] holder = new android.app.AlertDialog[1];

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(8));

        LinearLayout backgrounds = new LinearLayout(this);
        backgrounds.setOrientation(LinearLayout.VERTICAL);

        // Block 1: the background, one of four.
        TextView bgHead = blockHead("ФОН", 0);
        backgrounds.addView(bgHead);
        for (int i = 0; i < THEMES.length; i++) {
            final int which = i;
            boolean selected = i == themeChecked;
            TextView row = new TextView(this);
            row.setText((selected ? "✓ " : "") + THEME_NAMES[i]);
            row.setTextSize(13);
            row.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            row.setTextColor(selected ? cAccentFg : cText);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(dp(40));
            row.setPadding(dp(10), dp(6), dp(10), dp(6));
            row.setClickable(true);
            row.setFocusable(true);
            if (selected) {
                row.setBackground(rounded(cAccent, dp(10), 0));
            } else {
                row.setBackground(ripple(cCard, dp(10), cStroke,
                        night ? 0x22FFFFFF : 0x11000000));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = i == 0 ? 0 : dp(6);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                String pick = THEMES[which];
                Keeper.prefs(this).edit().putString(Keeper.P_THEME, pick).apply();
                sTheme = pick;
                saveActiveProfile();
                Keeper.log(this, "оформление: тема "
                        + THEME_NAMES[which].toLowerCase(java.util.Locale.ROOT));
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                recreate();
            });
            backgrounds.addView(row);
        }

        // Block 2: the style layer, one of four (glass finishes and the neon press effect).
        backgrounds.addView(blockHead("СТИЛИ", dp(14)));
        for (int i = 0; i < STYLES.length; i++) {
            final int which = i;
            boolean selected = i == styleChecked;
            TextView row = new TextView(this);
            row.setText((selected ? "✓ " : "") + STYLE_NAMES[i]);
            row.setTextSize(13);
            row.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            row.setTextColor(selected ? cAccentFg : cText);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(dp(40));
            row.setPadding(dp(10), dp(6), dp(10), dp(6));
            row.setClickable(true);
            row.setFocusable(true);
            if (selected) {
                row.setBackground(rounded(cAccent, dp(10), 0));
            } else {
                row.setBackground(ripple(cCard, dp(10), cStroke,
                        night ? 0x22FFFFFF : 0x11000000));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = i == 0 ? 0 : dp(6);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                String pick = STYLES[which];
                Keeper.prefs(this).edit().putString(Keeper.P_STYLE, pick).apply();
                sStyle = pick;
                saveActiveProfile();
                Keeper.log(this, "оформление: стиль "
                        + STYLE_NAMES[which].toLowerCase(java.util.Locale.ROOT));
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                recreate();
            });
            backgrounds.addView(row);
        }

        LinearLayout colors = new LinearLayout(this);
        colors.setOrientation(LinearLayout.VERTICAL);
        TextView colorHead = new TextView(this);
        colorHead.setText("ЦВЕТА");
        colorHead.setTextSize(10);
        colorHead.setLetterSpacing(0.08f);
        colorHead.setTextColor(cMuted);
        colorHead.setPadding(dp(4), dp(4), dp(4), dp(8));
        colors.addView(colorHead);

        for (int i = 0; i < ACCENT_NAMES.length; i++) {
            final int which = i;
            boolean selected = i == accentChecked;
            int accentColor = night ? ACCENT_NIGHT[i] : ACCENT_DAY[i];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(6), dp(10), dp(6));
            if (selected) {
                row.setBackground(rounded(0x00000000, dp(10), cAccent));
            } else {
                row.setBackground(ripple(cCard, dp(10), cStroke,
                        night ? 0x22FFFFFF : 0x11000000));
            }
            View swatch = new View(this);
            swatch.setBackground(circle(accentColor));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(18), dp(18));
            slp.rightMargin = dp(8);
            row.addView(swatch, slp);
            TextView name = new TextView(this);
            name.setText((selected ? "✓ " : "") + ACCENT_NAMES[i]);
            name.setTextSize(13);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            name.setTextColor(cText);
            name.setSingleLine(true);
            row.addView(name, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(6);
            row.setLayoutParams(lp);
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                Keeper.prefs(this).edit().putString(Keeper.P_ACCENT, String.valueOf(which)).apply();
                sAccent = String.valueOf(which);
                saveActiveProfile();
                Keeper.log(this, "оформление: цвет "
                        + ACCENT_NAMES[which].toLowerCase(java.util.Locale.ROOT));
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                recreate();
            });
            colors.addView(row);
        }

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.rightMargin = dp(10);
        root.addView(backgrounds, colLp);
        root.addView(colors, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Profiles moved into this dialog: three buttons, each with a summary of what it holds.
        colors.addView(blockHead("ПРОФИЛИ", dp(14)));
        int activeProfile = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
        for (int i = 1; i <= 3; i++) {
            final int n = i;
            boolean selected = n == activeProfile;
            TextView row = new TextView(this);
            row.setText((selected ? "✓ " : "") + "Профиль " + n);
            row.setTextSize(13);
            row.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            row.setTextColor(selected ? cAccentFg : cText);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(dp(40));
            row.setPadding(dp(10), dp(6), dp(10), dp(6));
            row.setClickable(true);
            row.setFocusable(true);
            if (selected) {
                row.setBackground(rounded(cAccent, dp(10), 0));
            } else {
                row.setBackground(ripple(cCard, dp(10), cStroke,
                        night ? 0x22FFFFFF : 0x11000000));
            }
            row.setOnClickListener(v -> {
                toast(profileSummary(n), true);
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                openProfile(n);
            });
            colors.addView(row);
        }

        android.widget.ScrollView box = new android.widget.ScrollView(this);
        box.addView(root);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setTitle("Оформление")
                .setView(box)
                .setNegativeButton("Закрыть", null)
                .create();
        holder[0] = dialog;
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
        String theme = parts[0];
        String style = parts[5];
        if (("glass".equals(theme) || "frost".equals(theme)) && "solid".equals(style)) {
            // Old profile: the finish was stored as the theme.
            style = theme;
            theme = "system";
        }
        final String accent = parts[2];
        final String icons = parts[3];
        final boolean quiet = "1".equals(parts[1]);
        final Set<String> baseline = Keeper.split(parts[4]);
        sTheme = theme;
        sStyle = style;
        sAccent = accent;
        sIcons = icons;
        Keeper.prefs(this).edit()
                .putString(Keeper.P_THEME, theme)
                .putString(Keeper.P_STYLE, style)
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
        String style = sStyle == null || sStyle.isEmpty() ? "solid" : sStyle;
        String accent = sAccent == null || sAccent.isEmpty() ? "0" : sAccent;
        String icons = sIcons == null || sIcons.isEmpty() ? "letter" : sIcons;
        boolean quiet = Keeper.prefs(this).getBoolean(Keeper.P_QUIET, false);
        Set<String> baseline = Keeper.split(Keeper.prefs(this).getString(Keeper.P_BASE, null));
        return Keeper.profilePack(theme, style, quiet, accent, icons, baseline);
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
                    ? "Приложения…"
                    : "Приложения… (" + pkgs.size() + ")");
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
            String label0;
            try {
                label0 = String.valueOf(getPackageManager().getApplicationInfo(pkg, 0)
                        .loadLabel(getPackageManager()));
            } catch (Throwable t) {
                label0 = pkg;
            }
            final String label = label0;
            final boolean unlimited = battCached(power, pkg);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(8), dp(8));
            row.setBackground(ripple(cCard, sRowRadius, cStroke,
                    night ? 0x22FFFFFF : 0x11000000));

            android.widget.ImageView icon = new android.widget.ImageView(this);
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
            } catch (Throwable t) {
                icon.setImageResource(android.R.drawable.sym_def_app_icon);
            }
            icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            icon.setClickable(true);
            icon.setFocusable(true);
            icon.setContentDescription("Открыть " + label);
            icon.setOnClickListener(v -> {
                try {
                    startActivity(getPackageManager().getLaunchIntentForPackage(pkg));
                } catch (Throwable t) {
                    toast("Не открылось: " + label);
                }
            });
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(38), dp(38));
            ilp.rightMargin = dp(10);
            row.addView(icon, ilp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = new TextView(this);
            name.setText(label);
            name.setTextSize(13);
            name.setTextColor(cText);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView sub = new TextView(this);
            sub.setText(unlimited ? "без ограничений" : "ограничен");
            sub.setTextSize(11);
            sub.setTextColor(unlimited ? cGood : cBad);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setPadding(0, dp(1), 0, 0);
            col.addView(name);
            col.addView(sub);
            row.addView(col);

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

    /** Right column of the "Приложения и службы" row: the services saved in the set. */
    private void rebuildServices() {
        if (servicesCard == null) {
            return;
        }
        String base = Keeper.prefs(this).getString(Keeper.P_BASE, "");
        Set<String> chosen = Keeper.split(base);
        if (servicesButton != null) {
            servicesButton.setText(chosen.isEmpty()
                    ? "Службы…"
                    : "Службы… (" + chosen.size() + ")");
        }
        Set<String> now = canonicalAll(Keeper.split(Keeper.read(this)));
        String key = base + "|" + Keeper.join(now);
        if (key.equals(lastServicesKey)) {
            return;
        }
        lastServicesKey = key;
        servicesCard.removeAllViews();
        if (chosen.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Набор ещё не сохранён.");
            empty.setTextSize(12);
            empty.setTextColor(cMuted);
            empty.setPadding(0, dp(4), 0, dp(4));
            servicesCard.addView(empty);
            return;
        }
        int index = 0;
        for (final String comp : chosen) {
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
            boolean present = now.contains(canonicalId(comp));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(8), dp(8));
            row.setBackground(ripple(cCard, sRowRadius, cStroke,
                    night ? 0x22FFFFFF : 0x11000000));

            android.widget.ImageView icon = new android.widget.ImageView(this);
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
            } catch (Throwable t) {
                icon.setImageResource(android.R.drawable.sym_def_app_icon);
            }
            icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            icon.setClickable(true);
            icon.setFocusable(true);
            icon.setContentDescription("Открыть " + app);
            final String appName = app;
            final String appPkg = pkg;
            icon.setOnClickListener(v -> {
                try {
                    startActivity(getPackageManager().getLaunchIntentForPackage(appPkg));
                } catch (Throwable t) {
                    toast("Не открылось: " + appName);
                }
            });
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(38), dp(38));
            ilp.rightMargin = dp(10);
            row.addView(icon, ilp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = new TextView(this);
            name.setText(app);
            name.setTextSize(12);
            name.setTextColor(present ? cText : cBad);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView sub = new TextView(this);
            sub.setText(present ? cls : "пропала из списка");
            sub.setTextSize(10);
            sub.setTextColor(present ? cMuted : cBad);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setPadding(0, dp(1), 0, 0);
            col.addView(name);
            col.addView(sub);
            row.addView(col);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = index == 0 ? 0 : sGap;
            row.setLayoutParams(lp);
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription("Показать полное имя службы");
            row.setOnClickListener(v -> showService(comp));
            servicesCard.addView(row);
            index++;
        }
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

    /** One service in the "currently on" list: icon, short name, and when it was last restored. */
    private View serviceRow(String comp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription("Показать полное имя службы");
        row.setOnClickListener(v -> showService(comp));

        String pkg = comp == null ? "" : comp;
        int slash = pkg.indexOf('/');
        if (slash > 0) {
            pkg = pkg.substring(0, slash);
        }
        android.widget.ImageView icon = new android.widget.ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
        } catch (Throwable t) {
            icon.setImageResource(android.R.drawable.sym_def_app_icon);
        }
        icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(24), dp(24));
        ilp.rightMargin = dp(10);
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = new TextView(this);
        name.setText(serviceLabel(comp));
        name.setTextSize(12);
        name.setTextColor(cText);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView last = new TextView(this);
        String when = Keeper.lastRestored(this, comp);
        last.setText("↺ " + (when.isEmpty() ? "—" : when));
        last.setTextSize(10);
        last.setTextColor(cMuted);
        last.setPadding(0, dp(1), 0, 0);
        last.setContentDescription(when.isEmpty()
                ? "Ещё не возвращалась" : "Последний возврат в " + when);
        col.addView(name);
        col.addView(last);
        row.addView(col);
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

        Set<String> appsSet = Keeper.split(Keeper.prefs(this).getString(Keeper.P_APPS, ""));
        int appsCount = appsSet.size();
        PowerManager pow = (PowerManager) getSystemService(Context.POWER_SERVICE);
        boolean appsLimited = false;
        for (String pkg : appsSet) {
            if (!battCached(pow, pkg)) {
                appsLimited = true;
                break;
            }
        }
        boolean servicesLost = !missing.isEmpty();

        setCap(capPerm, "разрешение", perm ? "есть" : "нет", perm ? cGood : cBad);
        setCap(capRun, "слежение", running ? "вкл" : "выкл", running ? cGood : cMuted);
        // Inverted on purpose: a hidden notification is the good state here.
        setCap(capNote, "уведомления", muted ? "выкл" : "вкл", muted ? cGood : cBad);
        setCap(capServices, "службы", String.valueOf(now.size()),
                servicesLost ? cBad : (now.isEmpty() ? cMuted : cGood));
        setCap(capApps, "приложения", String.valueOf(appsCount),
                appsCount == 0 ? cMuted : (appsLimited ? cBad : cGood));

        if (iconPerm != null) {
            iconPerm.setColorFilter(perm ? cGood : cBad);
            iconPerm.setContentDescription("Разрешение: " + (perm ? "есть" : "нет"));
            iconRun.setColorFilter(running ? cGood : cMuted);
            iconRun.setContentDescription("Слежение: " + (running ? "включено" : "выключено"));
            iconNote.setColorFilter(muted ? cGood : cBad);
            iconNote.setContentDescription(muted
                    ? "Уведомления выключены — это хорошо"
                    : "Уведомления включены и висят постоянно");
            iconServices.setColorFilter(servicesLost ? cBad : (now.isEmpty() ? cMuted : cGood));
            iconServices.setContentDescription(servicesLost
                    ? "Службы: не хватает " + missing.size()
                    : "Службы: все " + now.size() + " на месте");
            iconApps.setColorFilter(appsCount == 0 ? cMuted : (appsLimited ? cBad : cGood));
            iconApps.setContentDescription(appsCount == 0
                    ? "Приложения не выбраны"
                    : appsLimited
                    ? "Приложения: " + appsCount + ", есть с ограничением батареи"
                    : "Приложения: " + appsCount + ", все без ограничений");
        }
        if (checkPerm != null) {
            checkPerm.setVisibility(perm ? View.GONE : View.VISIBLE);
        }
        if (permBlock != null) {
            // With the permission granted this whole block (text, command, button) is not needed.
            permBlock.setVisibility(perm ? View.GONE : View.VISIBLE);
        }
        if (statusCounts != null) {
            // The icons above already carry the counts; the line stays only for the pause.
            if (leftS > 0) {
                statusCounts.setText("пауза " + (leftS / 60) + " мин " + (leftS % 60) + " с");
                statusCounts.setVisibility(View.VISIBLE);
            } else {
                statusCounts.setVisibility(View.GONE);
            }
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
        if (restartButton != null) {
            restartButton.setVisibility(missing.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (noteButton != null) {
            noteButton.setImageResource(quiet ? R.drawable.ic_bell_off : R.drawable.ic_bell);
            noteButton.setColorFilter(quiet ? cGood : cBad);
            noteButton.setContentDescription(quiet ? "Уведомление выключено" : "Уведомление включено");
        }
        if (runButton != null) {
            String want = running ? "Остановить слежение" : "Включить слежение";
            if (!want.contentEquals(runButton.getText())) {
                runButton.setText(want);
                styleButton(runButton, running ? STYLE_DANGER : STYLE_GOOD);
            }
        }

        int activeProfile = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
        for (int i = 1; i <= 3; i++) {
            TextView b = profileButtons[i];
            if (b == null) {
                continue;
            }
            String label = i == activeProfile ? "✓ Профиль " + i : "Профиль " + i;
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
        String shown = text.isEmpty() ? "Событий пока нет." : text;
        if (!shown.equals(lastLogText)) {
            lastLogText = shown;
            log.setText(shown);
            log.setAlpha(0f);
            log.animate().alpha(1f).setDuration(220).start();
        }
        rebuildApps();
        rebuildServices();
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
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.36f));
        TextView v = new TextView(this);
        v.setTextSize(14);
        v.setTextColor(cText);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setMaxLines(2);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.64f));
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
        String style = sStyle == null ? "solid" : sStyle;
        if ("dark".equals(t) || "amoled".equals(t) || "glass".equals(style)) {
            night = true;
        } else if ("light".equals(t) || "frost".equals(style)) {
            night = false;
        } else {
            night = (getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        }
        // Базовая палитра из ресурсов (светлая / тёмная сторона). Кастомные стили
        // (стекло, мороз, AMOLED) перекрашивают её ниже своими значениями.
        Resources res = getResources();
        cPage = night ? res.getColor(R.color.surface_dark, getTheme())
                : res.getColor(R.color.surface_light, getTheme());
        cCard = night ? res.getColor(R.color.surface_container_dark, getTheme())
                : res.getColor(R.color.surface_container_light, getTheme());
        cText = night ? res.getColor(R.color.on_surface_dark, getTheme())
                : res.getColor(R.color.on_surface_light, getTheme());
        cMuted = night ? res.getColor(R.color.on_surface_variant_dark, getTheme())
                : res.getColor(R.color.on_surface_variant_light, getTheme());
        cStroke = night ? res.getColor(R.color.outline_dark, getTheme())
                : res.getColor(R.color.outline_light, getTheme());
        cCodeBg = night ? res.getColor(R.color.surface_container_high_dark, getTheme())
                : res.getColor(R.color.surface_container_high_light, getTheme());
        cGood = night ? res.getColor(R.color.success_dark, getTheme())
                : res.getColor(R.color.success_light, getTheme());
        cBad = night ? res.getColor(R.color.error_dark, getTheme())
                : res.getColor(R.color.error_light, getTheme());
        if ("glass".equals(style)) {
            cPage = 0xFF0B1020;
            cCard = 0x59FFFFFF;
            cText = 0xFFFFFFFF;
            cMuted = 0xD9FFFFFF;
            cStroke = 0x80FFFFFF;
            cCodeBg = 0x33FFFFFF;
            cGood = 0xFF6EE7B7;
            cBad = 0xFFFF8A80;
        } else if ("frost".equals(style)) {
            cPage = 0xFFEAF0F8;
            cCard = 0xD9FFFFFF;
            cText = 0xFF0B1220;
            cMuted = 0xFF475569;
            cStroke = 0xFFFFFFFF;
            cCodeBg = 0xA6FFFFFF;
            cGood = 0xFF047857;
            cBad = 0xFFDC2626;
        } else if ("amoled".equals(t)) {
            cPage = 0xFF000000;
            cCard = 0xFF0B0B0D;
            cText = 0xFFF5F5F5;
            cMuted = 0xFF9CA3AF;
            cStroke = 0xFF232327;
            cCodeBg = 0xFF111113;
            cGood = 0xFF6EE7B7;
            cBad = 0xFFFF8A80;
        } else if (night) {
            // Тёмная сторона уже взята из цветовых ресурсов выше.
        } else {
            // Светлая сторона уже взята из цветовых ресурсов выше.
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
        return "glass".equals(sStyle) || "frost".equals(sStyle);
    }

    /**
     * Paints the soft gradient and the big blurred glows behind the content for the glass themes.
     * Every view here is decorative and never takes touches.
     */
    private void decorateBackground(android.widget.FrameLayout frame) {
        if (!isGlass()) {
            return;
        }
        boolean dark = "glass".equals(sStyle);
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
        t.setTextAppearance(this, R.style.TextAppearance_A11yKeeper_Section);
        t.setTextColor(cMuted);
        t.setPadding(0, sSectionTop, 0, dp(8));
        final String help = sectionHelp(title);
        if (help != null) {
            t.setClickable(true);
            t.setFocusable(true);
            t.setContentDescription(title + ". Нажми для подсказки");
            t.setOnClickListener(v -> toast(help));
        }
        pageMain.addView(t);
    }

    /** A two-line hint for a section title, shown on tap instead of a wall of text. */
    private static String sectionHelp(String title) {
        switch (title) {
            case "Слежение":
                return "Выбери приложения и службы, затем «Запомнить» — приложение вернёт выкинутые службы. Пауза даёт спокойно менять настройки.";
            case "Приложения и службы":
                return "Слева приложения: нажми, чтобы открыть их настройки батареи. Справа службы из набора: нажми, чтобы увидеть полное имя.";
            case "Уведомление":
                return "Колокольчик скрывает уведомление слежения. Шестерёнка открывает системные настройки уведомлений.";
            case "Оформление":
                return "Фон и цвет кнопок. Меняется сразу и сохраняется в текущем профиле.";
            case "Профили":
                return "Три набора настроек. Нажатие выбирает профиль, долгое — перезаписать или очистить.";
            case "Сейчас и журнал":
                return "Что включено сейчас и что приложение делало. «↺» — когда службу возвращали в последний раз.";
            default:
                return null;
        }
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
        return addButtonTo(pageMain, text, style, listener);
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

    private TextView smallButton(String text, View.OnClickListener listener) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(36));
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(listener);
        b.setTextColor(cText);
        b.setBackground(ripple(night ? 0xFF262A33 : 0xFFFFFFFF, dp(10), cStroke,
                night ? 0x22FFFFFF : 0x11000000));
        return b;
    }

    /** The whole journal in a scrollable dialog, with a copy button. */
    private void showLog() {
        String text = Keeper.logText(this);
        if (text.isEmpty()) {
            text = "Событий пока нет.";
        }
        android.widget.ScrollView box = new android.widget.ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextIsSelectable(true);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextColor(cText);
        tv.setPadding(dp(20), dp(8), dp(20), dp(8));
        box.addView(tv);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Журнал")
                .setView(box)
                .setPositiveButton("Скопировать", (d, which) -> {
                    ClipboardManager cm =
                            (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("log", Keeper.logText(this)));
                    toast("Скопировано");
                })
                .setNegativeButton("Закрыть", null)
                .show();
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

    /** Small muted label that separates one choice block from the next. */
    private TextView blockHead(String text, int topMargin) {
        TextView h = new TextView(this);
        h.setText(text);
        h.setTextSize(10);
        h.setLetterSpacing(0.08f);
        h.setTextColor(cMuted);
        h.setPadding(dp(4), topMargin, dp(4), dp(6));
        return h;
    }

    /** A rounded surface with a touch ripple, used by buttons and app rows. */
    private RippleDrawable ripple(int bg, int radius, int stroke, int rippleColor) {
        if ("neon".equals(sStyle)) {
            // Неон: нажатие заливает кнопку мягким свечением акцентного цвета.
            rippleColor = (cAccent & 0x00FFFFFF) | 0x66000000;
        }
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

    /** Small tinted status icon in the top card header. */
    private android.widget.ImageView statusIcon(int res, String desc) {
        android.widget.ImageView v = new android.widget.ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(cMuted);
        v.setContentDescription(desc);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(30)));
        return v;
    }

    /** Big square-ish icon control used for the notification toggle and its gear. */
    private android.widget.ImageView noteIconTile(int res, String desc) {
        android.widget.ImageView v = new android.widget.ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(cMuted);
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        v.setPadding(dp(14), dp(12), dp(14), dp(12));
        v.setMinimumHeight(dp(64));
        v.setContentDescription(desc);
        v.setClickable(true);
        v.setFocusable(true);
        v.setBackground(ripple(cCard, sBtnRadius, cStroke,
                night ? 0x22FFFFFF : 0x11000000));
        return v;
    }

    private TextView statusCap() {
        TextView v = new TextView(this);
        v.setTextSize(10);
        v.setTextColor(cMuted);
        v.setGravity(Gravity.CENTER);
        v.setMaxLines(2);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setPadding(0, dp(2), 0, 0);
        return v;
    }

    private LinearLayout statusCell(android.widget.ImageView icon, TextView cap) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cell.addView(icon);
        cell.addView(cap);
        return cell;
    }

    /** Captions under the status icons are shown only while the card is open. */
    private void showCaptions(boolean show) {
        int v = show ? View.VISIBLE : View.GONE;
        for (TextView c : new TextView[]{capPerm, capRun, capNote, capServices, capApps}) {
            if (c != null) {
                c.setVisibility(v);
            }
        }
    }

    /** Two-line status caption: small label over a coloured value. */
    private void setCap(TextView v, String label, String value, int color) {
        if (v == null) {
            return;
        }
        SpannableStringBuilder sb = new SpannableStringBuilder(label + "\n");
        sb.setSpan(new ForegroundColorSpan(cMuted), 0, label.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        appendColored(sb, value, color);
        v.setText(sb);
    }

    /** Adds coloured text to a summary line. */
    private void appendColored(SpannableStringBuilder sb, String text, int color) {
        int start = sb.length();
        sb.append(text);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /** Russian plural form for a count: 1 служба, 2 службы, 5 служб. */
    private String plural(int n, String one, String few, String many) {
        int mod100 = n % 100;
        int mod10 = n % 10;
        if (mod100 >= 11 && mod100 <= 14) {
            return many;
        }
        if (mod10 == 1) {
            return one;
        }
        if (mod10 >= 2 && mod10 <= 4) {
            return few;
        }
        return many;
    }

    private void toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
    }

    private void toast(String text, boolean long_) {
        android.widget.Toast.makeText(this, text,
                long_ ? android.widget.Toast.LENGTH_LONG : android.widget.Toast.LENGTH_SHORT)
                .show();
    }

    /** One line describing what a profile slot holds, for the tooltip. */
    private String profileSummary(int n) {
        String payload = Keeper.prefs(this).getString(Keeper.profileKey(n), null);
        String[] parts = Keeper.profileUnpack(payload);
        if (parts == null) {
            return "Профиль " + n + ": пустой (запомнит текущие настройки)";
        }
        String theme = parts[0];
        String style = parts[5];
        if (("glass".equals(theme) || "frost".equals(theme)) && "solid".equals(style)) {
            style = theme;
            theme = "system";
        }
        Set<String> base = Keeper.split(parts[4]);
        return "Профиль " + n + ": тема " + themeName(theme)
                + ", стиль " + style + ", цвет " + accentName(parts[2])
                + ", уведомления " + ("1".equals(parts[1]) ? "тихо" : "видно")
                + ", служб " + base.size();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
