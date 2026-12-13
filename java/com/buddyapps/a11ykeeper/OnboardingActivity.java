package com.buddyapps.a11ykeeper;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Экран первого запуска («1 Запуск»): приветствие и версия, проверка обновлений,
 * системные требования, два варианта выдачи WRITE_SECURE_SETTINGS (ADB / root),
 * облачко «?» с пошаговой инструкцией, донаты по центру и «Начать работу» внизу.
 * Позже открывается из FAQ (все подсказки можно пересмотреть).
 */
public class OnboardingActivity extends Activity {

    private boolean night;
    private int cPage;
    private int cCard;
    private int cText;
    private int cMuted;
    private int cAccent;
    private int cAccentFg;
    private int cGood;
    private int cBad;

    private TextView adbBlock;
    private TextView rootBlock;
    private TextView checkResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyPalette();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(cPage);
        root.setPadding(dp(20), dp(24), dp(20), dp(16));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("A11y Keeper");
        title.setTextSize(28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(cText);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView versionRow = new TextView(this);
        versionRow.setText("Версия " + versionName() + " (код " + versionCode() + ")");
        versionRow.setTextSize(13);
        versionRow.setTextColor(cMuted);
        versionRow.setGravity(Gravity.CENTER);
        versionRow.setPadding(0, dp(2), 0, 0);
        root.addView(versionRow);

        TextView updates = button("Проверить обновления (GitHub releases)", cCard, cText, cMuted);
        updates.setOnClickListener(v -> openUrl(
                "https://github.com/Papirus47/a11y-keeper/releases"));
        root.addView(updates, margin());

        TextView reqHead = section("Системные требования");
        root.addView(reqHead);
        root.addView(paragraph("Android 8 (API 26) — Android 17. HyperOS / MIUI — основной "
                + "случай (служба доступности слетает), но работают и другие оболочки: "
                + "чистый Android, One UI и т.д."));

        TextView permHead = section("Как это работает");
        root.addView(permHead);
        root.addView(paragraph("Приложение работает БЕЗ root: оно следит за списком служб "
                + "специальных возможностей и возвращает выкинутые службы на место. Для записи "
                + "этого списка нужно одно разрешение — WRITE_SECURE_SETTINGS, его нельзя "
                + "выдать обычным диалогом, только командой ADB (или через root)."));

        TextView adb = button("ADB-разрешение", cAccent, cAccentFg, 0);
        adb.setOnClickListener(v -> {
            boolean open = adbBlock.getVisibility() != View.VISIBLE;
            adbBlock.setVisibility(open ? View.VISIBLE : View.GONE);
            rootBlock.setVisibility(View.GONE);
        });
        root.addView(adb, margin());

        adbBlock = new TextView(this);
        adbBlock.setText("1. Открой приложение ADB (или подключи телефон к компьютеру).\n"
                + "2. Выполни команду:\n"
                + "   " + grantCommand() + "\n"
                + "3. Нажми «Проверить» ниже.");
        adbBlock.setTextSize(14);
        adbBlock.setTextColor(cText);
        adbBlock.setTypeface(Typeface.MONOSPACE);
        adbBlock.setTextSize(13);
        adbBlock.setBackground(rounded(cCard, dp(12), cMuted));
        adbBlock.setPadding(dp(12), dp(12), dp(12), dp(12));
        adbBlock.setVisibility(View.GONE);
        root.addView(adbBlock, margin());

        TextView copyAdb = button("Скопировать команду ADB", cCard, cText, cMuted);
        copyAdb.setOnClickListener(v -> {
            copy(grantCommand());
            toast("Скопировано");
        });
        root.addView(copyAdb, margin());

        TextView check = button("Проверить", 0xFF047857, 0xFFFFFFFF, 0);
        check.setOnClickListener(v -> {
            boolean ok = Keeper.hasPermission(this);
            String extra = "";
            if (ok) {
                String error = Keeper.write(this, Keeper.read(this));
                ok = error == null;
                extra = error == null ? " — запись работает" : " — " + error;
            }
            checkResult.setText(ok ? "✓ Разрешение есть" + extra : "✗ Разрешения нет");
            checkResult.setTextColor(ok ? cGood : cBad);
            checkResult.setVisibility(View.VISIBLE);
        });
        root.addView(check, margin());

        checkResult = new TextView(this);
        checkResult.setTextSize(15);
        checkResult.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        checkResult.setGravity(Gravity.CENTER);
        checkResult.setVisibility(View.GONE);
        root.addView(checkResult);

        TextView rootBtn = button("У меня root", cCard, cText, cMuted);
        rootBtn.setOnClickListener(v -> {
            boolean open = rootBlock.getVisibility() != View.VISIBLE;
            rootBlock.setVisibility(open ? View.VISIBLE : View.GONE);
            adbBlock.setVisibility(View.GONE);
        });
        root.addView(rootBtn, margin());

        rootBlock = new TextView(this);
        rootBlock.setText("Команда через root (в терминале или adb shell):\n"
                + "su -c '" + grantCommand() + "'");
        rootBlock.setTypeface(Typeface.MONOSPACE);
        rootBlock.setTextSize(13);
        rootBlock.setTextColor(cText);
        rootBlock.setBackground(rounded(cCard, dp(12), cMuted));
        rootBlock.setPadding(dp(12), dp(12), dp(12), dp(12));
        rootBlock.setVisibility(View.GONE);
        root.addView(rootBlock, margin());

        TextView help = button("?  Как настроить — пошагово", cCard, cText, cMuted);
        help.setOnClickListener(v -> showSteps());
        root.addView(help, margin());

        if (DonateDialog.hasAnything(this)) {
            TextView donate = button("☕  Угостить автора кофе", cAccent, cAccentFg, 0);
            donate.setOnClickListener(v -> DonateDialog.show(this));
            LinearLayout.LayoutParams dlp = margin();
            dlp.topMargin = dp(20);
            root.addView(donate, dlp);
        }

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(1, dp(24)));
        root.addView(spacer);

        TextView start = button("Начать работу", cAccent, cAccentFg, 0);
        start.setMinHeight(dp(56));
        start.setOnClickListener(v -> {
            prefs().edit().putBoolean(Keeper.P_ONBOARD_DONE, true).apply();
            finish();
        });
        root.addView(start, margin());
    }

    private SharedPreferences prefs() {
        return Keeper.prefs(this);
    }

    private String grantCommand() {
        return "pm grant " + getPackageName() + " " + Keeper.PERM;
    }

    /** Пошаговая инструкция всей настройки по порядку (облачко «?»). */
    private void showSteps() {
        String steps = "1. Выдай разрешение (ADB или root) и нажми «Проверить».\n\n"
                + "2. Профили: три кружка-аватара. Тап — выбрать профиль; долгое нажатие — "
                + "аватар (10 встроенных или своя картинка), имя и другие действия.\n\n"
                + "3. Оформление: тема (включая адаптивную по датчику света), стиль и цвет. "
                + "Всё сохраняется в текущий профиль.\n\n"
                + "4. Приложения: отметь, кому нужен фон (VPN, музыка, мессенджеры).\n\n"
                + "5. Службы: отметь службы доступности, за которыми следить.\n\n"
                + "6. Специальные возможности: включи «чтобы работал» у нужных служб "
                + "и «быстрый запуск» — запуск по зажатию двух кнопок громкости.\n\n"
                + "7. Звуки: выбери сигналы «служба вылетела / вернулась / приложение "
                + "ограничили» — 8-битные или свои файлы.\n\n"
                + "8. Нажми «Сохранить. Профиль N» — экран свернётся в панель-капсулу.\n\n"
                + "Как работает accessibility: службы доступности — это инструменты, которые "
                + "читают экран за тебя (кнопки громкости, автоклик и т.п.). Система их "
                + "выкидывает при нехватке памяти или «очистке» — приложение возвращает.\n\n"
                + "Фоновые процессы: HyperOS/MIUI душит фон. Помогают автозапуск, "
                + "«Без ограничений» в батарее, закрепление в недавних. Подробнее — "
                + "dontkillmyapp.com (кнопка ниже) и GitHub-инструкция.";

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        TextView text = new TextView(this);
        text.setText(steps);
        text.setTextSize(14);
        text.setTextColor(cText);
        box.addView(text);
        TextView gh = link("Инструкция на GitHub", "https://github.com/Papirus47/a11y-keeper");
        box.addView(gh);
        TextView dk = link("dontkillmyapp.com — как не давать убивать фон",
                "https://dontkillmyapp.com/");
        box.addView(dk);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Настройка по шагам")
                .setView(scroll)
                .setPositiveButton("Понятно", null)
                .show();
    }

    private TextView link(String label, final String url) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(14);
        t.setTextColor(cAccent);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(0, dp(10), 0, dp(2));
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(v -> openUrl(url));
        return t;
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

    private TextView section(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(12);
        t.setLetterSpacing(0.08f);
        t.setTextColor(cMuted);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(0, dp(18), 0, dp(6));
        return t;
    }

    private TextView paragraph(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(cText);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    private TextView button(String text, int bg, int fg, int stroke) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        b.setTextColor(fg);
        b.setBackground(rounded(bg, dp(14), stroke));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private LinearLayout.LayoutParams margin() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        return lp;
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            toast("Не получилось открыть ссылку");
        }
    }

    private void copy(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("command", text));
    }

    private void toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
    }

    private GradientDrawable rounded(int bg, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(radius);
        if (stroke != 0) {
            d.setStroke(Math.max(1, dp(1)), stroke);
        }
        return d;
    }

    private void applyPalette() {
        String theme = Keeper.prefs(this).getString(Keeper.P_THEME, "system");
        if ("adaptive".equals(theme)) {
            theme = MainActivity.adaptiveDark(this) ? "dark" : "light";
        }
        night = "dark".equals(theme) || "amoled".equals(theme)
                || ("system".equals(theme)
                && (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES);
        cPage = night ? 0xFF111318 : 0xFFF7F8FA;
        cCard = night ? 0xFF1E2128 : 0xFFFFFFFF;
        cText = night ? 0xFFE5E7EB : 0xFF1B1B1F;
        cMuted = night ? 0xFF9CA3AF : 0xFF5F6368;
        cGood = night ? 0xFF6EE7B7 : 0xFF047857;
        cBad = night ? 0xFFFF8A80 : 0xFFDC2626;
        cAccent = night ? 0xFF4DA3FF : 0xFF0D84FF;
        cAccentFg = 0xFFFFFFFF;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
