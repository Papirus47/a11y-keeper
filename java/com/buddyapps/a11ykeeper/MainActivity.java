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
    private final android.widget.ImageView[] avatarViews = new android.widget.ImageView[4];
    private final TextView[] profileNameViews = new TextView[4];
    private TextView log;
    private boolean logCompact = true;
    private LinearLayout content;
    private LinearLayout pageMain;
    private LinearLayout pageCode;
    private String sTheme;
    private String sStyle;
    private String sAccent;
    private String sIcons;

    // --- 2.0: сворачиваемые блоки, капсула, избранное, адаптивная тема, ламинарная струя ---
    private LinearLayout lookBlock;
    private TextView lookChev;
    private LinearLayout setBlock;
    private TextView setChev;
    private TextView saveProfileButton;
    private TextView permStatusButton;
    private TextView eyeButton;
    private TextView favButton;
    private TextView donateButton;
    private LinearLayout capsuleBar;
    private final java.util.HashMap<String, TextView> capsuleCounts = new java.util.HashMap<>();
    private android.animation.ValueAnimator laminarAnim;
    private android.hardware.SensorManager sensorMgr;
    private android.hardware.SensorEventListener sensorListener;
    /** Последнее показание датчика света, переживает перезапуск процесса. */
    private static volatile float sLastLux = -1f;
    /** Идентификаторы подсказок-облачков (тап по облачку закрывает навсегда). */
    private static final String TIP_PROFILE_LONG = "profile_long";
    private static final String TIP_FAV_STAR = "fav_star";
    private static final String TIP_SAVE = "save_profile";

    /** Эффективная тема для «адаптивной»: тёмная в ночные часы, иначе по датчику света. */
    static boolean adaptiveDark(Context c) {
        android.content.SharedPreferences p = Keeper.prefs(c);
        int from = p.getInt(Keeper.P_NIGHT_FROM, -1);
        int to = p.getInt(Keeper.P_NIGHT_TO, -1);
        if (from >= 0 && to >= 0 && from != to) {
            int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            boolean inNight = from < to ? (h >= from && h < to) : (h >= from || h < to);
            if (inNight) {
                return true;
            }
        }
        Float lux = lastLux(c);
        if (lux != null) {
            return lux < p.getFloat(Keeper.P_ADAPTIVE_LUX, 30f);
        }
        return (c.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    /** Последнее показание датчика света: из кэша процесса или из настроек. */
    private static Float lastLux(Context c) {
        if (sLastLux >= 0) {
            return sLastLux;
        }
        float saved = Keeper.prefs(c).getFloat("adaptive_last_lux", -1f);
        return saved >= 0 ? saved : null;
    }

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
            "system", "light", "dark", "amoled", "adaptive"};
    private static final String[] THEME_NAMES = {
            "Как в системе", "Светлая", "Тёмная", "Чёрная (AMOLED)", "Адаптивная (по свету)"};
    /** Independent style layer applied over the background. */
    private static final String[] STYLES = {
            "solid", "glass", "frost", "neon", "laminar"};
    private static final String[] STYLE_NAMES = {
            "Плотный", "Жидкое стекло", "Замороженное стекло", "Неон", "Ламинарная струя"};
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
        // Первый запуск: экран ознакомления поверх (потом — только из FAQ).
        if (!Keeper.prefs(this).getBoolean(Keeper.P_ONBOARD_DONE, false)
                && savedInstanceState == null) {
            startActivity(new Intent(this, OnboardingActivity.class));
        }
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

        // Свёрнутый режим: панель-капсула вместо всего экрана настройки.
        if (Keeper.prefs(this).getBoolean(Keeper.P_CAPSULE, false)) {
            buildCapsule(frame);
            if (savedInstanceState == null
                    && Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false)) {
                startService();
            }
            return;
        }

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

        // Блок «Приложения / Службы / Специальные возможности» (сворачиваемый, п.3 макета).
        buildSetBlock();

        addSection("Отслеживание");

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

        // П.4 макета: «Сохранить. Профиль N» сворачивает весь экран в панель-капсулу.
        // addButton() already attaches the button to pageMain (see addButtonTo):
        // adding it again here crashes with "child already has a parent".
        saveProfileButton = addButton("Сохранить. Профиль " + bottomProfileName(), STYLE_PRIMARY,
                v -> saveAndCollapse());

        pageMain.addView(runButton);
        buildBottomBar();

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
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode >= 500 && requestCode < 510) {
            handleSoundPicked(requestCode - 500, uri);
        } else if (requestCode >= 400 && requestCode < 410) {
            handleAvatarPicked(requestCode - 400, uri);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        ui.removeCallbacks(refresh);
        ui.postDelayed(refresh, 2000);
        registerLightSensor();
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(refresh);
        stopLaminar();
        unregisterLightSensor();
        super.onPause();
    }

    /** Адаптивная тема: слушаем датчик света, только когда она выбрана и экран включён. */
    private void registerLightSensor() {
        if (!"adaptive".equals(sTheme) || sensorMgr != null) {
            return;
        }
        try {
            sensorMgr = (android.hardware.SensorManager) getSystemService(Context.SENSOR_SERVICE);
            android.hardware.Sensor light = sensorMgr == null ? null
                    : sensorMgr.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT);
            if (light == null) {
                sensorMgr = null;
                return;
            }
            sensorListener = new android.hardware.SensorEventListener() {
                @Override
                public void onSensorChanged(android.hardware.SensorEvent event) {
                    if (event == null || event.values == null || event.values.length == 0) {
                        return;
                    }
                    float lux = event.values[0];
                    sLastLux = lux;
                    Keeper.prefs(MainActivity.this).edit()
                            .putFloat("adaptive_last_lux", lux).apply();
                    if (!screenOnNow()) {
                        // Работает только при включённом экране (иначе зря тратим батарею).
                        return;
                    }
                    boolean dark = adaptiveDark(MainActivity.this);
                    boolean was = Keeper.prefs(MainActivity.this)
                            .getBoolean("adaptive_dark_now", dark);
                    if (dark != was) {
                        Keeper.prefs(MainActivity.this).edit()
                                .putBoolean("adaptive_dark_now", dark).apply();
                        Keeper.log(MainActivity.this, "адаптивная тема: "
                                + (dark ? "тёмная" : "светлая") + " (" + (int) lux + " люкс)");
                        recreate();
                    }
                }

                @Override
                public void onAccuracyChanged(android.hardware.Sensor sensor, int accuracy) {
                }
            };
            sensorMgr.registerListener(sensorListener, light,
                    android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
        } catch (Throwable t) {
            sensorMgr = null;
            sensorListener = null;
        }
    }

    private void unregisterLightSensor() {
        try {
            if (sensorMgr != null && sensorListener != null) {
                sensorMgr.unregisterListener(sensorListener);
            }
        } catch (Throwable ignored) {
        }
        sensorMgr = null;
        sensorListener = null;
    }

    private boolean screenOnNow() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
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
    private void buildIconPicker(LinearLayout parent) {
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
        parent.addView(head);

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
        parent.addView(button, blp);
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
        if (rateHint == null) {
            return;
        }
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

        // Block 1: the background, one of five.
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

        TextView adaptHint = new TextView(this);
        adaptHint.setText("«Адаптивная» переключает светлую и тёмную по датчику освещённости. "
                + "Порог (люкс) и ночные часы — в Настройках (нижняя строка экрана).");
        adaptHint.setTextSize(11);
        adaptHint.setTextColor(cMuted);
        adaptHint.setPadding(dp(10), dp(6), dp(4), 0);
        backgrounds.addView(adaptHint);

        // Block 2: the style layer (glass finishes, neon press and the laminar flow).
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
        if (log != null && !shown.equals(lastLogText)) {
            lastLogText = shown;
            log.setText(shown);
            log.setAlpha(0f);
            log.animate().alpha(1f).setDuration(220).start();
        }

        // Нижняя строка (стр. 3 макета): статус разрешения, глаз, звезда, «Сохранить».
        boolean permNow = Keeper.hasPermission(this);
        if (permStatusButton != null) {
            String want = permNow ? "Разрешение ✓" : "Разрешение ✗";
            if (!want.contentEquals(permStatusButton.getText())) {
                permStatusButton.setText(want);
            }
            permStatusButton.setTextColor(permNow ? cGood : cBad);
        }
        if (eyeButton != null) {
            boolean runningNow = Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false);
            String want = runningNow ? "Глаз: вкл" : "Глаз: выкл";
            if (!want.contentEquals(eyeButton.getText())) {
                eyeButton.setText(want);
                eyeButton.setTextColor(runningNow ? cGood : cText);
            }
        }
        if (saveProfileButton != null) {
            String want = "Сохранить. " + bottomProfileName();
            if (!want.contentEquals(saveProfileButton.getText())) {
                saveProfileButton.setText(want);
            }
        }
        refreshProfileAvatars();
        refreshCapsule();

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
        if ("adaptive".equals(t)) {
            t = adaptiveDark(this) ? "dark" : "light";
        }
        if ("dark".equals(t) || "amoled".equals(t) || "glass".equals(style)
                || "laminar".equals(style)) {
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
        } else if ("laminar".equals(style)) {
            // Ламинарная струя: та же тёмная палитра, что у стекла, но фон анимирован.
            cPage = 0xFF0B1020;
            cCard = 0x4DFFFFFF;
            cText = 0xFFFFFFFF;
            cMuted = 0xD9FFFFFF;
            cStroke = 0x73FFFFFF;
            cCodeBg = 0x2EFFFFFF;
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
        if ("laminar".equals(sStyle)) {
            startLaminar(frame);
            return;
        }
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

    /**
     * «Ламинарная струя»: переливающийся градиент, цвета слегка «дышат».
     * Один ValueAnimator на 9 секунд с реверсом — экономно к батарее; гасится в onPause.
     */
    private void startLaminar(android.widget.FrameLayout frame) {
        final android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        laminarColors(0f));
        bg.setCornerRadius(0);
        frame.setBackground(bg);
        stopLaminar();
        laminarAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        laminarAnim.setDuration(9000L);
        laminarAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        laminarAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        laminarAnim.setInterpolator(new android.view.animation.LinearInterpolator());
        laminarAnim.addUpdateListener(anim ->
                bg.setColors(laminarColors((Float) anim.getAnimatedValue())));
        laminarAnim.start();
    }

    private void stopLaminar() {
        if (laminarAnim != null) {
            laminarAnim.cancel();
            laminarAnim = null;
        }
    }

    /** Четыре остановки градиента, каждая мягко уходит к акценту со своей фазой. */
    private int[] laminarColors(float phase) {
        double w = Math.PI * 2 * phase;
        return new int[]{
                mixToAccent(cPage, 0.10 + 0.10 * Math.sin(w)),
                mixToAccent(cPage, 0.16 + 0.12 * Math.sin(w + 2.1)),
                mixToAccent(cPage, 0.12 + 0.10 * Math.sin(w + 4.2)),
                cPage};
    }

    private int mixToAccent(int base, double k) {
        k = Math.max(0, Math.min(1, k));
        int r = (int) (((base >> 16) & 0xFF) * (1 - k) + ((cAccent >> 16) & 0xFF) * k);
        int g = (int) (((base >> 8) & 0xFF) * (1 - k) + ((cAccent >> 8) & 0xFF) * k);
        int b = (int) ((base & 0xFF) * (1 - k) + (cAccent & 0xFF) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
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

    // ==================== 2.0: профили-аватары, блоки, капсула, звуки ====================

    /** Тексты подсказок-облачков; просмотр повторно — в FAQ и Настройках. */
    private static final String[][] TIPS = {
            {TIP_PROFILE_LONG, "Профиль: долгое нажатие",
                    "Зажми кружок профиля: выбор аватарки (10 встроенных или своя картинка), "
                            + "переименование, перезапись и очистка."},
            {TIP_FAV_STAR, "Избранное (звезда)",
                    "Долгое нажатие на приложение в списке добавляет его в избранное "
                            + "(или убирает). Звезда в капсуле открывает быстрый запуск."},
            {TIP_SAVE, "Сохранить. Профиль N",
                    "Кнопка «Сохранить. Профиль N» записывает все настройки в активный профиль "
                            + "и сворачивает экран в панель-капсулу у края."},
            {"capsule_side", "Сторона капсулы",
                    "Кнопка «↔» на капсуле переключает сторону: справа (под правую руку) "
                            + "или слева (левша)."},
    };

    /** П.1 макета: три круглых аватара сверху; активный отмечен галочкой и обводкой. */
    private void buildProfileAvatars() {
        TextView profTitle = new TextView(this);
        profTitle.setText("Профили");
        profTitle.setTextAppearance(this, R.style.TextAppearance_A11yKeeper_Section);
        profTitle.setTextColor(cMuted);
        profTitle.setPadding(0, sSectionTop, 0, dp(4));
        profTitle.setClickable(true);
        profTitle.setFocusable(true);
        profTitle.setContentDescription("Профили. Нажми для подсказки");
        profTitle.setOnClickListener(v -> toast(sectionHelp("Профили")));
        pageMain.addView(profTitle);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(2);
        pageMain.addView(row, rlp);
        for (int i = 1; i <= 3; i++) {
            final int n = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setPadding(dp(4), dp(4), dp(4), dp(4));

            final android.widget.ImageView av = new android.widget.ImageView(this);
            av.setImageDrawable(avatarDrawable(n));
            av.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            av.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    outline.setOval(0, 0, view.getWidth(), view.getHeight());
                }
            });
            av.setClipToOutline(true);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(56), dp(56));
            row.addView(cell, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            cell.addView(av, alp);
            TextView name = new TextView(this);
            name.setTextSize(11);
            name.setTextColor(cText);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(0, dp(4), 0, 0);
            cell.addView(name, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            av.setClickable(true);
            av.setFocusable(true);
            cell.setOnClickListener(v -> openProfile(n));
            cell.setOnLongClickListener(v -> {
                // Подсказка-облачко ПЕРЕД скрытым действием; на второй раз — меню.
                if (!Keeper.tipSeen(this, TIP_PROFILE_LONG)) {
                    ComicTip.maybe(this, cell, TIP_PROFILE_LONG, TIPS[0][2]);
                    return true;
                }
                profileMenu2(n);
                return true;
            });
            avatarViews[n] = av;
            profileNameViews[n] = name;
        }
        refreshProfileAvatars();
    }

    private void refreshProfileAvatars() {
        int active = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
        for (int i = 1; i <= 3; i++) {
            android.widget.ImageView av = avatarViews[i];
            TextView name = profileNameViews[i];
            if (av == null || name == null) {
                continue;
            }
            av.setImageDrawable(avatarDrawable(i));
            av.setBackground(circle(i == active ? cAccent : cStroke));
            av.setPadding(dp(i == active ? 3 : 1), dp(i == active ? 3 : 1),
                    dp(i == active ? 3 : 1), dp(i == active ? 3 : 1));
            String label = (i == active ? "✓ " : "") + Keeper.profileName(this, i);
            if (!label.contentEquals(name.getText())) {
                name.setText(label);
            }
        }
    }

    /** Аватар профиля: одна из 10 встроенных картинок или своя (видна только внутри приложения). */
    private android.graphics.drawable.Drawable avatarDrawable(int n) {
        String pref = Keeper.prefs(this).getString(Keeper.P_AVATAR_PREFIX + n,
                String.valueOf(n));
        if ("custom".equals(pref)) {
            String path = Keeper.prefs(this).getString(Keeper.P_AVATAR_FILE_PREFIX + n, null);
            android.graphics.Bitmap bm = path == null ? null : decodeSampled(path, dp(128));
            if (bm != null) {
                return new android.graphics.drawable.BitmapDrawable(getResources(), bm);
            }
        }
        try {
            int idx = Integer.parseInt(pref);
            if (idx >= 1 && idx <= 10) {
                return getDrawable(getResources().getIdentifier(
                        "avatar_" + idx, "drawable", getPackageName()));
            }
        } catch (Throwable ignored) {
        }
        return getDrawable(R.drawable.avatar_1);
    }

    /** Долгое нажатие на профиль: аватар, имя, перезапись, очистка. */
    private void profileMenu2(final int n) {
        final String[] items = {"Аватар…", "Переименовать…",
                "Перезаписать текущими настройками", "Очистить профиль"};
        new android.app.AlertDialog.Builder(this)
                .setTitle(Keeper.profileName(this, n))
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        chooseAvatar(n);
                    } else if (which == 1) {
                        renameProfile(n);
                    } else if (which == 2) {
                        Keeper.prefs(this).edit()
                                .putString(Keeper.profileKey(n), currentProfile())
                                .putInt(Keeper.P_ACTIVE_PROFILE, n)
                                .apply();
                        Keeper.log(this, "профиль " + n + ": перезаписан текущими настройками");
                        refreshProfileAvatars();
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
                        refreshProfileAvatars();
                        toast("Профиль " + n + " очищен");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** Выбор аватара: 10 встроенных минималистичных или загрузка своей картинки. */
    private void chooseAvatar(final int n) {
        ScrollView scrollBox = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        box.setPadding(pad, dp(6), pad, dp(6));
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(grid);
        String current = Keeper.prefs(this).getString(Keeper.P_AVATAR_PREFIX + n,
                String.valueOf(n));
        for (int i = 1; i <= 10; i++) {
            final int idx = i;
            android.widget.ImageView cell = new android.widget.ImageView(this);
            cell.setImageDrawable(getDrawable(
                    getResources().getIdentifier("avatar_" + i, "drawable", getPackageName())));
            cell.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            cell.setPadding(dp(2), dp(2), dp(2), dp(2));
            boolean selected = String.valueOf(i).equals(current);
            cell.setBackground(circle(selected ? cAccent : 0x00000000));
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setContentDescription("Аватар " + i);
            cell.setOnClickListener(v -> {
                Keeper.prefs(this).edit()
                        .putString(Keeper.P_AVATAR_PREFIX + n, String.valueOf(idx))
                        .apply();
                Keeper.log(this, Keeper.profileName(this, n) + ": аватар " + idx);
                refreshProfileAvatars();
                if (dialogHolder != null) {
                    dialogHolder.dismiss();
                }
            });
            grid.addView(cell, new LinearLayout.LayoutParams(0, dp(56), 1f));
        }
        TextView own = new TextView(this);
        own.setText("Загрузить свою картинку…");
        own.setTextSize(14);
        own.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        own.setGravity(Gravity.CENTER);
        own.setMinHeight(dp(44));
        own.setTextColor(cAccentFg);
        own.setBackground(rounded(cAccent, dp(12), 0));
        own.setClickable(true);
        own.setFocusable(true);
        own.setOnClickListener(v -> {
            try {
                startActivityForResult(Intent.createChooser(
                        new Intent(Intent.ACTION_GET_CONTENT)
                                .setType("image/*")
                                .addCategory(Intent.CATEGORY_OPENABLE), "Своя картинка"),
                        400 + n);
                if (dialogHolder != null) {
                    dialogHolder.dismiss();
                }
            } catch (Throwable t) {
                toast("Не получилось открыть выбор файла");
            }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = dp(10);
        box.addView(own, olp);
        scrollBox.addView(box);
        dialogHolder = new android.app.AlertDialog.Builder(this)
                .setTitle("Аватар: " + Keeper.profileName(this, n))
                .setView(scrollBox)
                .setNegativeButton("Готово", null)
                .create();
        dialogHolder.show();
    }

    private android.app.AlertDialog dialogHolder;

    private void renameProfile(final int n) {
        final android.widget.EditText edit = new android.widget.EditText(this);
        edit.setSingleLine(true);
        edit.setText(Keeper.prefs(this).getString(Keeper.P_NAME_PREFIX + n, ""));
        edit.setHint("Профиль " + n);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Имя профиля")
                .setView(edit)
                .setPositiveButton("Сохранить", (d, which) -> {
                    String v = edit.getText().toString().trim();
                    if (v.isEmpty()) {
                        Keeper.prefs(this).edit().remove(Keeper.P_NAME_PREFIX + n).apply();
                    } else {
                        Keeper.prefs(this).edit().putString(Keeper.P_NAME_PREFIX + n, v).apply();
                    }
                    Keeper.log(this, "профиль " + n + ": переименован");
                    refreshProfileAvatars();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** Своя картинка профиля: копия живёт в приватной папке приложения. */
    private void handleAvatarPicked(int n, Uri uri) {
        try {
            java.io.File dst = new java.io.File(getFilesDir(), "avatar_" + n + ".img");
            copyStream(getContentResolver().openInputStream(uri), dst, 12 * 1024 * 1024L);
            Keeper.prefs(this).edit()
                    .putString(Keeper.P_AVATAR_PREFIX + n, "custom")
                    .putString(Keeper.P_AVATAR_FILE_PREFIX + n, dst.getAbsolutePath())
                    .apply();
            Keeper.log(this, Keeper.profileName(this, n) + ": своя картинка");
            refreshProfileAvatars();
            toast("Аватар обновлён");
        } catch (Throwable t) {
            toast("Не получилось: " + t.getMessage());
        }
    }

    /** П.2 макета: сворачиваемый блок «Оформление» (тема, стиль, цвета, иконки). */
    private void buildLookBlock() {
        lookBlock = new LinearLayout(this);
        lookBlock.setOrientation(LinearLayout.VERTICAL);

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
        lookBlock.addView(themeButton, tlp);

        buildIconPicker(lookBlock);

        pageMain.addView(collapsibleHeader("Оформление", Keeper.P_BLOCK_LOOK, lookBlock));
        pageMain.addView(lookBlock);
    }

    /** Заголовок сворачиваемого блока: сворачивается до одной строки, состояние помнится. */
    private LinearLayout collapsibleHeader(String title, String prefKey, final LinearLayout block) {
        final boolean open = Keeper.prefs(this).getBoolean(prefKey, true);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, sSectionTop, 0, dp(4));
        row.setClickable(true);
        row.setFocusable(true);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextAppearance(this, R.style.TextAppearance_A11yKeeper_Section);
        t.setTextColor(cMuted);
        row.addView(t, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView chev = new TextView(this);
        chev.setTextSize(13);
        chev.setTextColor(cMuted);
        chev.setText(open ? "▲" : "▼");
        row.addView(chev);
        block.setVisibility(open ? View.VISIBLE : View.GONE);
        row.setOnClickListener(v -> {
            boolean nowOpen = block.getVisibility() != View.VISIBLE;
            block.setVisibility(nowOpen ? View.VISIBLE : View.GONE);
            chev.setText(nowOpen ? "▲" : "▼");
            Keeper.prefs(this).edit().putBoolean(prefKey, nowOpen).apply();
        });
        return row;
    }

    /** П.3 макета: сворачиваемый блок приложений, служб, спец. возможностей и звуков. */
    private void buildSetBlock() {
        setBlock = new LinearLayout(this);
        setBlock.setOrientation(LinearLayout.VERTICAL);
        pageMain.addView(collapsibleHeader("Приложения и службы", Keeper.P_BLOCK_SET, setBlock));
        pageMain.addView(setBlock);

        LinearLayout pickRow = new LinearLayout(this);
        pickRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pickLp.topMargin = sGap;
        pickRow.setLayoutParams(pickLp);
        appsButton = new TextView(this);
        appsButton.setText("Приложения…");
        stylePickButton(appsButton);
        appsButton.setOnClickListener(v -> chooseApps());
        LinearLayout.LayoutParams halfLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        halfLp.rightMargin = sGap;
        pickRow.addView(appsButton, halfLp);

        TextView servicesBtn = new TextView(this);
        servicesButton = servicesBtn;
        servicesBtn.setText("Службы…");
        stylePickButton(servicesBtn);
        servicesBtn.setOnClickListener(v -> chooseServices());
        pickRow.addView(servicesBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        setBlock.addView(pickRow, pickLp);

        addButtonTo(setBlock, "Специальные возможности…", STYLE_NORMAL,
                v -> chooseAccessibilityList());

        final TextView appsHint = new TextView(this);
        appsHint.setText("Нажми «Приложения…» или «Службы…», чтобы выбрать. Ниже — то, что уже "
                + "добавили: слева приложения, справа службы. Нажми на строку — откроются настройки "
                + "или полное имя. В списке приложений долгое нажатие — в избранное (звезда).");
        appsHint.setTextSize(12);
        appsHint.setTextColor(cMuted);
        appsHint.setPadding(0, dp(2), 0, dp(4));
        final boolean hintOpen = Keeper.prefs(this).getBoolean("apps_hint_open", false);
        appsHint.setVisibility(hintOpen ? View.VISIBLE : View.GONE);
        appsHint.setClickable(true);
        appsHint.setOnClickListener(v -> Keeper.prefs(this).edit()
                .putBoolean("apps_hint_open", appsHint.getVisibility() != View.VISIBLE).apply());
        setBlock.addView(appsHint);

        LinearLayout twoCol = new LinearLayout(this);
        twoCol.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tclp.topMargin = dp(2);
        setBlock.addView(twoCol, tclp);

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

        addButtonTo(setBlock, "Запомнить набор и начать работу", STYLE_PRIMARY, v -> {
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

        addButtonTo(setBlock, "Звуки событий…", STYLE_NORMAL, v -> chooseSounds());
    }

    private void stylePickButton(TextView b) {
        b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(10), dp(10), dp(10), dp(10));
        b.setClickable(true);
        b.setFocusable(true);
        styleButton(b, STYLE_NORMAL);
    }

    /**
     * «Специальные возможности»: список с подразделами, как в системных настройках
     * («Скачанные приложения»). У каждого сервиса опции «чтобы работал» (набор слежения)
     * и «быстрый запуск» (системное меню по зажатию двух кнопок громкости).
     */
    private void chooseAccessibilityList() {
        final PackageManager pm = getPackageManager();
        final Map<String, String> found = new HashMap<>();
        try {
            Intent query = new Intent("android.accessibilityservice.AccessibilityService");
            for (ResolveInfo ri : pm.queryIntentServices(query, 0)) {
                if (ri == null || ri.serviceInfo == null
                        || ri.serviceInfo.packageName == null || ri.serviceInfo.name == null) {
                    continue;
                }
                String id = canonicalId(new ComponentName(ri.serviceInfo.packageName,
                        ri.serviceInfo.name).flattenToString());
                if (id != null && !found.containsKey(id)) {
                    String label;
                    try {
                        label = String.valueOf(ri.serviceInfo.loadLabel(pm));
                    } catch (Throwable t) {
                        label = ri.serviceInfo.packageName;
                    }
                    found.put(id, label);
                }
            }
        } catch (Throwable t) {
            Keeper.log(this, "список служб: " + t.getMessage());
        }
        if (found.isEmpty()) {
            try {
                android.view.accessibility.AccessibilityManager am =
                        (android.view.accessibility.AccessibilityManager) getSystemService(
                                Context.ACCESSIBILITY_SERVICE);
                for (android.accessibilityservice.AccessibilityServiceInfo info
                        : am.getInstalledAccessibilityServiceList()) {
                    String id = canonicalId(info.getId());
                    if (id != null && !id.isEmpty() && !found.containsKey(id)) {
                        found.put(id, String.valueOf(
                                info.getResolveInfo().loadLabel(pm)));
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (found.isEmpty()) {
            toast("Служб доступности на телефоне не найдено");
            return;
        }
        final List<String> ids = new ArrayList<>(found.keySet());
        final Map<String, String> appNames = new HashMap<>();
        for (String id : ids) {
            String pkg = id;
            int slash = pkg.indexOf('/');
            if (slash > 0) {
                pkg = pkg.substring(0, slash);
            }
            String app;
            try {
                app = String.valueOf(pm.getApplicationInfo(pkg, 0).loadLabel(pm));
            } catch (Throwable t) {
                app = pkg;
            }
            appNames.put(id, app);
        }
        ids.sort((a, b) -> {
            int c = appNames.get(a).compareToIgnoreCase(appNames.get(b));
            return c != 0 ? c : found.get(a).compareToIgnoreCase(found.get(b));
        });

        ScrollView scrollBox = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        list.setPadding(pad, dp(4), pad, dp(8));
        scrollBox.addView(list);

        TextView head = new TextView(this);
        head.setText("Скачанные приложения");
        head.setTextSize(12);
        head.setTextColor(cMuted);
        head.setPadding(dp(4), dp(4), dp(4), dp(6));
        list.addView(head);

        String currentGroup = null;
        final Set<String> base = Keeper.split(
                Keeper.prefs(this).getString(Keeper.P_BASE, null));
        final Set<String> shortcut = shortcutTargets();
        for (final String id : ids) {
            final String app = appNames.get(id);
            if (!app.equals(currentGroup)) {
                currentGroup = app;
                TextView group = new TextView(this);
                group.setText(app);
                group.setTextSize(13);
                group.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                group.setTextColor(cMuted);
                group.setPadding(dp(4), dp(10), dp(4), dp(2));
                list.addView(group);
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(6), dp(4), dp(6));
            row.setMinimumHeight(dp(44));
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(ripple(cCard, dp(10), cStroke,
                    night ? 0x22FFFFFF : 0x11000000));
            android.widget.ImageView icon = new android.widget.ImageView(this);
            try {
                String pkg = id;
                int slash = pkg.indexOf('/');
                if (slash > 0) {
                    pkg = pkg.substring(0, slash);
                }
                icon.setImageDrawable(pm.getApplicationIcon(pkg));
            } catch (Throwable t) {
                icon.setImageResource(android.R.drawable.sym_def_app_icon);
            }
            icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(28), dp(28));
            ilp.rightMargin = dp(10);
            row.addView(icon, ilp);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = new TextView(this);
            name.setText(found.get(id));
            name.setTextSize(14);
            name.setTextColor(cText);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView sub = new TextView(this);
            boolean inBase = base.contains(id);
            boolean inShortcut = shortcut.contains(id);
            sub.setText((inBase ? "чтобы работал · " : "") + (inShortcut ? "быстрый запуск" : ""));
            sub.setTextSize(11);
            sub.setTextColor(inBase || inShortcut ? cGood : cMuted);
            sub.setPadding(0, dp(1), 0, 0);
            col.addView(name);
            col.addView(sub);
            row.addView(col);
            row.setOnClickListener(v -> accessibilityActions(id, found.get(id)));
            list.addView(row);
        }

        new android.app.AlertDialog.Builder(this)
                .setTitle("Специальные возможности")
                .setView(scrollBox)
                .setPositiveButton("Готово", null)
                .show();
    }

    /** Опции одной службы доступности. */
    private void accessibilityActions(final String id, String label) {
        boolean inBase = Keeper.split(
                Keeper.prefs(this).getString(Keeper.P_BASE, null)).contains(id);
        boolean inShortcut = shortcutTargets().contains(id);
        String baseLabel = inBase ? "«Чтобы работал»: включено — убрать"
                : "«Чтобы работал»: добавить в набор слежения";
        String shortcutLabel = inShortcut ? "«Быстрый запуск»: включён — убрать"
                : "«Быстрый запуск»: в меню по зажатию громкости";
        final String[] items = {baseLabel, shortcutLabel, "Открыть системные настройки…"};

        // Опции, меняющие системное состояние, подтверждаем как изменение настроек.
        new android.app.AlertDialog.Builder(this)
                .setTitle(label)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        toggleWatchBase(id);
                    } else if (which == 1) {
                        toggleShortcut(id);
                    } else {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Throwable t) {
                            toast("Не получилось открыть настройки");
                        }
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** «Чтобы работал»: служба попадает в набор слежения (и включается, если выключена). */
    private void toggleWatchBase(String id) {
        LinkedHashSet<String> base = new LinkedHashSet<>(Keeper.split(
                Keeper.prefs(this).getString(Keeper.P_BASE, null)));
        boolean was = base.contains(id);
        if (was) {
            base.remove(id);
        } else {
            base.add(id);
        }
        Keeper.prefs(this).edit().putString(Keeper.P_BASE, Keeper.join(base)).apply();
        saveActiveProfile();
        Keeper.log(this, (was ? "убрал из набора: " : "добавил в набор: ")
                + Keeper.shortName(id));
        if (!was && Keeper.hasPermission(this)) {
            LinkedHashSet<String> merged = new LinkedHashSet<>(Keeper.split(Keeper.read(this)));
            if (merged.add(id)) {
                String error = Keeper.write(this, Keeper.join(merged));
                if (error != null) {
                    toast("Не получилось включить: " + error);
                }
            }
        }
        if (Keeper.prefs(this).getBoolean(Keeper.P_RUNNING, false)) {
            startService();
        }
        toast(was ? "Убрано из набора" : "Добавлено в набор слежения");
        refreshStatus();
    }

    private Set<String> shortcutTargets() {
        try {
            return Keeper.split(Settings.Secure.getString(getContentResolver(),
                    "accessibility_shortcut_target_services"));
        } catch (Throwable t) {
            return new HashSet<>();
        }
    }

    /** «Быстрый запуск»: служба в системном меню доступности (зажатие двух кнопок громкости). */
    private void toggleShortcut(String id) {
        LinkedHashSet<String> targets = new LinkedHashSet<>(shortcutTargets());
        boolean was = targets.contains(id);
        if (was) {
            targets.remove(id);
        } else {
            targets.add(id);
        }
        if (!Keeper.hasPermission(this)) {
            toast("Нет разрешения WRITE_SECURE_SETTINGS");
            return;
        }
        try {
            boolean ok = Settings.Secure.putString(getContentResolver(),
                    "accessibility_shortcut_target_services", Keeper.join(targets));
            if (ok) {
                Keeper.log(this, (was ? "быстрый запуск убран: " : "быстрый запуск: ")
                        + Keeper.shortName(id));
                toast(was ? "Убрано из быстрого запуска" : "Добавлено в быстрый запуск");
            } else {
                toast("Система не приняла запись");
            }
        } catch (Throwable t) {
            toast("Не получилось: " + t.getMessage());
        }
        refreshStatus();
    }

    /** ЗВУКИ: выбор сигнала для каждого сценария — 8-битные или свои файлы. */
    private void chooseSounds() {
        final String[][] scenarios = {
                {Keeper.P_SOUND_ALERT, "Служба вылетела / остановилась"},
                {Keeper.P_SOUND_OK, "Служба возвращена"},
                {Keeper.P_SOUND_APP, "Приложение ограничено в фоне"},
        };
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, dp(4));
        TextView hint = new TextView(this);
        hint.setText("Свои файлы: WAV, MP3, OGG, FLAC, M4A — короткие, до 10 секунд и 1 МБ.");
        hint.setTextSize(12);
        hint.setTextColor(cMuted);
        hint.setPadding(0, 0, 0, dp(8));
        box.addView(hint);
        for (final String[] sc : scenarios) {
            String path = Keeper.customSound(this, sc[0]);
            TextView row = new TextView(this);
            row.setText(sc[1] + "\n" + (path == null
                    ? "встроенный 8-битный" : new java.io.File(path).getName()));
            row.setTextSize(14);
            row.setTextColor(cText);
            row.setMinHeight(dp(48));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(ripple(cCard, dp(10), cStroke,
                    night ? 0x22FFFFFF : 0x11000000));
            row.setOnClickListener(v -> soundOptions(sc[0], sc[1]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(6);
            box.addView(row, lp);
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Звуки событий")
                .setView(box)
                .setPositiveButton("Готово", null)
                .show();
    }

    private void soundOptions(final String key, String title) {
        final String[] items = {"Встроенный 8-битный", "Свой файл…", "Сбросить"};
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, (d, which) -> {
                    if (which == 0 || which == 2) {
                        Keeper.prefs(this).edit().remove(key).apply();
                        Keeper.log(this, "звук: встроенный (" + title + ")");
                        toast("Встроенный звук");
                    } else {
                        try {
                            startActivityForResult(Intent.createChooser(
                                    new Intent(Intent.ACTION_GET_CONTENT)
                                            .setType("audio/*")
                                            .addCategory(Intent.CATEGORY_OPENABLE),
                                    "Свой звук"), 500 + soundKeyIndex(key));
                        } catch (Throwable t) {
                            toast("Не получилось открыть выбор файла");
                        }
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private int soundKeyIndex(String key) {
        if (Keeper.P_SOUND_OK.equals(key)) {
            return 1;
        }
        if (Keeper.P_SOUND_APP.equals(key)) {
            return 2;
        }
        return 0;
    }

    private static String soundKeyByIndex(int idx) {
        if (idx == 1) {
            return Keeper.P_SOUND_OK;
        }
        if (idx == 2) {
            return Keeper.P_SOUND_APP;
        }
        return Keeper.P_SOUND_ALERT;
    }

    /** Свой звук: проверяем размер (≤1 МБ) и длительность (≤10 с), копируем в приватную папку. */
    private void handleSoundPicked(int idx, Uri uri) {
        String key = soundKeyByIndex(idx);
        try {
            java.io.File dir = new java.io.File(getFilesDir(), "sounds");
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IllegalStateException("не создать папку");
            }
            java.io.File dst = new java.io.File(dir, "custom_" + idx);
            long size = copyStream(getContentResolver().openInputStream(uri), dst,
                    1024 * 1024L + 1);
            if (size > 1024 * 1024L) {
                //noinspection ResultOfMethodCallIgnored
                dst.delete();
                toast("Файл слишком большой (больше 1 МБ)");
                return;
            }
            android.media.MediaPlayer mp = new android.media.MediaPlayer();
            try {
                java.io.FileInputStream in = new java.io.FileInputStream(dst);
                mp.setDataSource(in.getFD());
                mp.prepare();
                long ms = mp.getDuration();
                in.close();
                if (ms > 10000L) {
                    //noinspection ResultOfMethodCallIgnored
                    dst.delete();
                    toast("Файл слишком длинный: " + (ms / 1000) + " с (до 10 с)");
                    return;
                }
            } finally {
                try {
                    mp.release();
                } catch (Throwable ignored) {
                }
            }
            String ext = "";
            String name = String.valueOf(uri.getLastPathSegment());
            int dot = name.lastIndexOf('.');
            if (dot >= 0 && dot < name.length() - 1) {
                ext = name.substring(dot).toLowerCase(java.util.Locale.ROOT);
            }
            java.io.File named = new java.io.File(dir, "custom_" + idx + ext);
            if (!dst.renameTo(named)) {
                named = dst;
            }
            Keeper.prefs(this).edit().putString(key, named.getAbsolutePath()).apply();
            Keeper.log(this, "звук свой: " + named.getName());
            toast("Звук сохранён: " + named.getName());
        } catch (Throwable t) {
            toast("Не получилось: " + t.getMessage());
        }
    }

    /** Копирует поток в файл, но не дольше лимита; возвращает число скопированных байт. */
    private static long copyStream(java.io.InputStream in, java.io.File dst, long limit)
            throws java.io.IOException {
        if (in == null) {
            throw new java.io.IOException("пустой поток");
        }
        java.io.FileOutputStream out = new java.io.FileOutputStream(dst);
        long total = 0;
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > limit) {
                    return total;
                }
                out.write(buf, 0, n);
            }
        } finally {
            try {
                in.close();
            } catch (Throwable ignored) {
            }
            try {
                out.close();
            } catch (Throwable ignored) {
            }
        }
        return total;
    }

    /** Декодирует картинку с уменьшением, чтобы большой фотографии хватило примерно на 128 dp. */
    private android.graphics.Bitmap decodeSampled(String path, int reqPx) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(path, o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= reqPx && o.outHeight / (sample * 2) >= reqPx) {
                sample *= 2;
            }
            android.graphics.BitmapFactory.Options o2 = new android.graphics.BitmapFactory.Options();
            o2.inSampleSize = sample;
            return android.graphics.BitmapFactory.decodeFile(path, o2);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Порог и ночные часы адаптивной темы (значения — в Настройках). */
    private void chooseAdaptiveSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, dp(4));

        TextView luxHead = new TextView(this);
        luxHead.setText("Порог датчика света, люкс: темнее порога — тёмная тема");
        luxHead.setTextSize(13);
        luxHead.setTextColor(cMuted);
        box.addView(luxHead);
        final android.widget.EditText lux = new android.widget.EditText(this);
        lux.setSingleLine(true);
        lux.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        lux.setText(String.valueOf(Keeper.prefs(this).getFloat(Keeper.P_ADAPTIVE_LUX, 30f)));
        box.addView(lux);

        TextView nightHead = new TextView(this);
        nightHead.setText("Ночной режим (часы, 0–23). Ночные часы — всегда тёмная тема. "
                + "Оставь пустым, чтобы не использовать.");
        nightHead.setTextSize(13);
        nightHead.setTextColor(cMuted);
        nightHead.setPadding(0, dp(12), 0, dp(4));
        box.addView(nightHead);
        LinearLayout hours = new LinearLayout(this);
        hours.setOrientation(LinearLayout.HORIZONTAL);
        final android.widget.EditText from = new android.widget.EditText(this);
        from.setSingleLine(true);
        from.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        from.setHint("с (ч)");
        int nf = Keeper.prefs(this).getInt(Keeper.P_NIGHT_FROM, -1);
        if (nf >= 0) {
            from.setText(String.valueOf(nf));
        }
        final android.widget.EditText to = new android.widget.EditText(this);
        to.setSingleLine(true);
        to.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        to.setHint("до (ч)");
        int nt = Keeper.prefs(this).getInt(Keeper.P_NIGHT_TO, -1);
        if (nt >= 0) {
            to.setText(String.valueOf(nt));
        }
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.rightMargin = sGap;
        hours.addView(from, hlp);
        hours.addView(to, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(hours);

        new android.app.AlertDialog.Builder(this)
                .setTitle("Адаптивная тема")
                .setView(box)
                .setPositiveButton("Сохранить", (d, which) -> {
                    try {
                        float v = Float.parseFloat(lux.getText().toString().trim());
                        Keeper.prefs(this).edit().putFloat(Keeper.P_ADAPTIVE_LUX, v).apply();
                    } catch (Throwable ignored) {
                    }
                    android.content.SharedPreferences.Editor e = Keeper.prefs(this).edit();
                    try {
                        int f = Integer.parseInt(from.getText().toString().trim());
                        int t2 = Integer.parseInt(to.getText().toString().trim());
                        e.putInt(Keeper.P_NIGHT_FROM, Math.min(23, Math.max(0, f)));
                        e.putInt(Keeper.P_NIGHT_TO, Math.min(23, Math.max(0, t2)));
                    } catch (Throwable t) {
                        e.putInt(Keeper.P_NIGHT_FROM, -1).putInt(Keeper.P_NIGHT_TO, -1);
                    }
                    e.apply();
                    toast("Адаптивная тема обновлена");
                    if ("adaptive".equals(sTheme)) {
                        recreate();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** П.4 макета: «Сохранить. Профиль N» — записать профиль и свернуться в капсулу. */
    private String bottomProfileName() {
        int n = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
        if (n < 1 || n > 3) {
            n = 1;
        }
        return Keeper.profileName(this, n);
    }

    private void saveAndCollapse() {
        int n = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 0);
        if (n < 1 || n > 3) {
            n = 1;
            Keeper.prefs(this).edit().putInt(Keeper.P_ACTIVE_PROFILE, n).apply();
        }
        saveActiveProfile();
        Keeper.prefs(this).edit().putBoolean(Keeper.P_CAPSULE, true).apply();
        Keeper.log(this, "профиль " + n + ": сохранён, экран свёрнут в капсулу");
        toast("Сохранено в «" + Keeper.profileName(this, n) + "»");
        recreate();
    }

    /** Нижняя строка главного экрана (стр. 3 макета). */
    private void buildBottomBar() {
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1lp.topMargin = sGap;
        pageMain.addView(row1, r1lp);

        TextView settings = smallButton("Настройки", v -> showSettingsDialog());
        row1.addView(settings, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView faq = smallButton("FAQ", v -> showFaq());
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        flp.leftMargin = sGap;
        row1.addView(faq, flp);

        if (DonateDialog.hasAnything(this)) {
            donateButton = smallButton("Кофе", v -> DonateDialog.show(this));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            dlp.leftMargin = sGap;
            row1.addView(donateButton, dlp);
        }

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = sGap;
        pageMain.addView(row2, r2lp);

        permStatusButton = smallButton("Разрешение", v -> {
            refreshStatus();
            toast(Keeper.hasPermission(this)
                    ? "Разрешение получено (ADB/Root), запись работает"
                    : "Разрешения нет — вкладка «Код»");
        });
        row2.addView(permStatusButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        eyeButton = smallButton("Глаз", v -> {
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
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        elp.leftMargin = sGap;
        row2.addView(eyeButton, elp);

        favButton = smallButton("Звезда", v -> showFavorites());
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        vlp.leftMargin = sGap;
        row2.addView(favButton, vlp);
    }

    /** Настройки: адаптивная тема, частота, звуки, капсула, донаты, подсказки. */
    private void showSettingsDialog() {
        final String[] items = {
                "Адаптивная тема: порог и ночные часы",
                "Частота проверки…",
                "Звуки событий…",
                "Сторона капсулы: " + ("left".equals(Keeper.prefs(this)
                        .getString(Keeper.P_CAPSULE_SIDE, "right")) ? "слева" : "справа"),
                "Адрес донатов (USDT TRC-20, Boosty)…",
                "Подсказки-облачка — посмотреть заново",
                "Экран первого запуска",
        };
        new android.app.AlertDialog.Builder(this)
                .setTitle("Настройки")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        chooseAdaptiveSettings();
                    } else if (which == 1) {
                        chooseRates(null);
                    } else if (which == 2) {
                        chooseSounds();
                    } else if (which == 3) {
                        boolean right = "left".equals(Keeper.prefs(this)
                                .getString(Keeper.P_CAPSULE_SIDE, "right"));
                        Keeper.prefs(this).edit()
                                .putString(Keeper.P_CAPSULE_SIDE, right ? "right" : "left")
                                .apply();
                        toast(right ? "Капсула справа" : "Капсула слева");
                    } else if (which == 4) {
                        editDonate();
                    } else if (which == 5) {
                        showTipsReview();
                    } else {
                        startActivity(new Intent(this, OnboardingActivity.class));
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void editDonate() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, dp(4));
        final android.widget.EditText usdt = new android.widget.EditText(this);
        usdt.setSingleLine(true);
        usdt.setHint("USDT TRC-20 (пусто — кнопка скрыта)");
        usdt.setText(Keeper.prefs(this).getString(Keeper.P_DONATE_USDT, ""));
        box.addView(usdt);
        final android.widget.EditText boosty = new android.widget.EditText(this);
        boosty.setSingleLine(true);
        boosty.setHint("Ссылка Boosty (необязательно)");
        boosty.setText(Keeper.prefs(this).getString(Keeper.P_DONATE_BOOSTY, ""));
        box.addView(boosty);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Донаты")
                .setView(box)
                .setPositiveButton("Сохранить", (d, which) -> {
                    Keeper.prefs(this).edit()
                            .putString(Keeper.P_DONATE_USDT, usdt.getText().toString().trim())
                            .putString(Keeper.P_DONATE_BOOSTY, boosty.getText().toString().trim())
                            .apply();
                    toast("Сохранено");
                    recreate();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    /** FAQ: все подсказки-облачка заново и ссылки. */
    private void showFaq() {
        String[] items = new String[TIPS.length + 3];
        for (int i = 0; i < TIPS.length; i++) {
            items[i] = "Подсказка: " + TIPS[i][1];
        }
        items[TIPS.length] = "Экран первого запуска";
        items[TIPS.length + 1] = "GitHub-инструкция";
        items[TIPS.length + 2] = "dontkillmyapp.com";
        new android.app.AlertDialog.Builder(this)
                .setTitle("FAQ")
                .setItems(items, (d, which) -> {
                    if (which < TIPS.length) {
                        ComicTip.again(this, favButton != null ? favButton : runButton,
                                TIPS[which][2]);
                    } else if (which == TIPS.length) {
                        startActivity(new Intent(this, OnboardingActivity.class));
                    } else if (which == TIPS.length + 1) {
                        openUrl("https://github.com/Papirus47/a11y-keeper");
                    } else {
                        openUrl("https://dontkillmyapp.com/");
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showTipsReview() {
        String[] items = new String[TIPS.length];
        for (int i = 0; i < TIPS.length; i++) {
            items[i] = TIPS[i][1];
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Подсказки-облачка")
                .setItems(items, (d, which) -> ComicTip.again(this,
                        favButton != null ? favButton : runButton, TIPS[which][2]))
                .setNegativeButton("Закрыть", null)
                .show();
    }

    // ==================== 2.0: панель-капсула и избранное ====================

    /** Свёрнутый режим: вертикальная панель-капсула у края (по умолчанию справа). */
    private void buildCapsule(android.widget.FrameLayout frame) {
        capsuleBar = new LinearLayout(this);
        capsuleBar.setOrientation(LinearLayout.VERTICAL);
        capsuleBar.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(8);
        capsuleBar.setPadding(pad, dp(12), pad, dp(12));
        capsuleBar.setBackground(rounded(cCard, dp(28), cStroke));
        capsuleBar.setClickable(true);
        capsuleBar.setFocusable(true);

        int active = Keeper.prefs(this).getInt(Keeper.P_ACTIVE_PROFILE, 1);
        if (active < 1 || active > 3) {
            active = 1;
        }
        android.widget.ImageView av = new android.widget.ImageView(this);
        av.setImageDrawable(avatarDrawable(active));
        av.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        av.setBackground(circle(cAccent));
        av.setPadding(dp(3), dp(3), dp(3), dp(3));
        av.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        av.setClipToOutline(true);
        av.setClickable(true);
        av.setFocusable(true);
        av.setContentDescription(Keeper.profileName(this, active)
                + ". Нажми — развернуть настройки");
        av.setOnClickListener(v -> {
            Keeper.prefs(this).edit().putBoolean(Keeper.P_CAPSULE, false).apply();
            recreate();
        });
        capsuleBar.addView(av, new LinearLayout.LayoutParams(dp(44), dp(44)));

        capsuleItem("apps", R.drawable.ic_apps, "Приложения");
        capsuleItem("services", R.drawable.ic_services, "Службы");
        capsuleItem("perm", R.drawable.ic_perm, "Спец. возможности");
        capsuleItem("log", R.drawable.ic_chat, "Журнал");

        // Звезда = избранные приложения.
        LinearLayout starCell = capsuleCell("★", cAccent, "Избранные");
        starCell.setOnClickListener(v -> showFavorites());
        capsuleBar.addView(starCell);

        // Низ капсулы: сторона и разворот.
        TextView side = new TextView(this);
        side.setText("↔");
        side.setTextSize(18);
        side.setTextColor(cMuted);
        side.setGravity(Gravity.CENTER);
        side.setMinHeight(dp(32));
        side.setClickable(true);
        side.setFocusable(true);
        side.setContentDescription("Сменить сторону капсулы");
        side.setOnClickListener(v -> {
            boolean right = "left".equals(Keeper.prefs(this)
                    .getString(Keeper.P_CAPSULE_SIDE, "right"));
            Keeper.prefs(this).edit()
                    .putString(Keeper.P_CAPSULE_SIDE, right ? "right" : "left").apply();
            Keeper.log(this, "капсула: " + (right ? "справа" : "слева"));
            toast(right ? "Капсула справа" : "Капсула слева");
            recreate();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32));
        slp.topMargin = dp(6);
        capsuleBar.addView(side, slp);

        boolean right = !"left".equals(Keeper.prefs(this)
                .getString(Keeper.P_CAPSULE_SIDE, "right"));
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                dp(76), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = (right ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL;
        int m = dp(8);
        lp.setMargins(m, m, m, m);
        frame.addView(capsuleBar, lp);
    }

    private void capsuleItem(String key, int iconRes, String desc) {
        LinearLayout cell = capsuleCell(null, 0, desc);
        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(cText);
        icon.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        cell.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView count = new TextView(this);
        count.setTextSize(10);
        count.setTextColor(cMuted);
        count.setGravity(Gravity.CENTER);
        count.setText("0");
        cell.addView(count, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        capsuleCounts.put(key, count);
        cell.setOnClickListener(v -> {
            if ("log".equals(key)) {
                showLog();
            } else if ("perm".equals(key)) {
                chooseAccessibilityList();
            } else {
                showCapsuleList(key);
            }
        });
        capsuleBar.addView(cell);
    }

    private LinearLayout capsuleCell(String text, int color, String desc) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setClickable(true);
        cell.setFocusable(true);
        cell.setContentDescription(desc);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        cell.setLayoutParams(lp);
        if (text != null) {
            TextView t = new TextView(this);
            t.setText(text);
            t.setTextSize(20);
            t.setTextColor(color == 0 ? cText : color);
            t.setGravity(Gravity.CENTER);
            cell.addView(t, new LinearLayout.LayoutParams(dp(22), dp(24)));
        }
        return cell;
    }

    private void refreshCapsule() {
        if (capsuleBar == null) {
            return;
        }
        int apps = Keeper.split(Keeper.prefs(this).getString(Keeper.P_APPS, "")).size();
        int services = Keeper.split(
                Keeper.prefs(this).getString(Keeper.P_BASE, null)).size();
        int perm = shortcutTargets().size();
        setCount("apps", apps);
        setCount("services", services);
        setCount("perm", perm);
    }

    private void setCount(String key, int n) {
        TextView t = capsuleCounts.get(key);
        if (t != null && !String.valueOf(n).contentEquals(t.getText())) {
            t.setText(String.valueOf(n));
        }
    }

    /** Тап по значку капсулы: список раздела. Иконки приложений открывают приложения. */
    private void showCapsuleList(String key) {
        ScrollView scrollBox = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        list.setPadding(pad, dp(4), pad, dp(8));
        scrollBox.addView(list);
        boolean empty = true;
        if ("apps".equals(key)) {
            Set<String> pkgs = Keeper.split(Keeper.prefs(this).getString(Keeper.P_APPS, ""));
            for (String pkg : pkgs) {
                empty = false;
                list.addView(capsuleAppRow(pkg, true));
            }
        } else if ("services".equals(key)) {
            for (String comp : Keeper.split(Keeper.read(this))) {
                empty = false;
                list.addView(capsuleServiceRow(comp));
            }
        }
        if (empty) {
            TextView none = new TextView(this);
            none.setText("(пусто)");
            none.setTextSize(13);
            none.setTextColor(cMuted);
            list.addView(none);
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("apps".equals(key) ? "Приложения" : "Службы")
                .setView(scrollBox)
                .setPositiveButton("Закрыть", null)
                .show();
    }

    /** Строка приложения в капсуле: тап по иконке открывает приложение. */
    private View capsuleAppRow(final String pkg, boolean allowFavorite) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(6), dp(4), dp(6));
        row.setMinimumHeight(dp(48));
        String label;
        try {
            label = String.valueOf(getPackageManager().getApplicationInfo(pkg, 0)
                    .loadLabel(getPackageManager()));
        } catch (Throwable t) {
            label = pkg;
        }
        final String name = label;
        android.widget.ImageView icon = new android.widget.ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
        } catch (Throwable t) {
            icon.setImageResource(android.R.drawable.sym_def_app_icon);
        }
        icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        icon.setClickable(true);
        icon.setFocusable(true);
        icon.setContentDescription("Открыть " + name);
        icon.setOnClickListener(v -> {
            try {
                startActivity(getPackageManager().getLaunchIntentForPackage(pkg));
            } catch (Throwable t) {
                toast("Не открылось: " + name);
            }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(34), dp(34));
        ilp.rightMargin = dp(10);
        row.addView(icon, ilp);
        TextView tv = new TextView(this);
        tv.setText(name);
        tv.setTextSize(14);
        tv.setTextColor(cText);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(tv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(v -> openAppActions(pkg, name));
        if (allowFavorite) {
            row.setOnLongClickListener(v -> {
                if (!Keeper.tipSeen(this, TIP_FAV_STAR)) {
                    ComicTip.maybe(this, row, TIP_FAV_STAR, TIPS[1][2]);
                    return true;
                }
                toggleFavorite(pkg);
                return true;
            });
        }
        return row;
    }

    private View capsuleServiceRow(String comp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(6), dp(4), dp(6));
        row.setMinimumHeight(dp(44));
        row.setClickable(true);
        row.setFocusable(true);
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
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(28), dp(28));
        ilp.rightMargin = dp(10);
        row.addView(icon, ilp);
        TextView tv = new TextView(this);
        tv.setText(serviceLabel(comp));
        tv.setTextSize(13);
        tv.setTextColor(cText);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(tv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    /** Избранные приложения: тап по иконке — мгновенный запуск. */
    private void showFavorites() {
        ScrollView scrollBox = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        list.setPadding(pad, dp(4), pad, dp(8));
        scrollBox.addView(list);
        Set<String> favs = Keeper.split(Keeper.prefs(this).getString(Keeper.P_FAVS, ""));
        if (favs.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("Пусто. Долгое нажатие на приложение в списке «Приложения» "
                    + "добавляет его в избранное.");
            none.setTextSize(13);
            none.setTextColor(cMuted);
            list.addView(none);
        }
        for (String pkg : favs) {
            list.addView(capsuleAppRow(pkg, true));
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("★ Избранные")
                .setView(scrollBox)
                .setPositiveButton("Закрыть", null)
                .show();
    }

    /** Долгое нажатие на приложение — в избранное или из него. */
    private void toggleFavorite(String pkg) {
        LinkedHashSet<String> favs = new LinkedHashSet<>(Keeper.split(
                Keeper.prefs(this).getString(Keeper.P_FAVS, "")));
        boolean was = favs.contains(pkg);
        if (was) {
            favs.remove(pkg);
        } else {
            favs.add(pkg);
        }
        Keeper.prefs(this).edit().putString(Keeper.P_FAVS, Keeper.join(favs)).apply();
        toast(was ? "Убрано из избранного" : "В избранном: " + favs.size());
        refreshStatus();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
